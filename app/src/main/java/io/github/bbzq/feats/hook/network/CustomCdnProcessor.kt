package io.github.bbzq.feats.hook.network

import android.content.SharedPreferences
import io.github.bbzq.ModuleSettings
import io.github.bbzq.feats.allFields
import io.github.bbzq.feats.callMethod
import java.lang.reflect.Modifier

object CustomCdnProcessor {

    private val PC_DN_REGEX = Regex(
        """^(?:upos-)?(p[0-9]*|m[0-9]*|sz|hz|bj|sh|cd|cq|fs|gz|wh|xa|tj|zz|nn)-[a-zA-Z0-9]+-(?:bilivideo|mcdn|szbdyd|p2p)""",
        RegexOption.IGNORE_CASE,
    )

    fun rewriteResponse(
        response: Any?,
        prefs: SharedPreferences,
        isCellular: Boolean = false,
        log: (String, Throwable?) -> Unit = { _, _ -> },
    ) {
        if (response == null) return
        val hosts = ModuleSettings.getActiveCdnHosts(prefs, isCellular)
        if (hosts.isEmpty()) return
        val audioIndependent = ModuleSettings.isCdnAudioIndependent(prefs)

        val rewritten = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Any, Boolean>())
        runCatching {
            sequenceOf(
                response.callMethod("getVideoInfo"),
                response.callMethod("getVodInfo"),
                response.callMethod("getViewInfo"),
                response,
            ).filterNotNull().distinct().forEach { rewriteVideoInfo(it, hosts, audioIndependent, rewritten) }
        }.onFailure { log("CustomCdnProcessor: response rewrite failed", it) }
        // KMP 回應（9.20+ 的 KPlayViewUniteReply）串流類與 oneof 包裝類名稱被混淆，
        // 上面依方法名的路徑走不進去：改為按欄位深度走訪，遇到帶 getBaseUrl 的節點就改寫。
        runCatching {
            rewriteDeep(response, hosts, audioIndependent, rewritten, java.util.Collections.newSetFromMap(java.util.IdentityHashMap()), 0)
        }.onFailure { log("CustomCdnProcessor: deep rewrite failed", it) }
    }

    private const val MAX_DEPTH = 8

    private fun rewriteDeep(
        node: Any,
        hosts: List<String>,
        audioIndependent: Boolean,
        rewritten: MutableSet<Any>,
        visited: MutableSet<Any>,
        depth: Int,
    ) {
        if (depth > MAX_DEPTH || !visited.add(node)) return
        when (node) {
            is Iterable<*> -> { node.forEach { child -> child?.let { rewriteDeep(it, hosts, audioIndependent, rewritten, visited, depth + 1) } }; return }
            is Map<*, *> -> { node.values.forEach { child -> child?.let { rewriteDeep(it, hosts, audioIndependent, rewritten, visited, depth + 1) } }; return }
        }
        if (!node.javaClass.name.startsWith(PROTO_PACKAGE)) return
        if (node.javaClass.methods.any { it.name == "getBaseUrl" && it.parameterCount == 0 && it.returnType == String::class.java }) {
            if (rewritten.add(node) && (audioIndependent.not() || !isAudioItem(node))) rewriteUrlItem(node, hosts)
            return
        }
        node.javaClass.allFields().forEach { field ->
            if (Modifier.isStatic(field.modifiers) || field.type.isPrimitive || field.type == String::class.java) return@forEach
            val child = runCatching { field.get(node) }.getOrNull() ?: return@forEach
            rewriteDeep(child, hosts, audioIndependent, rewritten, visited, depth + 1)
        }
    }

    /** 音訊項（KDashItem）沒有寬高；音訊獨立時保留原 CDN。 */
    private fun isAudioItem(node: Any): Boolean =
        node.javaClass.methods.none { it.name == "getWidth" && it.parameterCount == 0 }

    private const val PROTO_PACKAGE = "com.bapis."

    private fun rewriteVideoInfo(videoInfo: Any, hosts: List<String>, audioIndependent: Boolean, rewritten: MutableSet<Any>) {
        val streams = videoInfo.callMethod("getStreamListList")
            ?: videoInfo.callMethod("getStreamList")
        (streams as? Iterable<*>)?.forEach { stream ->
            stream ?: return@forEach
            listOf("getDashVideo", "getMultiDashVideo", "getSegmentVideo")
                .forEach { getter -> stream.callMethod(getter)?.let { rewriteVideoContent(it, hosts, rewritten) } }
            stream.callMethod("getContent")?.callMethod("getValue")
                ?.let { rewriteVideoContent(it, hosts, rewritten) }
            if (!audioIndependent) rewriteAudioLists(stream, hosts, rewritten)
        }
        if (!audioIndependent) rewriteAudioLists(videoInfo, hosts, rewritten)
    }

    private fun rewriteVideoContent(content: Any, hosts: List<String>, rewritten: MutableSet<Any>) {
        if (content.callMethod("getBaseUrl") is String || content.callMethod("getUrl") is String) {
            rewriteOnce(content, hosts, rewritten)
        }
        val dashVideos = content.callMethod("getDashVideosList") ?: content.callMethod("getDashVideos")
        (dashVideos as? Iterable<*>)
            ?.forEach { it?.let { item -> rewriteOnce(item, hosts, rewritten) } }
        val segments = content.callMethod("getSegmentList") ?: content.callMethod("getSegment")
        (segments as? Iterable<*>)
            ?.forEach { it?.let { item -> rewriteOnce(item, hosts, rewritten) } }
    }

    private fun rewriteAudioLists(owner: Any, hosts: List<String>, rewritten: MutableSet<Any>) {
        listOf("getDashAudioList", "getDashAudioListList", "getAudioDashVideoList", "getDashAudio")
            .forEach { getter ->
                when (val result = owner.callMethod(getter)) {
                    is Iterable<*> -> result.forEach { it?.let { item -> rewriteOnce(item, hosts, rewritten) } }
                    else -> result?.let { rewriteOnce(it, hosts, rewritten) }
                }
            }
    }

    private fun rewriteOnce(item: Any, hosts: List<String>, rewritten: MutableSet<Any>) {
        if (rewritten.add(item)) rewriteUrlItem(item, hosts)
    }

    private fun rewriteUrlItem(item: Any, hosts: List<String>) {
        val baseGetter = when {
            item.callMethod("getBaseUrl") is String -> "getBaseUrl"
            item.callMethod("getUrl") is String -> "getUrl"
            else -> null
        }
        val baseSetter = when (baseGetter) {
            "getBaseUrl" -> "setBaseUrl"
            "getUrl" -> "setUrl"
            else -> null
        }
        val base = (baseGetter?.let { item.callMethod(it) } as? String)
            ?: findHttpStringFieldValue(item)
            ?: return
        if (base.isBlank()) return
        val rawBackups = item.callMethod("getBackupUrlList")
            ?: item.callMethod("getBackupUrl")
            ?: findUrlListFieldValue(item)
        val backups = (rawBackups as? Iterable<*>)
            ?.filterIsInstance<String>().orEmpty()
        val source = listOf(base).plus(backups).firstOrNull { !isPCdn(it) } ?: return

        val rewrittenBase = replaceHost(source, hosts[0])
        val rewrittenBackups = buildList {
            hosts.drop(1).take(4).forEach { h -> add(replaceHost(source, h)) }
            add(source)
        }.filter { it != rewrittenBase }.distinct()

        if (baseSetter == null || !invokeOneArg(item, baseSetter, rewrittenBase)) {
            replaceStoredValue(item, base, rewrittenBase)
        }
        clearAndAddBackups(item, rawBackups, rewrittenBackups)
    }

    private fun findHttpStringFieldValue(target: Any): String? =
        target.javaClass.allFields().mapNotNull { field ->
            if (Modifier.isStatic(field.modifiers) || field.type != String::class.java) null
            else runCatching { field.get(target) as? String }.getOrNull()
        }.firstOrNull { it.startsWith("http://") || it.startsWith("https://") }

    private fun findUrlListFieldValue(target: Any): Iterable<*>? =
        target.javaClass.allFields().mapNotNull { field ->
            if (Modifier.isStatic(field.modifiers)) null
            else runCatching { field.get(target) as? Iterable<*> }.getOrNull()
        }.firstOrNull { values ->
            values.all { it is String } && values.any {
                val value = it as String
                value.startsWith("http://") || value.startsWith("https://")
            }
        }

    private fun clearAndAddBackups(item: Any, original: Any?, urls: List<String>) {
        val cleared = invokeNoArg(item, "clearBackupUrl") || invokeNoArg(item, "clearBackupUrlList")
        val added = urls.isEmpty() ||
            invokeOneArg(item, "addAllBackupUrl", urls) ||
            invokeOneArg(item, "addAllBackupUrlList", urls)
        if (!cleared || !added) {
            replaceStoredValue(item, original, urls)
        }
    }

    private fun replaceStoredValue(target: Any, original: Any?, replacement: Any): Boolean {
        if (original == null) return false
        return target.javaClass.allFields().firstOrNull { field ->
            !Modifier.isStatic(field.modifiers) && runCatching {
                val value = field.get(target)
                value === original || (original is String && value == original)
            }.getOrDefault(false)
        }?.let { field ->
            runCatching {
                field.isAccessible = true
                field.set(target, replacement)
                true
            }.getOrDefault(false)
        } ?: false
    }

    private fun invokeNoArg(target: Any, methodName: String): Boolean =
        target.javaClass.methods.firstOrNull { it.name == methodName && it.parameterCount == 0 }?.let { method ->
            runCatching {
                method.isAccessible = true
                method.invoke(target)
                true
            }.getOrDefault(false)
        } ?: false

    private fun invokeOneArg(target: Any, methodName: String, arg: Any): Boolean =
        target.javaClass.methods.firstOrNull { method ->
            method.name == methodName &&
                method.parameterCount == 1 &&
                method.parameterTypes[0].isAssignableFrom(arg.javaClass)
        }?.let { method ->
            runCatching {
                method.isAccessible = true
                method.invoke(target, arg)
                true
            }.getOrDefault(false)
        } ?: false

    fun isPCdn(url: String): Boolean {
        val host = url.substringAfter("://").substringBefore('/').substringBefore(':').lowercase()
        return host.contains("mcdn") ||
            host.contains("szbdyd") ||
            host.contains("p2p") ||
            host.startsWith("p-") ||
            host.startsWith("m-") ||
            PC_DN_REGEX.containsMatchIn(host)
    }

    fun replaceHost(url: String, newHost: String): String {
        val schemeEnd = url.indexOf("://")
        if (schemeEnd == -1) return url
        val pathStart = url.indexOf('/', schemeEnd + 3)
        return if (pathStart == -1) {
            url.substring(0, schemeEnd + 3) + newHost
        } else {
            url.substring(0, schemeEnd + 3) + newHost + url.substring(pathStart)
        }
    }
}
