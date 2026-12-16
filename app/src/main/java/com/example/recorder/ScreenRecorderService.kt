package com.example.recorder

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.Settings
import android.view.Display
import android.view.Surface
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.UserPreferencesRepository
import com.example.overlay.FloatingOverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class ScreenRecorderTelemetry(
    val isRecording: Boolean = false,
    val isCountdown: Boolean = false,
    val countdownSeconds: Int = 0,
    val isPaused: Boolean = false,
    val elapsedSeconds: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 0,
    val audioModeLabel: String = "Video Only",
    val lastSavedUri: Uri? = null,
    val lastSavedName: String? = null,
    val statusMessage: String? = null
)

object ScreenRecorderMonitorState {
    private val _state = MutableStateFlow(ScreenRecorderTelemetry())
    val state: StateFlow<ScreenRecorderTelemetry> = _state.asStateFlow()

    internal fun update(transform: (ScreenRecorderTelemetry) -> ScreenRecorderTelemetry) {
        _state.update(transform)
    }

    internal fun resetKeepLastSaved(message: String? = null) {
        _state.update { cur ->
            ScreenRecorderTelemetry(
                isRecording = false,
                isCountdown = false,
                countdownSeconds = 0,
                isPaused = false,
                elapsedSeconds = 0,
                lastSavedUri = cur.lastSavedUri,
                lastSavedName = cur.lastSavedName,
                statusMessage = message
            )
        }
    }
}

/**
 * Real-time MP4 Screen Recorder powered by MediaProjection.
 *
 * Key guarantees:
 * - Zero-based shared A/V timestamp clock ([RecorderPtsClock]) so durations always start at 00:00.
 * - Uninterrupted screen rotation handling via [RotationSafeSurfaceCompositor] + live [DisplayManager.DisplayListener].
 * - Resilient non-blocking audio reads with silence fallback when a game blocks AudioPlaybackCapture.
 * - Proper EOS draining and strict frame/size validation so empty/corrupt videos are never published.
 */
class ScreenRecorderService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ptsClock = RecorderPtsClock()

    private var displayManager: DisplayManager? = null
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var compositor: RotationSafeSurfaceCompositor? = null

    // Output handle
    private var outputUri: Uri? = null
    private var outputFile: File? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputName: String = ""

    // Fallback MediaRecorder (used only if MediaCodec/EGL pipeline cannot start on a device)
    private var mediaRecorder: MediaRecorder? = null
    private var usingMediaCodecPipeline = false

    // MediaCodec + MediaMuxer pipeline
    private var videoEncoder: MediaCodec? = null
    private var encoderInputSurface: Surface? = null
    private var audioEncoder: MediaCodec? = null
    private var internalAudioRecord: AudioRecord? = null
    private var micAudioRecord: AudioRecord? = null
    private var mediaMuxer: MediaMuxer? = null
    private val muxerLock = Any()
    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var muxerStarted = false
    private var expectAudioTrack = false
    private var audioTrackTimedOut = false
    private val videoFramesWritten = AtomicInteger(0)
    private val audioFramesWritten = AtomicInteger(0)
    private val encodingActive = AtomicBoolean(false)
    private val pausedFlag = AtomicBoolean(false)
    private val stopInProgress = AtomicBoolean(false)
    private var videoDrainThread: Thread? = null
    private var audioThread: Thread? = null

    private var recWidth = 720
    private var recHeight = 1280
    private var liveSourceWidth = 720
    private var liveSourceHeight = 1280
    private var recFps = 60
    private var recDensityDpi = 320
    private var lastDisplayRotation = -1
    private var startedAtMs = 0L
    private var pauseStartedMs = 0L
    private var accumulatedPausedMs = 0L
    private var includeMicFgsType = false
    private var countdownRemaining = 0
    private var pendingStartBlock: (() -> Unit)? = null

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId == Display.DEFAULT_DISPLAY) {
                handleLiveDisplayChange()
            }
        }
    }

    private val countdownRunnable = object : Runnable {
        override fun run() {
            if (!ScreenRecorderMonitorState.state.value.isCountdown) return
            if (countdownRemaining > 0) {
                ScreenRecorderMonitorState.update {
                    it.copy(
                        isCountdown = true,
                        countdownSeconds = countdownRemaining,
                        statusMessage = "Starting in ${countdownRemaining}s..."
                    )
                }
                updateNotification()
                countdownRemaining -= 1
                mainHandler.postDelayed(this, 1000L)
            } else {
                ScreenRecorderMonitorState.update {
                    it.copy(isCountdown = false, countdownSeconds = 0)
                }
                val startAction = pendingStartBlock
                pendingStartBlock = null
                startAction?.invoke()
            }
        }
    }

    private val timerRunnable = object : Runnable {
        override fun run() {
            val st = ScreenRecorderMonitorState.state.value
            if (st.isRecording) {
                if (!st.isPaused) {
                    val activeMs = (System.currentTimeMillis() - startedAtMs - accumulatedPausedMs).coerceAtLeast(0L)
                    val sec = (activeMs / 1000L).toInt()
                    ScreenRecorderMonitorState.update { it.copy(elapsedSeconds = sec) }
                    updateNotification()
                }
                mainHandler.postDelayed(this, 1000L)
            }
        }
    }

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            mainHandler.post {
                stopRecordingAndFinalize("Recording stopped by system.")
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        displayManager = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        handleLiveDisplayChange()
    }

    private fun handleLiveDisplayChange() {
        if (!ScreenRecorderMonitorState.state.value.isRecording && compositor == null) return
        val (newW, newH) = RecorderResolutionCalculator.readDeviceNativeResolution(this)
        val rot = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: -1
        if (newW == liveSourceWidth && newH == liveSourceHeight && rot == lastDisplayRotation) {
            return
        }
        liveSourceWidth = newW.coerceAtLeast(240)
        liveSourceHeight = newH.coerceAtLeast(240)
        lastDisplayRotation = rot
        val newDpi = resources.displayMetrics.densityDpi

        if (usingMediaCodecPipeline) {
            runCatching {
                compositor?.updateSourceSize(liveSourceWidth, liveSourceHeight)
                virtualDisplay?.resize(liveSourceWidth, liveSourceHeight, newDpi)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                mainHandler.removeCallbacks(countdownRunnable)
                pendingStartBlock = null
                if (ScreenRecorderMonitorState.state.value.isCountdown && !ScreenRecorderMonitorState.state.value.isRecording) {
                    cleanupProjectionOnly()
                    ScreenRecorderMonitorState.resetKeepLastSaved("Recording canceled.")
                    stopSelf()
                } else {
                    stopRecordingAndFinalize("Recording saved to Movies/${RecordedVideoStore.RECORDER_FOLDER}.")
                }
                return START_NOT_STICKY
            }
            ACTION_CANCEL_COUNTDOWN -> {
                mainHandler.removeCallbacks(countdownRunnable)
                pendingStartBlock = null
                cleanupProjectionOnly()
                ScreenRecorderMonitorState.resetKeepLastSaved("Recording canceled.")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                pauseRecording()
                return START_STICKY
            }
            ACTION_RESUME -> {
                resumeRecording()
                return START_STICKY
            }
        }

        val resultCode = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: Activity.RESULT_CANCELED
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }

        if (resultCode != Activity.RESULT_OK || resultData == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        stopInProgress.set(false)
        val hasRecordAudioPerm = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        includeMicFgsType = hasRecordAudioPerm

        startRecorderForegroundNotification(includeMicFgsType = hasRecordAudioPerm)

        serviceScope.launch {
            val prefs = UserPreferencesRepository(applicationContext).preferencesFlow.first()
            val settings = prefs.recorderSettings

            val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = runCatching { mpm.getMediaProjection(resultCode, resultData) }.getOrNull()
            if (projection == null) {
                ScreenRecorderMonitorState.resetKeepLastSaved("Unable to start screen capture.")
                stopSelf()
                return@launch
            }

            mainHandler.removeCallbacks(countdownRunnable)
            pendingStartBlock = null
            stopInternalPipelines(finalizeMediaStore = false)
            mediaProjection = projection
            projection.registerCallback(projectionCallback, mainHandler)

            val (nativeW, nativeH) = RecorderResolutionCalculator.readDeviceNativeResolution(this@ScreenRecorderService)
            val (targetW, targetH) = RecorderResolutionCalculator.resolveDimensions(nativeW, nativeH, settings)
            recWidth = targetW
            recHeight = targetH
            liveSourceWidth = nativeW
            liveSourceHeight = nativeH
            recFps = settings.fps.coerceIn(24, 60)
            recDensityDpi = resources.displayMetrics.densityDpi
            lastDisplayRotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: -1

            val beginCapture: () -> Unit = {
                if (mediaProjection != null && !stopInProgress.get()) {
                    startCaptureNow(projection, settings, hasRecordAudioPerm)
                }
            }

            countdownRemaining = COUNTDOWN_SECONDS
            pendingStartBlock = beginCapture
            ScreenRecorderMonitorState.update {
                it.copy(
                    isRecording = false,
                    isCountdown = true,
                    countdownSeconds = COUNTDOWN_SECONDS,
                    isPaused = false,
                    elapsedSeconds = 0,
                    width = recWidth,
                    height = recHeight,
                    fps = recFps,
                    statusMessage = "Starting in ${COUNTDOWN_SECONDS}s..."
                )
            }
            mainHandler.post(countdownRunnable)
        }

        return START_STICKY
    }

    private fun startCaptureNow(
        projection: MediaProjection,
        settings: RecorderSettings,
        hasRecordAudioPerm: Boolean
    ) {
        // Re-read current orientation right when countdown completes so starting orientation is exact.
        val (nativeW, nativeH) = RecorderResolutionCalculator.readDeviceNativeResolution(this)
        val (targetW, targetH) = RecorderResolutionCalculator.resolveDimensions(nativeW, nativeH, settings)
        recWidth = targetW
        recHeight = targetH
        liveSourceWidth = nativeW
        liveSourceHeight = nativeH
        recDensityDpi = resources.displayMetrics.densityDpi
        lastDisplayRotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: -1

        if (!prepareOutputDestination()) {
            cleanupProjectionOnly()
            ScreenRecorderMonitorState.resetKeepLastSaved("Failed to create video file.")
            stopSelf()
            return
        }

        ptsClock.reset()
        pausedFlag.set(false)
        videoFramesWritten.set(0)
        audioFramesWritten.set(0)
        pauseStartedMs = 0L
        accumulatedPausedMs = 0L
        audioTrackTimedOut = false

        val wantsInternalAudio = settings.recordInternalAudio &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            hasRecordAudioPerm
        val wantsMicAudio = settings.recordMicAudio && hasRecordAudioPerm

        val audioLabel: String
        val startedOk: Boolean

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val codecOk = startMediaCodecPipeline(
                projection = projection,
                settings = settings,
                captureInternal = wantsInternalAudio,
                captureMic = wantsMicAudio
            )
            if (codecOk) {
                usingMediaCodecPipeline = true
                audioLabel = when {
                    internalAudioRecord != null && micAudioRecord != null -> "Game + Mic Audio"
                    internalAudioRecord != null -> "Internal Game Audio"
                    micAudioRecord != null -> "Mic Audio"
                    wantsInternalAudio || wantsMicAudio -> "Video Only (Audio unavailable)"
                    else -> "Video Only"
                }
                startedOk = true
            } else {
                stopInternalPipelines(finalizeMediaStore = false)
                if (!prepareOutputDestination()) {
                    cleanupProjectionOnly()
                    ScreenRecorderMonitorState.resetKeepLastSaved("Failed to create video file.")
                    stopSelf()
                    return
                }
                usingMediaCodecPipeline = false
                startedOk = startMediaRecorderPipeline(projection, settings, captureMic = wantsMicAudio)
                audioLabel = if (wantsMicAudio) "Mic Audio" else "Video Only"
            }
        } else {
            usingMediaCodecPipeline = false
            startedOk = startMediaRecorderPipeline(projection, settings, captureMic = wantsMicAudio)
            audioLabel = if (wantsMicAudio) "Mic Audio" else "Video Only"
        }

        if (!startedOk) {
            stopInternalPipelines(finalizeMediaStore = false)
            cleanupProjectionOnly()
            ScreenRecorderMonitorState.resetKeepLastSaved("Unable to record at ${recWidth}×${recHeight}.")
            stopSelf()
            return
        }

        runCatching { displayManager?.registerDisplayListener(displayListener, mainHandler) }

        startedAtMs = System.currentTimeMillis()
        ScreenRecorderMonitorState.update {
            it.copy(
                isRecording = true,
                isCountdown = false,
                countdownSeconds = 0,
                isPaused = false,
                elapsedSeconds = 0,
                width = recWidth,
                height = recHeight,
                fps = recFps,
                audioModeLabel = audioLabel,
                statusMessage = "${recWidth}×${recHeight} • ${recFps} FPS • $audioLabel"
            )
        }
        updateNotification()
        mainHandler.removeCallbacks(timerRunnable)
        mainHandler.post(timerRunnable)
    }

    private fun pauseRecording() {
        val st = ScreenRecorderMonitorState.state.value
        if (!st.isRecording || st.isPaused) return

        val ok = if (mediaRecorder != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching { mediaRecorder?.pause(); true }.getOrDefault(false)
            } else false
        } else {
            pausedFlag.set(true)
            ptsClock.pause()
            true
        }

        if (ok) {
            pauseStartedMs = System.currentTimeMillis()
            ScreenRecorderMonitorState.update {
                it.copy(isPaused = true, statusMessage = "Recording paused")
            }
            updateNotification()
        }
    }

    private fun resumeRecording() {
        val st = ScreenRecorderMonitorState.state.value
        if (!st.isRecording || !st.isPaused) return

        val ok = if (mediaRecorder != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                runCatching { mediaRecorder?.resume(); true }.getOrDefault(false)
            } else false
        } else {
            ptsClock.resume()
            pausedFlag.set(false)
            true
        }

        if (ok) {
            if (pauseStartedMs > 0L) {
                accumulatedPausedMs += (System.currentTimeMillis() - pauseStartedMs).coerceAtLeast(0L)
                pauseStartedMs = 0L
            }
            ScreenRecorderMonitorState.update {
                it.copy(
                    isPaused = false,
                    statusMessage = "${recWidth}×${recHeight} • ${recFps} FPS • ${it.audioModeLabel}"
                )
            }
            updateNotification()
        }
    }

    private fun prepareOutputDestination(): Boolean {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        outputName = "VanguardPulse_$stamp.mp4"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, outputName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/${RecordedVideoStore.RECORDER_FOLDER}"
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            val pfd = contentResolver.openFileDescriptor(uri, "rw") ?: run {
                runCatching { contentResolver.delete(uri, null, null) }
                return false
            }
            outputUri = uri
            outputPfd = pfd
            outputFile = null
            true
        } else {
            val dir = File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), RecordedVideoStore.RECORDER_FOLDER)
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, outputName)
            outputFile = file
            outputUri = Uri.fromFile(file)
            outputPfd = null
            true
        }
    }

    private fun startMediaRecorderPipeline(
        projection: MediaProjection,
        settings: RecorderSettings,
        captureMic: Boolean
    ): Boolean {
        return runCatching {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            if (captureMic) {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            recorder.setVideoSize(recWidth, recHeight)
            recorder.setVideoFrameRate(recFps)
            recorder.setVideoEncodingBitRate(settings.quality.bitrateMbps * 1_000_000)

            if (captureMic) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioSamplingRate(44100)
                recorder.setAudioEncodingBitRate(128_000)
            }

            val pfd = outputPfd
            if (pfd != null) {
                recorder.setOutputFile(pfd.fileDescriptor)
            } else {
                recorder.setOutputFile(outputFile?.absolutePath)
            }

            recorder.prepare()
            val surface = recorder.surface
            virtualDisplay = projection.createVirtualDisplay(
                "VanguardPulseRecorder",
                recWidth,
                recHeight,
                recDensityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                surface,
                null,
                mainHandler
            )
            recorder.start()
            mediaRecorder = recorder
            true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    private fun startMediaCodecPipeline(
        projection: MediaProjection,
        settings: RecorderSettings,
        captureInternal: Boolean,
        captureMic: Boolean
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val fd = outputPfd?.fileDescriptor ?: return false
            val muxer = MediaMuxer(fd, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            mediaMuxer = muxer

            val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, recWidth, recHeight).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, settings.quality.bitrateMbps * 1_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, recFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000L)
            }
            val vCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            vCodec.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val codecSurface = vCodec.createInputSurface()
            vCodec.start()
            videoEncoder = vCodec
            encoderInputSurface = codecSurface

            val glCompositor = RotationSafeSurfaceCompositor(
                encoderInputSurface = codecSurface,
                outputWidth = recWidth,
                outputHeight = recHeight,
                initialSourceWidth = liveSourceWidth,
                initialSourceHeight = liveSourceHeight,
                ptsClock = ptsClock,
                isPaused = { pausedFlag.get() }
            )
            if (!glCompositor.start()) {
                glCompositor.release()
                return false
            }
            val virtualSurface = glCompositor.inputSurface ?: run {
                glCompositor.release()
                return false
            }
            compositor = glCompositor

            val sampleRate = 44100
            val channelMask = AudioFormat.CHANNEL_IN_MONO
            val encoding = AudioFormat.ENCODING_PCM_16BIT
            val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelMask, encoding).coerceAtLeast(4096)

            val internalRec = if (captureInternal) {
                runCatching {
                    val config = AudioPlaybackCaptureConfiguration.Builder(projection)
                        .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                        .build()
                    AudioRecord.Builder()
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(encoding)
                                .setSampleRate(sampleRate)
                                .setChannelMask(channelMask)
                                .build()
                        )
                        .setBufferSizeInBytes(minBuf * 2)
                        .setAudioPlaybackCaptureConfig(config)
                        .build()
                        .takeIf { it.state == AudioRecord.STATE_INITIALIZED }
                }.getOrNull()
            } else null

            val micRec = if (captureMic) {
                runCatching {
                    AudioRecord(
                        MediaRecorder.AudioSource.MIC,
                        sampleRate,
                        channelMask,
                        encoding,
                        minBuf * 2
                    ).takeIf { it.state == AudioRecord.STATE_INITIALIZED }
                }.getOrNull()
            } else null

            internalAudioRecord = internalRec
            micAudioRecord = micRec
            expectAudioTrack = (internalRec != null || micRec != null)

            if (expectAudioTrack) {
                val audioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, minBuf * 2)
                }
                val aCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                aCodec.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                aCodec.start()
                audioEncoder = aCodec
            }

            synchronized(muxerLock) {
                videoTrackIndex = -1
                audioTrackIndex = -1
                muxerStarted = false
            }

            virtualDisplay = projection.createVirtualDisplay(
                "VanguardPulseRecorder",
                liveSourceWidth,
                liveSourceHeight,
                recDensityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                virtualSurface,
                null,
                mainHandler
            )

            encodingActive.set(true)
            videoDrainThread = Thread(
                { drainVideoLoop(vCodec) },
                "VanguardPulseVideoDrain"
            ).apply { start() }

            val aCodec = audioEncoder
            if (expectAudioTrack && aCodec != null) {
                runCatching { internalRec?.startRecording() }
                runCatching { micRec?.startRecording() }
                audioThread = Thread(
                    { pumpAndDrainAudioLoop(aCodec, internalRec, micRec, sampleRate) },
                    "VanguardPulseAudioPump"
                ).apply { start() }
            }

            // Safety guard: never allow a stalled audio track to block muxer start forever.
            if (expectAudioTrack) {
                mainHandler.postDelayed({
                    synchronized(muxerLock) {
                        if (encodingActive.get() && !muxerStarted && videoTrackIndex >= 0 && audioTrackIndex < 0) {
                            audioTrackTimedOut = true
                            expectAudioTrack = false
                            maybeStartMuxerLocked()
                        }
                    }
                }, 1500L)
            }
            true
        }.getOrDefault(false)
    }

    private fun drainVideoLoop(vCodec: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        var eosSeen = false
        while (!eosSeen) {
            val index = runCatching { vCodec.dequeueOutputBuffer(info, 20_000L) }.getOrElse { break }
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (videoTrackIndex == -1) {
                            videoTrackIndex = mediaMuxer?.addTrack(vCodec.outputFormat) ?: -1
                            maybeStartMuxerLocked()
                        }
                    }
                }
                index >= 0 -> {
                    val outBuf = vCodec.getOutputBuffer(index)
                    if (outBuf != null &&
                        (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                        info.size > 0 &&
                        !pausedFlag.get()
                    ) {
                        synchronized(muxerLock) {
                            if (muxerStarted && videoTrackIndex >= 0) {
                                info.presentationTimeUs = ptsClock.normalizeVideoPtsUs(info.presentationTimeUs)
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val writeOk = runCatching {
                                    mediaMuxer?.writeSampleData(videoTrackIndex, outBuf, info)
                                    true
                                }.getOrDefault(false)
                                if (writeOk) {
                                    videoFramesWritten.incrementAndGet()
                                }
                            }
                        }
                    }
                    runCatching { vCodec.releaseOutputBuffer(index, false) }
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        eosSeen = true
                    }
                }
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!encodingActive.get()) {
                        // Bounded drain after stop requested
                        break
                    }
                }
            }
        }
    }

    private fun pumpAndDrainAudioLoop(
        aCodec: MediaCodec,
        internalRec: AudioRecord?,
        micRec: AudioRecord?,
        sampleRate: Int
    ) {
        // 20ms frame chunks at 44.1kHz mono PCM16 (882 samples)
        val chunkSamples = (sampleRate / 50).coerceAtLeast(512)
        val intBuf = ShortArray(chunkSamples)
        val micBuf = ShortArray(chunkSamples)
        val byteBuf = ByteArray(chunkSamples * 2)
        val info = MediaCodec.BufferInfo()
        var eosQueued = false
        var eosSeen = false
        var eosDrainRetries = 0

        while (!eosSeen) {
            if (encodingActive.get()) {
                val rInt = if (internalRec != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    runCatching { internalRec.read(intBuf, 0, chunkSamples, AudioRecord.READ_NON_BLOCKING) }
                        .getOrDefault(0).coerceAtLeast(0)
                } else 0

                val rMic = if (micRec != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    runCatching { micRec.read(micBuf, 0, chunkSamples, AudioRecord.READ_NON_BLOCKING) }
                        .getOrDefault(0).coerceAtLeast(0)
                } else 0

                if (!pausedFlag.get() && !audioTrackTimedOut) {
                    val outSamples = maxOf(rInt, rMic, chunkSamples)
                    for (i in 0 until outSamples) {
                        val sInt = if (i < rInt) intBuf[i].toInt() else 0
                        val sMic = if (i < rMic) micBuf[i].toInt() else 0
                        val mixed = (sInt + sMic).coerceIn(-32768, 32767)
                        byteBuf[i * 2] = (mixed and 0xFF).toByte()
                        byteBuf[i * 2 + 1] = ((mixed shr 8) and 0xFF).toByte()
                    }
                    val bytesToWrite = outSamples * 2
                    val inIdx = runCatching { aCodec.dequeueInputBuffer(10_000L) }.getOrElse { -1 }
                    if (inIdx >= 0) {
                        val inBuf: ByteBuffer? = aCodec.getInputBuffer(inIdx)
                        inBuf?.clear()
                        val safeLen = minOf(bytesToWrite, inBuf?.remaining() ?: bytesToWrite)
                        inBuf?.put(byteBuf, 0, safeLen)
                        val ptsUs = ptsClock.normalizeAudioPtsUs()
                        runCatching { aCodec.queueInputBuffer(inIdx, 0, safeLen, ptsUs, 0) }
                    }
                }
            } else if (!eosQueued) {
                val inIdx = runCatching { aCodec.dequeueInputBuffer(20_000L) }.getOrElse { -1 }
                if (inIdx >= 0) {
                    val ptsUs = ptsClock.normalizeAudioPtsUs()
                    runCatching {
                        aCodec.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    }
                    eosQueued = true
                } else {
                    eosSeen = true
                }
            }

            val drainTimeoutUs = if (encodingActive.get()) 0L else 15_000L
            var outIdx = runCatching { aCodec.dequeueOutputBuffer(info, drainTimeoutUs) }.getOrElse { -1 }
            while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    synchronized(muxerLock) {
                        if (audioTrackIndex == -1 && !audioTrackTimedOut) {
                            audioTrackIndex = mediaMuxer?.addTrack(aCodec.outputFormat) ?: -1
                            maybeStartMuxerLocked()
                        }
                    }
                } else if (outIdx >= 0) {
                    val outBuf = aCodec.getOutputBuffer(outIdx)
                    if (outBuf != null &&
                        (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                        info.size > 0 &&
                        !pausedFlag.get()
                    ) {
                        synchronized(muxerLock) {
                            if (muxerStarted && audioTrackIndex >= 0 && !audioTrackTimedOut) {
                                info.presentationTimeUs = ptsClock.normalizeAudioPtsUs(info.presentationTimeUs)
                                outBuf.position(info.offset)
                                outBuf.limit(info.offset + info.size)
                                val writeOk = runCatching {
                                    mediaMuxer?.writeSampleData(audioTrackIndex, outBuf, info)
                                    true
                                }.getOrDefault(false)
                                if (writeOk) {
                                    audioFramesWritten.incrementAndGet()
                                }
                            }
                        }
                    }
                    runCatching { aCodec.releaseOutputBuffer(outIdx, false) }
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        eosSeen = true
                        break
                    }
                }
                outIdx = runCatching { aCodec.dequeueOutputBuffer(info, 0L) }.getOrElse { -1 }
            }

            if (encodingActive.get()) {
                runCatching { Thread.sleep(16L) }
            } else if (eosQueued && !eosSeen && outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                eosDrainRetries++
                if (eosDrainRetries >= 20) {
                    eosSeen = true
                }
            }
        }
    }

    private fun maybeStartMuxerLocked() {
        if (muxerStarted) return
        val videoReady = videoTrackIndex >= 0
        val audioReady = !expectAudioTrack || audioTrackIndex >= 0 || audioTrackTimedOut
        if (videoReady && audioReady) {
            runCatching {
                mediaMuxer?.start()
                muxerStarted = true
            }
        }
    }

    private fun stopRecordingAndFinalize(successMsg: String) {
        if (!stopInProgress.compareAndSet(false, true)) return
        mainHandler.removeCallbacks(countdownRunnable)
        mainHandler.removeCallbacks(timerRunnable)
        pendingStartBlock = null
        pausedFlag.set(false)
        runCatching { displayManager?.unregisterDisplayListener(displayListener) }

        val savedOk = stopInternalPipelines(finalizeMediaStore = true)
        cleanupProjectionOnly()

        val savedUri = if (savedOk) outputUri else null
        val savedName = if (savedOk) outputName.ifBlank { null } else null
        outputUri = null
        outputFile = null

        val finalMsg = if (savedOk) {
            successMsg
        } else {
            "Recording ended with no playable video frames. Please try again."
        }

        ScreenRecorderMonitorState.update {
            ScreenRecorderTelemetry(
                isRecording = false,
                isCountdown = false,
                countdownSeconds = 0,
                isPaused = false,
                elapsedSeconds = 0,
                lastSavedUri = savedUri ?: it.lastSavedUri,
                lastSavedName = savedName ?: it.lastSavedName,
                statusMessage = finalMsg
            )
        }
        stopSelf()
    }

    private fun stopInternalPipelines(finalizeMediaStore: Boolean): Boolean {
        val wasMuxerPipeline = usingMediaCodecPipeline
        val hadStartedMuxer = synchronized(muxerLock) { muxerStarted }

        encodingActive.set(false)

        // Stop GL compositor first so no more frames are pushed while draining EOS.
        runCatching { compositor?.release() }
        compositor = null

        runCatching { virtualDisplay?.release() }
        virtualDisplay = null

        if (wasMuxerPipeline) {
            runCatching { videoEncoder?.signalEndOfInputStream() }
        }

        runCatching { videoDrainThread?.join(1800L) }
        runCatching { audioThread?.join(1800L) }
        videoDrainThread = null
        audioThread = null

        runCatching { internalAudioRecord?.stop() }
        runCatching { internalAudioRecord?.release() }
        internalAudioRecord = null

        runCatching { micAudioRecord?.stop() }
        runCatching { micAudioRecord?.release() }
        micAudioRecord = null

        runCatching { videoEncoder?.stop() }
        runCatching { videoEncoder?.release() }
        videoEncoder = null

        runCatching { audioEncoder?.stop() }
        runCatching { audioEncoder?.release() }
        audioEncoder = null

        runCatching { encoderInputSurface?.release() }
        encoderInputSurface = null

        var muxerStopClean = false
        synchronized(muxerLock) {
            val allTracksHaveSamples = videoFramesWritten.get() > 0 &&
                (audioTrackIndex < 0 || audioFramesWritten.get() > 0)
            if (muxerStarted && allTracksHaveSamples) {
                muxerStopClean = runCatching {
                    mediaMuxer?.stop()
                    true
                }.getOrDefault(false)
            }
            runCatching { mediaMuxer?.release() }
            mediaMuxer = null
            muxerStarted = false
            videoTrackIndex = -1
            audioTrackIndex = -1
        }

        var mediaRecorderStoppedClean = false
        mediaRecorder?.let { rec ->
            mediaRecorderStoppedClean = runCatching {
                rec.stop()
                true
            }.getOrDefault(false)
            runCatching { rec.reset() }
            runCatching { rec.release() }
        }
        mediaRecorder = null

        val pfdSize = runCatching { outputPfd?.statSize ?: 0L }.getOrDefault(0L)
        runCatching { outputPfd?.close() }
        outputPfd = null

        val fileSize = pfdSize.takeIf { it > 0L } ?: runCatching { outputFile?.length() ?: 0L }.getOrDefault(0L)
        val hasValidVideo = if (wasMuxerPipeline) {
            hadStartedMuxer && muxerStopClean && videoFramesWritten.get() > 0 && fileSize > MIN_VALID_MP4_BYTES
        } else {
            mediaRecorderStoppedClean && fileSize > MIN_VALID_MP4_BYTES
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            outputUri?.let { uri ->
                if (finalizeMediaStore && hasValidVideo) {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.IS_PENDING, 0)
                    }
                    runCatching { contentResolver.update(uri, values, null, null) }
                } else {
                    runCatching { contentResolver.delete(uri, null, null) }
                }
            }
        } else if (!finalizeMediaStore || !hasValidVideo) {
            runCatching { outputFile?.delete() }
        }

        usingMediaCodecPipeline = false
        return finalizeMediaStore && hasValidVideo
    }

    private fun cleanupProjectionOnly() {
        runCatching { displayManager?.unregisterDisplayListener(displayListener) }
        runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
    }

    private fun buildNotification(): Notification {
        val st = ScreenRecorderMonitorState.state.value
        val openIntent = PendingIntent.getActivity(
            this,
            201,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            202,
            Intent(this, ScreenRecorderService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)

        when {
            st.isCountdown -> {
                val cancelIntent = PendingIntent.getService(
                    this,
                    205,
                    Intent(this, ScreenRecorderService::class.java).apply { action = ACTION_CANCEL_COUNTDOWN },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                builder
                    .setContentTitle("Screen Recorder")
                    .setContentText("Starting in ${st.countdownSeconds}s...")
                    .addAction(0, "Cancel", cancelIntent)
            }
            st.isRecording && st.isPaused -> {
                val resumeIntent = PendingIntent.getService(
                    this,
                    203,
                    Intent(this, ScreenRecorderService::class.java).apply { action = ACTION_RESUME },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                builder
                    .setContentTitle("Paused • ${RecordedVideoStore.formatDuration(st.elapsedSeconds * 1000L)}")
                    .setContentText("${st.width}×${st.height} • Tap Resume or Stop")
                    .addAction(0, "Resume", resumeIntent)
                    .addAction(0, "Stop", stopIntent)
            }
            st.isRecording -> {
                val pauseIntent = PendingIntent.getService(
                    this,
                    204,
                    Intent(this, ScreenRecorderService::class.java).apply { action = ACTION_PAUSE },
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                builder
                    .setContentTitle("Recording • ${RecordedVideoStore.formatDuration(st.elapsedSeconds * 1000L)}")
                    .setContentText("${st.width}×${st.height} @ ${st.fps} FPS • ${st.audioModeLabel}")
                    .addAction(0, "Pause", pauseIntent)
                    .addAction(0, "Stop", stopIntent)
            }
            else -> {
                builder
                    .setContentTitle("Screen Recorder")
                    .setContentText("Preparing capture...")
                    .addAction(0, "Stop", stopIntent)
            }
        }
        return builder.build()
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun startRecorderForegroundNotification(includeMicFgsType: Boolean) {
        val notification = buildNotification()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && includeMicFgsType) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(countdownRunnable)
        mainHandler.removeCallbacks(timerRunnable)
        pendingStartBlock = null
        if (!stopInProgress.get()) {
            stopInternalPipelines(finalizeMediaStore = true)
            cleanupProjectionOnly()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.recorder_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.recorder_notification_channel_desc)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "vanguard_screen_recorder_channel"
        const val NOTIFICATION_ID = 4002
        const val COUNTDOWN_SECONDS = 3
        private const val MIN_VALID_MP4_BYTES = 1024L
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val ACTION_STOP = "com.example.recorder.ACTION_STOP"
        const val ACTION_PAUSE = "com.example.recorder.ACTION_PAUSE"
        const val ACTION_RESUME = "com.example.recorder.ACTION_RESUME"
        const val ACTION_CANCEL_COUNTDOWN = "com.example.recorder.ACTION_CANCEL_COUNTDOWN"

        fun start(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenRecorderService::class.java).apply {
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun pause(context: Context) {
            val intent = Intent(context, ScreenRecorderService::class.java).apply {
                action = ACTION_PAUSE
            }
            context.startService(intent)
        }

        fun resume(context: Context) {
            val intent = Intent(context, ScreenRecorderService::class.java).apply {
                action = ACTION_RESUME
            }
            context.startService(intent)
        }

        fun cancelCountdown(context: Context) {
            val intent = Intent(context, ScreenRecorderService::class.java).apply {
                action = ACTION_CANCEL_COUNTDOWN
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenRecorderService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
