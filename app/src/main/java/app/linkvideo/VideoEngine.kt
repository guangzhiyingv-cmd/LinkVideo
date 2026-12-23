package app.linkvideo

import android.content.Context
import android.os.SystemClock
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.io.IOException

internal object VideoEngine {
    private const val OUTPUT_MARKER = "LINKVIDEO_FILE:"

    fun initialize(context: Context) {
        YoutubeDL.init(context)
        FFmpeg.init(context)
    }

    fun download(link: VideoLink, quality: Quality, directory: File, id: String, progress: (Int) -> Unit): File {
        val request = YoutubeDLRequest(link.url)
            .addOption("--ignore-config")
            .addOption("--no-plugin-dirs")
            .addOption("--no-playlist")
            .addOption("--playlist-items", "1")
            .addOption("--match-filters", "!is_live")
            .addOption("--socket-timeout", 20)
            .addOption("--retries", 2)
            .addOption("--fragment-retries", 2)
            .addOption("--no-simulate")
            .addOption("--newline")
            .addOption("--progress")
            .addOption("--progress-delta", "0.4")
            .addOption("--windows-filenames")
            .addOption("-f", "bv+ba/b/bv")
            .addOption("-S", quality.sort)
            .addOption("--merge-output-format", "mp4/mkv")
            .addOption("-P", directory.absolutePath)
            .addOption("-o", "%(title).120B [%(id).32B].%(ext)s")
            .addOption("--print", "after_move:${OUTPUT_MARKER}%(filepath)s")

        var lastUpdate = Long.MIN_VALUE
        val response = YoutubeDL.execute(request, id, false) { percent, _, _ ->
            val now = SystemClock.elapsedRealtime()
            if (percent.isFinite() && percent >= 0 && (lastUpdate == Long.MIN_VALUE || now - lastUpdate >= 400)) {
                progress(percent.toInt().coerceIn(0, 99))
                lastUpdate = now
            }
        }
        val path = response.out.lineSequence().lastOrNull { it.startsWith(OUTPUT_MARKER) }
            ?.removePrefix(OUTPUT_MARKER)?.trim()?.takeIf(String::isNotEmpty)
            ?: throw NoVideoException()
        val file = File(path).canonicalFile
        if (file.parentFile != directory.canonicalFile || !file.isFile || file.length() == 0L ||
            MediaLibrary.mime(file.extension) == null
        ) throw NoVideoException()
        return file
    }
}

internal class NoVideoException : IOException()
