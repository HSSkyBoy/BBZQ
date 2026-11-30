package io.github.bbzq.feats.hook.system

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import io.github.bbzq.ModuleSettings
import io.github.bbzq.feats.BaseRoamingHook
import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.findClassOrNull
import io.github.bbzq.feats.hookAfterMethod
import io.github.bbzq.feats.hookBeforeMethod
import kotlin.math.roundToInt

/**
 * 整体缩放宿主内显示内容（density / densityDpi / scaledDensity 同步缩放）。
 *
 * 旧实现只改 fontScale + scaledDensity（仅影响 sp），在以下区域不生效：
 * - 评论区 / 视频下方推荐 / 图文动态 / 个人空间：由宿主 `com.bilibili.cron.ViewCoordinator`
 *   的密度系统驱动，只看 density，不看 fontScale；
 * - Android 14+ 引入非线性字体缩放后会回算 scaledDensity，部分机型被还原；
 * - 宿主大量代码用 `Resources.getSystem()` 取基准密度，绕过 Activity/Application 的 Resources。
 *
 * 现改为密度缩放：density / densityDpi / scaledDensity 三者同步缩放，dp 与 sp 同比例变化，
 * Compose 的 LocalDensity 也随之变化，因此文字与控件会一起缩放。
 *
 * 挂点：
 * 1. [Application] / [Activity] 的 getResources：直接改 DisplayMetrics 字段，
 *    不调用 updateConfiguration（避免系统回算 scaledDensity）；
 * 2. `androidx.appcompat.app.AppCompatActivity.attachBaseContext` / `onConfigurationChanged`：
 *    往 Configuration 写 densityDpi，并按新旧密度换算 screenWidthDp / screenHeightDp；
 * 3. `com.bilibili.cron.ViewCoordinator.setDisplayDensity`：宿主自绘组件的密度源；
 * 4. `Resources.getSystem()`：返回带缩放指标的应用级 Resources；
 * 5. `com.bilibili.droid.text.LimitTextSizeUtil.limitTextSize`：宿主会把字体复位，挂 after 重新套用。
 */
class PageFontScaleHook(env: RoamingEnv) : BaseRoamingHook(env) {
    private var scale = 1.0f
    private var sysDensity = 1.0f
    private var newDensity = 1.0f
    private var newDpi = 160

    /** 防止宿主 Application.getResources 内部又调 Resources.getSystem() 造成递归。 */
    private val resolvingSystemResources = ThreadLocal.withInitial { false }

    private var installed = 0

    override fun startHook() {
        if (!ModuleSettings.isCustomFontScaleEnabled(prefs)) return
        scale = ModuleSettings.getCustomFontScaleFloat(prefs)
        if (scale == 1.0f) return
        sysDensity = Resources.getSystem().displayMetrics.density
        newDensity = sysDensity * scale
        if (sysDensity <= 0f || newDensity <= 0f) return
        newDpi = (newDensity * 160f).roundToInt()

        applyScaledMetrics(env.hostContext.resources)

        // 应用级 Resources：弹窗 / PopupWindow / 使用 Application context 的 Compose 组件。
        hookAppLevelResources()

        // Activity 级：getResources 返回后直接改 metrics（热路径，无日志）。
        installed += env.hookAfterMethod(Activity::class.java, "getResources") { param ->
            (param.result as? Resources)?.let(::applyScaledMetrics)
        }

        // attach 前把 base context 换成带缩放 densityDpi 的 ConfigurationContext。
        classLoader.findClassOrNull("androidx.appcompat.app.AppCompatActivity")?.let { appCompat ->
            installed += env.hookBeforeMethod(appCompat, "attachBaseContext", Context::class.java) { param ->
                val base = param.args[0] as? Context ?: return@hookBeforeMethod
                val config = Configuration(base.resources.configuration)
                if (rescaleConfiguration(config)) {
                    param.args[0] = base.createConfigurationContext(config)
                }
            }
            // 宿主 Activity 都继承 AppCompatActivity，它重写了 onConfigurationChanged，挂框架 Activity 上不会触发。
            installed += env.hookBeforeMethod(appCompat, "onConfigurationChanged", Configuration::class.java) { param ->
                (param.args.getOrNull(0) as? Configuration)?.let(::rescaleConfiguration)
            }
        }

        // 转屏 / 分屏等配置变化时，把系统给的新 config 换算成缩放口径。
        installed += env.hookBeforeMethod(Activity::class.java, "onConfigurationChanged", Configuration::class.java) { param ->
            (param.args.getOrNull(0) as? Configuration)?.let(::rescaleConfiguration)
        }

        // 宿主 BaseAppCompatActivity.getResources() 会用 LimitTextSizeUtil.limitTextSize 把
        // fontScale 强制改回 1.0；挂 after 后重新套用缩放指标。
        classLoader.findClassOrNull("com.bilibili.droid.text.LimitTextSizeUtil")?.let { limitUtil ->
            installed += env.hookAfterMethod(limitUtil, "limitTextSize", Resources::class.java) { param ->
                (param.result as? Resources)?.let(::applyScaledMetrics)
            }
        }

        // cron：B 站自绘组件的密度源（推荐视频 / 图文动态 / 个人空间等）。
        hookCronDisplayDensity()

        // Resources.getSystem()：宿主代码常用它取基准 density，替换成带缩放指标的副本。
        hookSystemResources()

        log(
            "PageFontScaleHook installed (overall scale) scale=$scale " +
                "(${ModuleSettings.getCustomFontScalePercent(prefs)}%), newDensity=$newDensity, newDpi=$newDpi, hooks=$installed",
        )
    }

    /** base 配置的 densityDpi / screen*Dp 换算成缩放口径；已是缩放口径则跳过（幂等，防止重复换算）。 */
    private fun rescaleConfiguration(config: Configuration): Boolean {
        if (config.densityDpi == newDpi) return false
        config.densityDpi = newDpi
        if (config.screenWidthDp > 0) {
            val scaledWidth = (config.screenWidthDp * sysDensity / newDensity).roundToInt()
            if (scaledWidth > 0 && scaledWidth != config.screenWidthDp) config.screenWidthDp = scaledWidth
        }
        if (config.screenHeightDp > 0) {
            val scaledHeight = (config.screenHeightDp * sysDensity / newDensity).roundToInt()
            if (scaledHeight > 0 && scaledHeight != config.screenHeightDp) config.screenHeightDp = scaledHeight
        }
        return true
    }

    /** 直接修改共享的 DisplayMetrics 对象，不触发 updateConfiguration 回算。 */
    @Suppress("DEPRECATION") // scaledDensity 是同步 sp 与 dp 缩放所必需；Android 14+ 仍可写。
    private fun applyScaledMetrics(res: Resources) {
        runCatching {
            val metrics = res.displayMetrics
            if (metrics.density != newDensity) {
                metrics.densityDpi = newDpi
                metrics.density = newDensity
                metrics.scaledDensity = newDensity
            }
            val config = res.configuration
            if (config.densityDpi != newDpi) config.densityDpi = newDpi
        }
    }

    private fun hookAppLevelResources() {
        installed += env.hookAfterMethod(Application::class.java, "getResources") { param ->
            (param.result as? Resources)?.let(::applyScaledMetrics)
        }
        val appClass = env.hostContext.javaClass
        val overridden = appClass.methods.firstOrNull {
            it.name == "getResources" && it.parameterTypes.isEmpty() && it.declaringClass != Application::class.java
        } ?: return
        installed += env.hookAfterMethod(overridden.declaringClass, "getResources") { param ->
            (param.result as? Resources)?.let(::applyScaledMetrics)
        }
    }

    /** hook B 站 cron 密度入口：density == 1.0f 表示“复位默认”，放行；其余换成缩放后密度。 */
    private fun hookCronDisplayDensity() {
        val cron = classLoader.findClassOrNull("com.bilibili.cron.ViewCoordinator")
        if (cron == null) {
            log("PageFontScaleHook cron ViewCoordinator unavailable")
            return
        }
        installed += env.hookBeforeMethod(cron, "setDisplayDensity", Float::class.javaPrimitiveType!!) { param ->
            val density = param.args.getOrNull(0) as? Float ?: return@hookBeforeMethod
            if (density != 1.0f && density != newDensity) param.args[0] = newDensity
        }
    }

    /** 把 Resources.getSystem() 的返回替换成应用级 Resources（等效替换调用点），并保证其指标已缩放。 */
    private fun hookSystemResources() {
        val count = env.hookAfterMethod(Resources::class.java, "getSystem") { param ->
            val sys = param.result as? Resources ?: return@hookAfterMethod
            if (resolvingSystemResources.get() == true) return@hookAfterMethod
            resolvingSystemResources.set(true)
            try {
                val appResources = runCatching { env.hostContext.resources }.getOrNull()
                if (appResources != null) {
                    applyScaledMetrics(appResources)
                    param.result = appResources
                } else {
                    applyScaledMetrics(sys)
                }
            } finally {
                resolvingSystemResources.set(false)
            }
        }
        if (count == 0) log("PageFontScaleHook Resources.getSystem hook unavailable")
    }
}
