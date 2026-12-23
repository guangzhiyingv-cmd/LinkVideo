package app.linkvideo

import java.net.URI
import java.util.Locale

internal enum class Platform(val label: String, val hosts: Set<String>) {
    YOUTUBE("YouTube", setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be")),
    X("X（推特）", setOf("x.com", "www.x.com", "twitter.com", "www.twitter.com", "mobile.twitter.com")),
    BILIBILI("哔哩哔哩", setOf("bilibili.com", "www.bilibili.com", "m.bilibili.com", "b23.tv")),
    DOUYIN("抖音", setOf("douyin.com", "www.douyin.com", "m.douyin.com", "v.douyin.com", "iesdouyin.com", "www.iesdouyin.com"))
}

internal data class VideoLink(val url: String, val platform: Platform)

internal object LinkInput {
    const val MAX_TEXT = 8192
    private val candidates = Regex("""https?://[^\s<>"'“”‘’《》，。！？；]+""", RegexOption.IGNORE_CASE)
    private val youtubeId = Regex("""[a-zA-Z0-9_-]{11}""")
    private val youtubePath = Regex("""/(?:shorts|live|embed)/[a-zA-Z0-9_-]{11}/?""")
    private val statusPath = Regex("""/(?:[a-zA-Z0-9_]+|i/web)/status/[0-9]+(?:/video/[0-9]+)?/?""")
    private val biliPath = Regex("""/video/(?:BV[a-zA-Z0-9]+|av[0-9]+)/?""")
    private val douyinPath = Regex("""/(?:share/)?video/[0-9]+/?""")
    private val shortPath = Regex("""/[a-zA-Z0-9_-]+/?""")

    fun parse(text: String): VideoLink? = candidates.findAll(text.take(MAX_TEXT))
        .mapNotNull { candidate -> single(candidate.value.trimEnd('.', ',', ';', '!', ')', ']', '}', '）', '】')) }
        .firstOrNull()

    private fun single(text: String): VideoLink? {
        if (text.length > 2048) return null
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (!host.equals(uri.rawAuthority, ignoreCase = true)) return null
        val platform = Platform.entries.firstOrNull { host in it.hosts } ?: return null
        val path = uri.rawPath
        val valid = when (platform) {
            Platform.YOUTUBE -> when {
                host == "youtu.be" -> youtubeId.matches(path.trim('/'))
                path == "/watch" -> uri.rawQuery.orEmpty().split('&')
                    .any { it.startsWith("v=") && youtubeId.matches(it.removePrefix("v=")) }
                else -> youtubePath.matches(path)
            }
            Platform.X -> statusPath.matches(path)
            Platform.BILIBILI -> if (host == "b23.tv") shortPath.matches(path) else biliPath.matches(path)
            Platform.DOUYIN -> if (host == "v.douyin.com") shortPath.matches(path) else douyinPath.matches(path)
        }
        if (!valid) return null
        return VideoLink("https://" + host + path + uri.rawQuery?.let { "?$it" }.orEmpty(), platform)
    }
}

internal enum class Quality(val sort: String, val label: Int) {
    BEST("res,ext:mp4:m4a", R.string.best),
    BALANCED("res:720,ext:mp4:m4a", R.string.balanced),
    COMPACT("res:480,ext:mp4:m4a", R.string.compact)
}
