package io.github.bbzq.feats.hook.home

internal object DynamicTabPolicy {
    fun <T> filter(
        tabs: List<T>, hideCity: Boolean, hideSchool: Boolean,
        title: (T) -> String?, name: (T) -> String?,
        preserveNonEmpty: Boolean = true,
    ): List<T> {
        val kept = tabs.filterNot { tab ->
            val label = title(tab)?.trim()
            val key = name(tab)?.trim()?.lowercase()
            (hideCity && (label == "同城" || key == "city")) ||
                (hideSchool && (label in SCHOOL_TAB_LABELS || key == "campus" || key == "school"))
        }
        return if ((preserveNonEmpty && kept.isEmpty()) || kept.size == tabs.size) tabs else kept
    }

    fun <T> preferVideo(
        tabs: List<T>, title: (T) -> String?, name: (T) -> String?,
        isDefault: (T) -> Boolean, withDefault: (T, Boolean) -> T,
    ): List<T> {
        val video = tabs.indexOfFirst {
            title(it)?.trim() in VIDEO_TAB_LABELS || name(it)?.trim()?.lowercase() in setOf("video", "videos")
        }
        if (video < 0) return tabs
        var changed = false
        val updated = tabs.mapIndexed { index, tab ->
            val expected = index == video
            if (isDefault(tab) == expected) tab else {
                changed = true
                withDefault(tab, expected)
            }
        }
        return if (changed) updated else tabs
    }

    /**
     * 旧版标签栏判定：服务端只下发了新版 screenTabList，
     * 而旧版 dynTabList 里没有视频标签时，需要用构造的旧版“视频”标签替换，
     * 让客户端回退到旧版顶栏样式。
     */
    fun <T> shouldForceOldTabStyle(
        dynTabs: List<T>, screenTabs: List<T>,
        anchor: (T) -> String?, name: (T) -> String?,
    ): Boolean {
        val names = screenTabs.mapNotNull(name).map { it.trim().lowercase() }
        if (!names.containsAll(listOf("all", "video"))) return false
        return dynTabs.none { anchor(it)?.trim()?.lowercase() == "video" }
    }

    private val VIDEO_TAB_LABELS = setOf("视频", "視頻", "影片")
    private val SCHOOL_TAB_LABELS = setOf("校园", "校園")
}
