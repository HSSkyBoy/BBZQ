package io.github.bbzq.feats.hook.comment

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentAuthorFilterTest {
    private val bot = 1141159409L
    private val member = mapOf("getMid" to bot, "getName" to "AI视频小助理")

    private fun filter(
        raw: String = "",
        bots: Boolean = false,
        calls: Boolean = false,
        flagged: ((Long) -> Boolean)? = null,
    ) = CommentAuthorFilter(CommentAuthorRules.compile(raw), bots, calls, flagged) { node, getter ->
        (node as? Map<*, *>)?.get(getter)
    }

    @Test fun exactIsLiteralWhileKeywordsFoldCaseAndWidth() {
        val rules = CommentAuthorRules.compile("\n =Abc \r\nＡ.猫\n/^bili_[0-9]+$/\nuid:3747574838202103")
        assertTrue(rules.matchesMid(3747574838202103L))
        assertFalse(rules.matchesMid(0))
        assertTrue(rules.matchesName(" Abc "))
        assertFalse(rules.matchesName("abc"))
        assertFalse(rules.matchesName("Abcd"))
        assertTrue(rules.matchesName("小a．猫"))
        assertFalse(rules.matchesName("小a猫"))
        assertTrue(rules.matchesName("BILI_１２３"))
        assertFalse(rules.matchesName("不是bili_123"))
    }

    @Test fun invalidImportDoesNotPartiallyFilter() {
        for (bad in listOf("=", "uid:0", "uid:xyz", "uid:9223372036854775808", "/[/", "/a*/", "/x", "x".repeat(129))) {
            val raw = "正常\n$bad"
            assertTrue(CommentAuthorRules.validationError(raw)?.contains("第 2 行") == true)
            assertFalse(CommentAuthorRules.compile(raw).active)
        }
        assertTrue(CommentAuthorRules.compile("x\n".repeat(128)).active)
        assertNotNull(CommentAuthorRules.validationError("x\n".repeat(129)))
    }

    @Test fun memberVersionsAndMissingMetadata() {
        val legacy = mapOf("getMember" to member)
        val modern = mapOf("getMemberV2" to mapOf("getBasic" to member))
        for (reply in listOf(legacy, modern)) {
            assertTrue(filter("小助理").matches(reply))
            assertTrue(filter("uid:$bot").matches(reply))
            assertTrue(filter(bots = true).matches(reply))
            assertFalse(filter(calls = true).matches(reply))
            assertFalse(filter().matches(reply))
        }
        assertFalse(filter("小助理", bots = true, calls = true).matches(Any()))
        assertFalse(filter(bots = true).matches(mapOf("getMid" to 7L, "getMember" to member)))
    }

    @Test fun activeMentionIsNotAnOrdinaryReplyOrPlainText() {
        val calls = filter(calls = true)
        val content = mapOf("getAtNameToMidMap" to mapOf("AI视频小助理" to bot), "getMembersMap" to mapOf(bot to member))
        val reply = mapOf("getContent" to content)
        assertTrue(calls.matches(reply))
        assertTrue(calls.matches(mapOf("getContent" to content.filterKeys { it == "getMembersMap" })))
        assertTrue(calls.matches(mapOf("getContent" to content.filterKeys { it == "getAtNameToMidMap" })))
        assertFalse(filter(bots = true).matches(reply))
        assertFalse(calls.matches(mapOf("getContent" to mapOf("getMessage" to "@AI视频小助理"))))
        assertFalse(calls.matches(reply + ("getParentReplyMember" to member)))
        assertFalse(calls.matches(mapOf("getContent" to content + ("getMessage" to "回复 @AI视频小助理：谢谢"))))
        assertTrue(calls.matches(reply + ("getParentReplyMember" to mapOf("getMid" to 9L))))
    }

    @Test fun noticeOnlyMatchesObservedIdNotNameOrText() {
        val cache = AiNoticeCache()
        val filter = filter(flagged = cache::contains)
        val reply = mapOf("getMid" to 9L, "getMember" to member)
        assertFalse(filter.matches(reply))
        cache.observe(9, "此账号疑为AI账号，请注意甄别内容真实性")
        assertTrue(filter.matches(reply))
        assertFalse(filter.matches(mapOf("getMid" to 10L, "getMember" to member)))
    }
}
