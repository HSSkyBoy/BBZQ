package io.github.bbzq.feats.hook.comment

import com.google.re2j.Pattern
import com.google.re2j.PatternSyntaxException

/** Immutable after parsing. Never compile expressions on the per-reply path. */
internal class CommentAuthorRules private constructor() {
    private val mids = mutableSetOf<Long>()
    private val exact = mutableSetOf<String>()
    private val words = mutableSetOf<String>()
    private val patterns = mutableListOf<Pattern>()

    val needsName: Boolean get() = exact.isNotEmpty() || words.isNotEmpty() || patterns.isNotEmpty()
    val active: Boolean get() = mids.isNotEmpty() || needsName

    fun matchesMid(mid: Long): Boolean = mid in mids

    fun matchesName(name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed in exact) return true
        val folded = halfWidth(trimmed)
        return words.any { folded.contains(it, ignoreCase = true) } || patterns.any { it.matcher(folded).find() }
    }

    private fun parse(raw: String): String? {
        var count = 0
        raw.lineSequence().forEachIndexed { index, line ->
            val rule = line.trim()
            if (rule.isEmpty()) return@forEachIndexed
            val prefix = "第 ${index + 1} 行："
            if (++count > 128) return prefix + "最多支持 128 条规则"
            if (rule.length > 128) return prefix + "单条规则不能超过 128 个字符"
            when {
                rule.startsWith("uid:", ignoreCase = true) -> {
                    val mid = rule.substring(4).trim().toLongOrNull()
                    if (mid == null || mid <= 0) return prefix + "UID 必须为正整数"
                    mids += mid
                }
                rule.startsWith('=') -> {
                    val name = rule.drop(1).trim()
                    if (name.isEmpty()) return prefix + "请填写完整昵称"
                    exact += name
                }
                rule.startsWith('/') -> {
                    if (rule.length < 3 || !rule.endsWith('/')) return prefix + "请使用 /正则表达式/"
                    // Rules can also arrive via config import. Avoid backtracking on the host's RPC thread.
                    val pattern = try {
                        Pattern.compile(rule.substring(1, rule.lastIndex), Pattern.CASE_INSENSITIVE)
                    } catch (_: PatternSyntaxException) {
                        return prefix + "无效或不支持的 RE2 正则表达式"
                    }
                    if (pattern.matcher("").find()) return prefix + "正则表达式不能匹配空字符串"
                    patterns += pattern
                }
                else -> words += halfWidth(rule)
            }
        }
        return null
    }

    companion object {
        val EMPTY = CommentAuthorRules()

        fun validationError(raw: String): String? = CommentAuthorRules().parse(raw)

        fun compile(raw: String): CommentAuthorRules {
            val rules = CommentAuthorRules()
            return if (rules.parse(raw) == null) rules else EMPTY
        }

        private fun halfWidth(value: String): String = buildString(value.length) {
            for (c in value) append(when (c) {
                in '！'..'～' -> c - 0xfee0
                '　' -> ' '
                else -> c
            })
        }
    }
}
