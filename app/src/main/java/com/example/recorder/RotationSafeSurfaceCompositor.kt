package com.example.recorder

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Offscreen EGL14 + OpenGL ES 2.0 SurfaceTexture compositor that sits between
 * VirtualDisplay and MediaCodec's input Surface.
 *
 * Benefits:
 * - Supports live screen rotation (Portrait <-> Landscape) inside a single continuous MP4
 *   by dynamically updating the SurfaceTexture buffer size and aspect-fitting the image.
 * - Stamps every rendered frame with a zero-based monotonic PTS from [RecorderPtsClock],
 *   eliminating multi-hour fake duration metadata bugs.
 * - Re-emits the latest frame at a steady heartbeat when the screen is static.
 */
class RotationSafeSurfaceCompositor(
    private val encoderInputSurface: Surface,
    private val outputWidth: Int,
    private val outputHeight: Int,
    initialSourceWidth: Int,
    initialSourceHeight: Int,
    private val ptsClock: RecorderPtsClock,
    private val isPaused: () -> Boolean,
    private val onFirstFrameRendered: () -> Unit = {}
) {
    private val glThread = HandlerThread("VanguardPulseGlRecorder")
    private var glHandler: Handler? = null

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    private var oesTextureId: Int = 0
    private var glProgram: Int = 0
    private var uTexMatrixLoc: Int = -1
    private var uScaleLoc: Int = -1
    private var aPosLoc: Int = -1
    private var aTexLoc: Int = -1

    private var surfaceTexture: SurfaceTexture? = null
    var inputSurface: Surface? = null
        private set

    @Volatile private var sourceWidth: Int = initialSourceWidth.coerceAtLeast(16)
    @Volatile private var sourceHeight: Int = initialSourceHeight.coerceAtLeast(16)
    @Volatile private var released: Boolean = false
    private val frameAvailable = AtomicBoolean(false)
    private val firstFrameSignaled = AtomicBoolean(false)
    private val texMatrix = FloatArray(16)

    private val vertexBuffer: FloatBuffer = ByteBuffer.allocateDirect(QUAD_COORDS.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(QUAD_COORDS)
            position(0)
        }

    private val texBuffer: FloatBuffer = ByteBuffer.allocateDirect(TEX_COORDS.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(TEX_COORDS)
            position(0)
        }

    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            if (released) return
            drawFrame(updateTexImage = frameAvailable.getAndSet(false))
            glHandler?.postDelayed(this, HEARTBEAT_MS)
        }
    }

    fun start(): Boolean {
        glThread.start()
        val handler = Handler(glThread.looper)
        glHandler = handler

        val latch = CountDownLatch(1)
        var initOk = false
        handler.post {
            initOk = initEglAndGl()
            latch.countDown()
        }
        return runCatching {
            latch.await(2500L, TimeUnit.MILLISECONDS) && initOk
        }.getOrDefault(false)
    }

    fun updateSourceSize(newWidth: Int, newHeight: Int) {
        if (released || newWidth < 16 || newHeight < 16) return
        sourceWidth = newWidth
        sourceHeight = newHeight
        glHandler?.post {
            if (released) return@post
            runCatching {
                surfaceTexture?.setDefaultBufferSize(sourceWidth, sourceHeight)
            }
            drawFrame(updateTexImage = frameAvailable.getAndSet(false))
        }
    }

    fun release() {
        if (released) return
        released = true
        val handler = glHandler
        if (handler != null) {
            handler.removeCallbacksAndMessages(null)
            val latch = CountDownLatch(1)
            handler.post {
                releaseGlResources()
                latch.countDown()
            }
            runCatching { latch.await(1500L, TimeUnit.MILLISECONDS) }
            glThread.quitSafely()
        }
        glHandler = null
    }

    private fun initEglAndGl(): Boolean {
        return runCatching {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) return false

            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false

            val attribWithRecordable = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE
            )
            val attribFallback = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            val choseRecordable = EGL14.eglChooseConfig(
                eglDisplay, attribWithRecordable, 0, configs, 0, 1, numConfigs, 0
            ) && numConfigs[0] > 0
            if (!choseRecordable) {
                EGL14.eglGetError() // clear any EGL_BAD_ATTRIBUTE from emulator
                if (!EGL14.eglChooseConfig(eglDisplay, attribFallback, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
                    return false
                }
            }

            val ctxAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
            )
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) return false

            val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], encoderInputSurface, surfaceAttribs, 0)
            if (eglSurface == EGL14.EGL_NO_SURFACE) return false

            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return false
            EGL14.eglGetError() // reset error state after context activation

            glProgram = buildProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            if (glProgram == 0) return false
            aPosLoc = GLES20.glGetAttribLocation(glProgram, "aPosition")
            aTexLoc = GLES20.glGetAttribLocation(glProgram, "aTexCoord")
            uTexMatrixLoc = GLES20.glGetUniformLocation(glProgram, "uTexMatrix")
            uScaleLoc = GLES20.glGetUniformLocation(glProgram, "uScale")

            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            oesTextureId = textures[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            val st = SurfaceTexture(oesTextureId).apply {
                setDefaultBufferSize(sourceWidth, sourceHeight)
                setOnFrameAvailableListener({
                    if (!released) {
                        frameAvailable.set(true)
                        glHandler?.post {
                            if (!released && frameAvailable.getAndSet(false)) {
                                drawFrame(updateTexImage = true)
                            }
                        }
                    }
                }, glHandler)
            }
            surfaceTexture = st
            inputSurface = Surface(st)

            // Draw initial black/cleared frame right away so encoder initializes cleanly
            glHandler?.postDelayed(heartbeatRunnable, HEARTBEAT_MS)
            true
        }.getOrDefault(false)
    }

    private fun drawFrame(updateTexImage: Boolean) {
        if (released || eglDisplay == EGL14.EGL_NO_DISPLAY || eglSurface == EGL14.EGL_NO_SURFACE) return
        val st = surfaceTexture ?: return
        if (isPaused()) return

        runCatching {
            if (updateTexImage) {
                st.updateTexImage()
                st.getTransformMatrix(texMatrix)
            }
            if (!firstFrameSignaled.get() && !updateTexImage) {
                // Wait for the first real frame from VirtualDisplay before emitting video frames.
                return
            }

            GLES20.glViewport(0, 0, outputWidth, outputHeight)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

            val fit = RotationFitCalculator.computeFitScale(
                outputWidth = outputWidth,
                outputHeight = outputHeight,
                sourceWidth = sourceWidth,
                sourceHeight = sourceHeight
            )

            GLES20.glUseProgram(glProgram)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTextureId)
            GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0)
            GLES20.glUniform2f(uScaleLoc, fit.scaleX, fit.scaleY)

            vertexBuffer.position(0)
            GLES20.glEnableVertexAttribArray(aPosLoc)
            GLES20.glVertexAttribPointer(aPosLoc, 2, GLES20.GL_FLOAT, false, 0, vertexBuffer)

            texBuffer.position(0)
            GLES20.glEnableVertexAttribArray(aTexLoc)
            GLES20.glVertexAttribPointer(aTexLoc, 2, GLES20.GL_FLOAT, false, 0, texBuffer)

            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

            val ptsNs = ptsClock.nextFrameTimestampNs()
            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, ptsNs)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)

            if (firstFrameSignaled.compareAndSet(false, true)) {
                onFirstFrameRendered()
            }
        }
    }

    private fun releaseGlResources() {
        runCatching { inputSurface?.release() }
        inputSurface = null
        runCatching { surfaceTexture?.release() }
        surfaceTexture = null

        if (oesTextureId != 0) {
            runCatching { GLES20.glDeleteTextures(1, intArrayOf(oesTextureId), 0) }
            oesTextureId = 0
        }
        if (glProgram != 0) {
            runCatching { GLES20.glDeleteProgram(glProgram) }
            glProgram = 0
        }
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            runCatching {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            }
            if (eglSurface != EGL14.EGL_NO_SURFACE) {
                runCatching { EGL14.eglDestroySurface(eglDisplay, eglSurface) }
                eglSurface = EGL14.EGL_NO_SURFACE
            }
            if (eglContext != EGL14.EGL_NO_CONTEXT) {
                runCatching { EGL14.eglDestroyContext(eglDisplay, eglContext) }
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            runCatching { EGL14.eglTerminate(eglDisplay) }
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
    }

    private fun buildProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vShader = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val fShader = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        if (vShader == 0 || fShader == 0) return 0
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vShader)
        GLES20.glAttachShader(program, fShader)
        GLES20.glLinkProgram(program)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vShader)
        GLES20.glDeleteShader(fShader)
        if (linkStatus[0] == 0) {
            GLES20.glDeleteProgram(program)
            return 0
        }
        return program
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    companion object {
        private const val EGL_RECORDABLE_ANDROID = 0x3142
        private const val HEARTBEAT_MS = 100L

        private val QUAD_COORDS = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f
        )

        private val TEX_COORDS = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f
        )

        private const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec4 aTexCoord;
            uniform mat4 uTexMatrix;
            uniform vec2 uScale;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = vec4(aPosition.x * uScale.x, aPosition.y * uScale.y, aPosition.z, 1.0);
                vTexCoord = (uTexMatrix * aTexCoord).xy;
            }
        """

        private const val FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTexCoord;
            uniform samplerExternalOES sTexture;
            void main() {
                gl_FragColor = texture2D(sTexture, vTexCoord);
            }
        """
    }
}
