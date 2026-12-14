package io.github.bbzq.feats.hook.comment

/** Map the host's reply.v1 objects without linking host classes into the module. */
internal class CommentAuthorFilter(
    private val rules: CommentAuthorRules,
    private val blockBots: Boolean,
    private val blockCalls: Boolean,
    private val flagged: ((Long) -> Boolean)?,
    private val read: (Any, String) -> Any?,
) {
    private fun Any.mid(): Long? = (read(this, "getMid") as? Number)?.toLong()?.takeIf { it > 0 }
    private fun Any.name(): String? = (read(this, "getName") as? String)?.takeIf { it.isNotBlank() }
    private fun Any.basic(): Any? = read(this, "getMemberV2")?.let { read(it, "getBasic") }

    fun matches(reply: Any): Boolean {
        if (rules.active || blockBots || flagged != null) {
            val mid = reply.mid() ?: read(reply, "getMember")?.mid() ?: reply.basic()?.mid()
            if (mid != null && (rules.matchesMid(mid) || blockBots && mid in bots || flagged?.invoke(mid) == true)) {
                return true
            }
            if (rules.needsName) {
                val name = read(reply, "getMember")?.name() ?: reply.basic()?.name()
                if (name != null && rules.matchesName(name)) return true
            }
        }
        return blockCalls && callsBot(reply)
    }

    private fun callsBot(reply: Any): Boolean {
        val content = read(reply, "getContent") ?: return false
        val mentions = read(content, "getAtNameToMidMap") as? Map<*, *>
        val members = read(content, "getMembersMap") as? Map<*, *>
        if (mentions.isNullOrEmpty() && members.isNullOrEmpty()) return false
        val parent = read(reply, "getParentReplyMember")
        val parentMid = parent?.mid()
        // A reply prefix is not an explicit summons. If metadata is incomplete, prefer a miss.
        val parentName = if (parentMid == null) parent?.name() ?: (read(content, "getMessage") as? String)
            ?.let { replyPrefix.find(it)?.groupValues?.get(1) } else null
        fun summoned(mid: Long?, name: String?): Boolean = mid != null && mid in bots && mid != parentMid &&
            (parentName == null || name != null && name.removePrefix("@") != parentName)
        return mentions?.any { (name, id) -> summoned((id as? Number)?.toLong(), name as? String) } == true ||
            members?.values?.any { member -> member != null && summoned(member.mid(), member.name()) } == true
    }

    private companion object {
        // Public utility bots only. No fuzzy name matching or inferred AI identities.
        val bots = setOf(
            1141159409L, // AI视频小助理
            1692825065L, // AI笔记侠
            690155730L, // AI视频助手
            3494380876859618L, // 课代表猫
            1168527940L, // AI课代表呀
            473018527L, // AI视频总结
        )
        val replyPrefix = Regex("""^\s*回复\s*@([^\s:：@]+)\s*[:：]""")
    }
}
