package io.github.bbzq.feats.hook.comment

import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.hookAfter
import java.lang.reflect.Modifier

/** Installed only when the caller opts in. Observe existing host data without changing it. */
internal class CommentAiNotice(private val env: RoamingEnv) {
    private val notices = AiNoticeCache()

    fun contains(mid: Long): Boolean = notices.contains(mid)

    fun install(): Int {
        val space = runCatching { installSpace() }.getOrDefault(0)
        return space + listOf("SearchAuthorNew", "SearchUpperItem").count { name ->
            runCatching { installSearch(name) }.getOrDefault(false)
        }
    }

    private fun installSpace(): Int {
        val card = env.classLoader.loadClass("com.bilibili.app.authorspace.api.BiliMemberCard")
        val header = env.classLoader.loadClass("com.bilibili.app.authorspace.ui.SpaceHeaderFragment2")
        val mid = card.instanceField("mMid", java.lang.Long.TYPE)
        val info = card.instanceField("prInfo", env.classLoader.loadClass("${card.name}\$PrInfo"))
        val content = info.type.instanceField("content", String::class.java)
        return header.declaredMethods.count { method ->
            if (method.returnType != Void.TYPE || method.parameterTypes.singleOrNull() != card) return@count false
            env.hookAfter(method) { param ->
                val member = param.args.singleOrNull() ?: return@hookAfter
                val _ = runCatching {
                    val notice = info.get(member) ?: return@runCatching
                    notices.observe(mid.getLong(member), content.get(notice) as? String)
                }
            }
        }
    }

    private fun installSearch(name: String): Boolean {
        val item = env.classLoader.loadClass("com.bilibili.search2.api.$name")
        val getter = item.getDeclaredMethod("getNotice")
        if (Modifier.isStatic(getter.modifiers) || getter.returnType.name != "com.bilibili.search2.api.PrInfo") {
            return false
        }
        // SearchUpperItem on 9.20 has no mid. Only trust an explicit space link, never a generic param.
        val mid = runCatching { item.instanceField("mid", java.lang.Long.TYPE) }.getOrNull()
        val uri = if (mid == null) item.getMethod("getUri") else null
        val content = getter.returnType.instanceField("content", String::class.java)
        return env.hookAfter(getter) { param ->
            val notice = param.result ?: return@hookAfter
            val _ = runCatching {
                val id = mid?.getLong(param.thisObject) ?: spaceMid(uri?.invoke(param.thisObject) as? String)
                    ?: return@runCatching
                notices.observe(id, content.get(notice) as? String)
            }
        }
    }

    private fun Class<*>.instanceField(name: String, expected: Class<*>) = getDeclaredField(name).apply {
        require(!Modifier.isStatic(modifiers) && type == expected)
        isAccessible = true
    }
}

private val spaceLink = Regex("""bilibili://(?:space|author)/([1-9][0-9]*)/?""")

internal fun spaceMid(uri: String?): Long? {
    val path = uri?.substringBefore('?') ?: return null
    return spaceLink.matchEntire(path)?.groupValues?.get(1)?.toLongOrNull()
}

/** Only positive observations survive, and only as a bounded set of IDs in this process. */
internal class AiNoticeCache(private val capacity: Int = 512) {
    private val mids = LinkedHashSet<Long>()
    private val separators = Regex("""[\p{P}\p{Z}\s]+""")

    fun observe(mid: Long, content: String?) {
        if (mid <= 0 || content == null || content.length > 128) return
        if (content.replace(separators, "") != "此账号疑为AI账号请注意甄别内容真实性") return
        synchronized(mids) {
            mids.remove(mid)
            mids.add(mid)
            if (mids.size > capacity) mids.remove(mids.first())
        }
    }

    fun contains(mid: Long): Boolean = synchronized(mids) { mid in mids }
}
