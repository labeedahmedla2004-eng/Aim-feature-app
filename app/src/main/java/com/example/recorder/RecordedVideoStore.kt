package com.example.recorder

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.util.Locale

object RecordedVideoStore {

    const val RECORDER_FOLDER = "VanguardPulse"

    fun loadSavedRecordings(context: Context): List<RecordedVideoItem> {
        val list = mutableListOf<RecordedVideoItem>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.DATE_ADDED
            )
            val selection = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Video.Media.IS_PENDING} = 0"
            val selectionArgs = arrayOf("%$RECORDER_FOLDER%")
            val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

            runCatching {
                context.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    sortOrder
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                    val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                        list.add(
                            RecordedVideoItem(
                                uri = uri,
                                displayName = cursor.getString(nameCol) ?: "VanguardPulse_Rec.mp4",
                                durationMs = cursor.getLong(durCol).coerceAtLeast(0L),
                                sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L),
                                width = cursor.getInt(wCol).coerceAtLeast(0),
                                height = cursor.getInt(hCol).coerceAtLeast(0),
                                dateAddedSec = cursor.getLong(dateCol).coerceAtLeast(0L)
                            )
                        )
                    }
                }
            }
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), RECORDER_FOLDER)
            if (dir.exists()) {
                dir.listFiles()
                    ?.filter { it.isFile && it.extension.equals("mp4", ignoreCase = true) }
                    ?.sortedByDescending { it.lastModified() }
                    ?.forEach { file ->
                        list.add(
                            RecordedVideoItem(
                                uri = Uri.fromFile(file),
                                displayName = file.name,
                                durationMs = 0L,
                                sizeBytes = file.length(),
                                width = 0,
                                height = 0,
                                dateAddedSec = file.lastModified() / 1000L
                            )
                        )
                    }
            }
        }
        return list
    }

    fun openRecording(context: Context, item: RecordedVideoItem): Boolean {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(item.uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareRecording(context: Context, item: RecordedVideoItem): Boolean {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, item.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Gameplay Recording").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun deleteRecording(context: Context, item: RecordedVideoItem): Boolean {
        return if (item.uri.scheme == "file") {
            runCatching { File(item.uri.path ?: "").delete() }.getOrDefault(false)
        } else {
            runCatching { context.contentResolver.delete(item.uri, null, null) > 0 }.getOrDefault(false)
        }
    }

    fun formatDuration(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).toInt().coerceAtLeast(0)
        val mins = totalSec / 60
        val secs = totalSec % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun formatSize(sizeBytes: Long): String {
        if (sizeBytes < 1024L) return "$sizeBytes B"
        val kb = sizeBytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
