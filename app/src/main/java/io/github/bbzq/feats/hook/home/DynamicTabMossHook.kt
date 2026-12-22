package io.github.bbzq.feats.hook.home

import io.github.bbzq.ModuleSettings
import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.callMethod
import io.github.bbzq.feats.findClassOrNull
import io.github.bbzq.feats.hook.network.hookJavaMoss
import io.github.bbzq.feats.hook.network.hookKotlinMoss
import java.util.concurrent.atomic.AtomicInteger

/** 旧版“视频”标签跳转的 URI，指向旧版关注流页。 */
internal const val OLD_STYLE_VIDEO_TAB_URI = "bilibili://following/index/8"

/** 诊断日志最多打出次数，避免刷屏。 */
private const val OLD_TAB_DIAG_LIMIT = 5

private val oldTabConditionLogCount = AtomicInteger(0)

private const val JAVA_DYNAMIC_MOSS = "com.bapis.bilibili.app.dynamic.v2.DynamicMoss"

internal fun RoamingEnv.hookKotlinDynamicTabs(): Int = hookKotlinMoss(
    "com.bapis.bilibili.app.dynamic.v2.KDynamicMoss",
    "dynTab",
    "com.bapis.bilibili.app.dynamic.v2.DynTabReply",
    enabled = { isDynTabFeatureEnabled() },
) { reply ->
    modifyDynamicTabReply(reply)
}

/**
 * Java 版 [JAVA_DYNAMIC_MOSS]（与 Kotlin 版 KDynamicMoss 并存，实测宿主动态页走这条路径），
 * 挂载 executeDynTab 与 dynTab(handler) 两种形状。
 */
internal fun RoamingEnv.hookJavaDynamicTabs(): Int {
    val hooks = hookJavaMoss(
        JAVA_DYNAMIC_MOSS,
        "dynTab",
        "com.bapis.bilibili.app.dynamic.v2.DynTabReq",
        "com.bapis.bilibili.app.dynamic.v2.DynTabReply",
        enabled = { isDynTabFeatureEnabled() },
    ) { reply ->
        modifyDynamicTabReply(reply)
    }
    if (hooks == 0) {
        // 只在掛載失敗時列出成員，方便排查簽名變化；正常啟動不再每次輸出。
        val members = runCatching {
            classLoader.findClassOrNull(JAVA_DYNAMIC_MOSS)?.declaredMethods
                ?.filter { it.name.contains("dynTab") }
                ?.joinToString("; ") { "${it.name}(${it.parameterTypes.joinToString(",") { p -> p.simpleName }})" }
        }.getOrNull()
        log("Java Moss hook unavailable: $JAVA_DYNAMIC_MOSS.dynTab, members=$members")
    }
    return hooks
}

private fun RoamingEnv.isDynTabFeatureEnabled(): Boolean =
    ModuleSettings.isDynamicPreferredVideoTabEnabled(prefs) ||
        ModuleSettings.isDynamicRemoveCityTabEnabled(prefs) ||
        ModuleSettings.isDynamicRemoveSchoolTabEnabled(prefs) ||
        ModuleSettings.isDynamicForceOldTabEnabled(prefs)

/** 对 DynTabReply（Java proto 或 Kotlin DTO，均走反射 getter）做标签过滤 / 优选 / 旧版注入。 */
internal fun RoamingEnv.modifyDynamicTabReply(reply: Any): Any {
    val hideCity = ModuleSettings.isDynamicRemoveCityTabEnabled(prefs)
    val hideSchool = ModuleSettings.isDynamicRemoveSchoolTabEnabled(prefs)
    val forceOldTab = ModuleSettings.isDynamicForceOldTabEnabled(prefs)
    val hasPrimaryTabs = (reply.callMethod("getScreenTabList") as? List<*>)?.isNotEmpty() == true
    var builder: Any? = null
    for (field in listOf("ScreenTab", "DynTab")) {
        val original = reply.callMethod("get${field}List") as? List<*> ?: continue
        val title: (Any?) -> String? = { it?.callMethod("getTitle") as? String }
        val name: (Any?) -> String? = { it?.callMethod("getName") as? String }
        var updated = DynamicTabPolicy.filter(original, hideCity, hideSchool, title, name,
            preserveNonEmpty = field != "DynTab" || !hasPrimaryTabs)
        if (ModuleSettings.isDynamicPreferredVideoTabEnabled(prefs)) {
            updated = DynamicTabPolicy.preferVideo(updated, title, name, {
                it?.callMethod("getDefaultTab") == true
            }, { tab, selected ->
                requireNotNull(tab)
                val tabBuilder = tab.javaClass.getMethod("toBuilder").invoke(tab) ?: error("Empty dynamic tab builder")
                tabBuilder.javaClass.getMethod("setDefaultTab", Boolean::class.javaPrimitiveType).invoke(tabBuilder, selected)
                tabBuilder.javaClass.getMethod("build").invoke(tabBuilder) ?: error("Empty dynamic tab")
            })
        }
        if (updated === original) continue
        val target = builder ?: reply.javaClass.getMethod("toBuilder").invoke(reply)
            ?.also { builder = it } ?: error("Empty dynamic reply builder")
        target.javaClass.getMethod("clear$field").invoke(target)
        target.javaClass.getMethod("addAll$field", Iterable::class.java).invoke(target, updated)
    }
    if (forceOldTab) {
        builder = forceOldStyleVideoTab(reply, builder)
    }
    val modified = builder?.let { it.javaClass.getMethod("build").invoke(it) ?: error("Empty dynamic reply") }
    return modified ?: reply
}

/**
 * 把新版 screenTabList 换回旧版“视频”标签。
 * 条件：dynTabList 里没有 anchor=video 的旧版标签，且 screenTabList 同时含 all/video。
 */
private fun RoamingEnv.forceOldStyleVideoTab(reply: Any, builder: Any?): Any? {
    val dynTabs = runCatching { reply.callMethod("getDynTabList") as? List<*> }
        .onFailure { logDiag("getDynTabList failed", it) }
        .getOrNull().orEmpty()
    val screenTabs = runCatching { reply.callMethod("getScreenTabList") as? List<*> }
        .onFailure { logDiag("getScreenTabList failed", it) }
        .getOrNull().orEmpty()
    val anchor: (Any?) -> String? = { it?.callMethod("getAnchor") as? String }
    val name: (Any?) -> String? = { it?.callMethod("getName") as? String }
    val anchors = dynTabs.take(12).map { anchor(it)?.trim()?.lowercase() }
    val screenNames = screenTabs.take(12).map { name(it)?.trim()?.lowercase() }
    if (!DynamicTabPolicy.shouldForceOldTabStyle(dynTabs, screenTabs, anchor, name)) {
        logDiag(
            "old-tab condition not met (dynTabCount=${dynTabs.size} anchors=$anchors " +
                "screenTabCount=${screenTabs.size} screenNames=$screenNames)",
            null,
        )
        return builder
    }

    // reply 可能由不同的 ClassLoader 加载（Java Moss / Kotlin Moss），优先跟随它；为空时回退到宿主 ClassLoader。
    val loader = reply.javaClass.classLoader ?: classLoader
    val dynTabClass = runCatching { loader.loadClass("com.bapis.bilibili.app.dynamic.v2.DynTab") }
        .onFailure { logDiag("DynTab class unavailable", it) }
        .getOrNull() ?: return builder
    val title = runCatching { moduleContext?.getString(io.github.bbzq.R.string.dynamic_old_video_tab_title) }
        .getOrNull()?.takeIf { it.isNotBlank() } ?: OLD_STYLE_VIDEO_TAB_DEFAULT_TITLE
    val oldTab = runCatching { buildOldStyleVideoTab(dynTabClass, title) }
        .onFailure { logDiag("build old video tab failed", it) }
        .getOrNull() ?: return builder
    val target = builder ?: runCatching { reply.javaClass.getMethod("toBuilder").invoke(reply) }
        .onFailure { logDiag("toBuilder failed", it) }
        .getOrNull() ?: return builder
    runCatching { target.javaClass.getMethod("clearScreenTab").invoke(target) }
        .onFailure { logDiag("clearScreenTab failed", it); return builder }
    runCatching {
        target.javaClass.getMethod("addDynTab", Integer.TYPE, dynTabClass).invoke(target, 0, oldTab)
    }.onFailure { addFailed ->
        runCatching {
            target.javaClass.getMethod("addDynTab", dynTabClass).invoke(target, oldTab)
        }.onFailure { logDiag("addDynTab failed", addFailed) }
    }
    logDiag("old-tab injected (dynTabCount=${dynTabs.size}, screenTabCount=${screenTabs.size})", null)
    return target
}

private fun RoamingEnv.logDiag(message: String, error: Throwable?) {
    if (oldTabConditionLogCount.getAndIncrement() >= OLD_TAB_DIAG_LIMIT) return
    log("DynamicTab old-tab: $message", error)
}

private fun defaultOldStyleVideoTabTitle(): String {
    val locale = java.util.Locale.getDefault()
    return if (locale.language == "zh" && (locale.script.equals("Hant", ignoreCase = true) || locale.country in setOf("TW", "HK", "MO"))) {
        "視頻"
    } else {
        "视频"
    }
}

private val OLD_STYLE_VIDEO_TAB_DEFAULT_TITLE: String
    get() = defaultOldStyleVideoTabTitle()

private fun buildOldStyleVideoTab(dynTabClass: Class<*>, title: String): Any {
    val builder = dynTabClass.getMethod("newBuilder").invoke(null)
        ?: error("Old-style dyn tab builder unavailable")
    builder.javaClass.getMethod("setAnchor", String::class.java).invoke(builder, "video")
    builder.javaClass.getMethod("setTitle", String::class.java).invoke(builder, title)
    builder.javaClass.getMethod("setUri", String::class.java).invoke(builder, OLD_STYLE_VIDEO_TAB_URI)
    return builder.javaClass.getMethod("build").invoke(builder) ?: error("Old-style dyn tab build failed")
}
