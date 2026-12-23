package app.linkvideo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkInputTest {
    @Test
    fun acceptsVideoUrlsAndSharedText() {
        val examples = mapOf(
            "打开链接 https://www.youtube.com/watch?v=jNQXAC9IVRw&t=20s" to Platform.YOUTUBE,
            "看这个（https://youtu.be/jNQXAC9IVRw）" to Platform.YOUTUBE,
            "https://www.youtube.com/shorts/jNQXAC9IVRw" to Platform.YOUTUBE,
            "https://x.com/account/status/12345" to Platform.X,
            "https://mobile.twitter.com/i/web/status/12345" to Platform.X,
            "【投稿】https://www.bilibili.com/video/BV1xx411c7mD/?t=9。" to Platform.BILIBILI,
            "https://b23.tv/Abc123" to Platform.BILIBILI,
            "5.01 复制打开抖音 https://v.douyin.com/AbC12/ 07/12" to Platform.DOUYIN,
            "https://www.douyin.com/video/123456" to Platform.DOUYIN
        )
        for ((example, expected) in examples) {
            assertEquals(example, expected, LinkInput.parse(example)?.platform)
        }
    }

    @Test
    fun rejectsLookalikesCredentialsPortsAndNonVideoPages() {
        val examples = listOf(
            "https://youtube.com.example.org/watch?v=jNQXAC9IVRw",
            "https://x.com@evil.example/account/status/123",
            "https://creds@x.com/account/status/123",
            "https://x.com:8443/account/status/123",
            "file:///x.com/account/status/123",
            "https://x.com/account",
            "https://www.youtube.com/playlist?list=PL_123",
            "https://www.youtube.com/watch?v=short",
            "https://www.bilibili.com/",
            "https://www.douyin.com/user/123"
        )
        examples.forEach { assertNull(it, LinkInput.parse(it)) }
    }

    @Test
    fun upgradesSchemeAndKeepsQueryWithoutFragmentOrSharePunctuation() {
        assertEquals(
            "https://www.youtube.com/watch?v=jNQXAC9IVRw&t=9s",
            LinkInput.parse("无关 https://example.org/ http://WWW.YOUTUBE.COM/watch?v=jNQXAC9IVRw&t=9s#detail。")?.url
        )
    }

    @Test
    fun limitsInputAndChoosesFirstSupportedLink() {
        assertNull(LinkInput.parse("a".repeat(LinkInput.MAX_TEXT) + " https://x.com/account/status/12345"))
        assertEquals(
            Platform.X, LinkInput.parse("https://x.com/account/status/12345 https://b23.tv/Abc123")?.platform
        )
    }
}
