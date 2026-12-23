package app.linkvideo

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore.Downloads
import java.io.File
import java.io.IOException
import java.util.Locale

internal data class SavedVideo(val uri: Uri, val name: String, val mimeType: String, val bytes: Long)

internal class MediaLibrary(context: Context) {
    private val resolver = context.contentResolver
    private val collection = Downloads.getContentUri(MediaStoreVolume)
    private val folder = "${Environment.DIRECTORY_DOWNLOADS}/LinkVideo/"

    fun save(file: File, checkActive: () -> Unit): SavedVideo {
        checkActive()
        val mimeType = mime(file.extension) ?: throw IOException("Unrecognized video format")
        val values = ContentValues().apply {
            put(Downloads.DISPLAY_NAME, file.name)
            put(Downloads.MIME_TYPE, mimeType)
            put(Downloads.RELATIVE_PATH, folder)
            put(Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("Unable to create download")
        var published = false
        try {
            val output = resolver.openOutputStream(uri, "w") ?: throw IOException("Unable to write download")
            output.use { stream ->
                file.inputStream().use { input ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        checkActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        stream.write(buffer, 0, count)
                    }
                }
            }
            checkActive()
            val name = resolver.query(uri, arrayOf(Downloads.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: file.name
            val ready = ContentValues().apply { put(Downloads.IS_PENDING, 0) }
            if (resolver.update(uri, ready, null, null) != 1) throw IOException("Unable to publish download")
            published = true
            return SavedVideo(uri, name, mimeType, file.length())
        } finally {
            if (!published) runCatching { resolver.delete(uri, null, null) }
        }
    }

    fun recent(): List<SavedVideo> {
        val columns = arrayOf(Downloads._ID, Downloads.DISPLAY_NAME, Downloads.MIME_TYPE, Downloads.SIZE)
        val cursor = resolver.query(
            collection, columns, "${Downloads.RELATIVE_PATH} = ? AND ${Downloads.IS_PENDING} = 0",
            arrayOf(folder), "${Downloads.DATE_ADDED} DESC, ${Downloads._ID} DESC"
        ) ?: throw IOException("Unable to read downloads")
        return cursor.use {
            buildList {
                while (size < 50 && it.moveToNext()) {
                    val type = it.getString(2) ?: continue
                    if (type.startsWith("video/")) add(
                        SavedVideo(ContentUris.withAppendedId(collection, it.getLong(0)), it.getString(1), type, it.getLong(3))
                    )
                }
            }
        }
    }

    companion object {
        private const val MediaStoreVolume = "external_primary"

        fun mime(extension: String): String? = when (extension.lowercase(Locale.ROOT)) {
            "mp4", "m4v" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mov" -> "video/quicktime"
            "flv" -> "video/x-flv"
            "3gp" -> "video/3gpp"
            "ts" -> "video/mp2t"
            else -> null
        }
    }
}
