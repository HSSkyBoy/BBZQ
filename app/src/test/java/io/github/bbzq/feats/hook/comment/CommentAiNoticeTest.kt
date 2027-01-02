package io.github.bbzq.feats.hook.comment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentAiNoticeTest {
    private val notice = "此账号疑为AI账号，请注意甄别内容真实性"

    @Test
    fun onlyReadsIdsFromExplicitSpaceLinks() {
        assertEquals(42L, spaceMid("bilibili://space/42?from=search"))
        assertEquals(42L, spaceMid("bilibili://author/42/"))
        assertNull(spaceMid("bilibili://author/42/**"))
        for (uri in listOf(null, "42", "bilibili://video/42", "bilibili://space/0", "bilibili://space/42/video")) {
            assertNull(spaceMid(uri))
        }
    }

    @Test
    fun matchesOnlyTheCompleteNoticeIgnoringSpacingAndPunctuation() {
        val cache = AiNoticeCache()
        cache.observe(1, notice)
        cache.observe(2, " 此账号疑为　AI 账号,\n请注意甄别内容真实性。")
        assertTrue(cache.contains(1))
        assertTrue(cache.contains(2))
        listOf(null, "", "此账号疑为AI账号", "转载：$notice", "${notice}测试", notice.replace("疑为", "不是"),
            notice.replace("AI", "ai"), "🤖$notice").forEach { text ->
            cache.observe(3, text)
            assertFalse(cache.contains(3))
        }
    }

    @Test
    fun rejectsInvalidIdsAndRetainsOnlyRecentPositiveObservations() {
        val cache = AiNoticeCache(capacity = 2)
        cache.observe(0, notice)
        cache.observe(-1, notice)
        assertFalse(cache.contains(0))
        assertFalse(cache.contains(-1))
        cache.observe(1, notice)
        cache.observe(2, notice)
        cache.observe(1, notice)
        cache.observe(3, "其他平台提示")
        assertTrue(cache.contains(2))
        cache.observe(Long.MAX_VALUE, notice)
        assertFalse(cache.contains(2))
        assertTrue(cache.contains(1))
        assertTrue(cache.contains(Long.MAX_VALUE))
        assertFalse(AiNoticeCache().contains(1))
    }
}
