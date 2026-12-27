package com.tomasrepcik.sensorbox.recordinghost.sources.sensor

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File

/** Keeps one validated alarm file in private storage so playback also works offline. */
class SeismicAlarmAudio(private val context: Context) {
    internal val file: File get() = File(context.filesDir, "seismic-alarm.audio")

    fun hasCustomAudio(): Boolean = file.isFile

    fun importAudio(uri: Uri) {
        val staging = File.createTempFile("seismic-alarm-", ".audio", context.filesDir)
        try {
            copyAudio(uri, staging)
            val metadata = MediaMetadataRetriever()
            try {
                metadata.setDataSource(staging.path)
                require(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
            } finally {
                metadata.release()
            }
            check(staging.renameTo(file))
        } finally {
            staging.delete()
        }
    }

    private fun copyAudio(uri: Uri, staging: File) {
        checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            staging.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0
                var read = input.read(buffer)
                while (read >= 0) {
                    total += read
                    require(total <= MAX_AUDIO_BYTES)
                    output.write(buffer, 0, read)
                    read = input.read(buffer)
                }
            }
        }
    }

    fun useSystemAlarm() {
        check(!file.exists() || file.delete())
    }

    private companion object {
        const val MAX_AUDIO_BYTES = 25 * 1024 * 1024
    }
}
