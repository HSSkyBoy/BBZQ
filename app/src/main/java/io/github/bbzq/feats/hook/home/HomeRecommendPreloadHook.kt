package io.github.bbzq.feats.hook.home

import io.github.bbzq.ModuleSettings
import io.github.bbzq.feats.BaseRoamingHook
import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.hookAfter
import io.github.bbzq.feats.symbol.isHomeLoadMoreListenerType
import java.lang.reflect.Modifier

/**
 * Lets Bilibili's own home-feed listener decide when to load the next page.
 *
 * The host listener already debounces requests and accounts for grid spans.  We only enlarge
 * its prefetch window instead of invoking its callback directly.
 */
class HomeRecommendPreloadHook(env: RoamingEnv) : BaseRoamingHook(env) {
    override fun startHook() {
        if (env.processName != env.packageName || !ModuleSettings.isHomeRecommendPreloadEnabled(prefs)) return

        // 優先使用 DexKit 從 PegasusFragment.onViewCreated 定位的類，不必每版手動補混淆名；
        // 符號不可用時才回退到已知名稱清單。
        val scanned = env.symbols?.homeRecommendPreload?.listenerClassName
            ?.let { name -> runCatching { classLoader.loadClass(name) }.getOrNull() }
            ?.takeIf(::isHomeLoadMoreListenerType)
        val listenerClass = scanned ?: HOME_LOAD_MORE_LISTENERS.firstNotNullOfOrNull { name ->
            runCatching { classLoader.loadClass(name) }.getOrNull()
                ?.takeIf { name == LEGACY_LOAD_MORE_LISTENER || isLoadMoreListener(it) }
        } ?: run {
            log("HomeRecommendPreload skipped: listener class unavailable")
            return
        }
        val constructor = listenerClass.declaredConstructors.singleOrNull { candidate ->
            candidate.parameterCount == 1 &&
                Function0::class.java.isAssignableFrom(candidate.parameterTypes.single())
        } ?: run {
            log("HomeRecommendPreload skipped: listener constructor is ambiguous")
            return
        }
        val distanceField = listenerClass.declaredFields.singleOrNull { field ->
            !Modifier.isStatic(field.modifiers) &&
                (field.type == Int::class.javaPrimitiveType || field.type == Int::class.javaObjectType)
        } ?: run {
            log("HomeRecommendPreload skipped: prefetch-distance field is ambiguous")
            return
        }

        constructor.isAccessible = true
        distanceField.isAccessible = true
        env.hookAfter(constructor) { param ->
            val listener = param.thisObject ?: return@hookAfter
            runCatching {
                val current = (distanceField.get(listener) as? Number)?.toInt() ?: 0
                if (current < TARGET_PREFETCH_DISTANCE) {
                    distanceField.set(listener, TARGET_PREFETCH_DISTANCE)
                }
            }.onFailure { log("HomeRecommendPreload failed to update prefetch distance", it) }
        }
        log("HomeRecommendPreload set native prefetch distance to $TARGET_PREFETCH_DISTANCE via ${listenerClass.name} (scanned=${scanned != null})")
    }

    private fun isLoadMoreListener(type: Class<*>): Boolean =
        type.superclass?.name == RECYCLER_SCROLL_LISTENER &&
            type.interfaces.any { it.name == RECYCLER_CHILD_ATTACH_LISTENER }

    private companion object {
        // widget.g/h/i drift across builds; 9.19.0 moved the listener to the root package as d571, 9.20.0 as pmg1, 9.21.0 as zag1, 9.22.0 as kch1, 9.23.0 as w1i1, 9.24.0 as ivh1, 9.25.0 as z8j1.
        private const val LEGACY_LOAD_MORE_LISTENER = "com.bilibili.pegasus.widget.h"
        private val HOME_LOAD_MORE_LISTENERS = listOf(
            LEGACY_LOAD_MORE_LISTENER,
            "com.bilibili.pegasus.widget.g",
            "com.bilibili.pegasus.widget.i",
            "z8j1",
            "ivh1",
            "w1i1",
            "kch1",
            "zag1",
            "pmg1",
            "d571",
        )
        private const val RECYCLER_SCROLL_LISTENER = "androidx.recyclerview.widget.RecyclerView\$OnScrollListener"
        private const val RECYCLER_CHILD_ATTACH_LISTENER = "androidx.recyclerview.widget.RecyclerView\$OnChildAttachStateChangeListener"
        private const val TARGET_PREFETCH_DISTANCE = 4
    }
}
