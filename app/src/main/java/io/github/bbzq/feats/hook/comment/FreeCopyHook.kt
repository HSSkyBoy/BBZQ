package io.github.bbzq.feats.hook.comment

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import io.github.bbzq.ModuleSettings
import io.github.bbzq.R
import io.github.bbzq.feats.BaseRoamingHook
import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.hookBefore
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 自由复制。
 *
 * 只开“去除长按复制”时，拦截宿主写入剪贴板并丢弃，宿主提示同时屏蔽；
 * 再开“长按自由复制”时，先弹出可选中预览，用户确认后才真正写入。
 * 分享链接和 BV 号直接放行，不影响分享与跳转。
 */
class FreeCopyHook(env: RoamingEnv) : BaseRoamingHook(env) {
    private val mainHandler = Handler(Looper.getMainLooper())

    /** 预览窗口内点“复制”重写剪贴板时绕过自己的 hook。 */
    private val allowOriginalCopy = ThreadLocal<Boolean>()

    override fun startHook() {
        if (!ModuleSettings.isDisableLongPressCopyEnabled(prefs)) return

        CopyToastGate.install(env)
        // 只有“长按自由复制”才需要跟踪前台 Activity 去弹预览窗口；
        // 仅开“去除长按复制”时不注册生命周期回调。
        if (isEnhancedCopyEnabled()) ensureActivityTracking()

        val method = runCatching {
            ClipboardManager::class.java.getMethod("setPrimaryClip", ClipData::class.java)
        }.getOrNull()
        if (method == null) {
            log("FreeCopy unavailable: ClipboardManager.setPrimaryClip not found")
            return
        }

        env.hookBefore(method) { param ->
            if (allowOriginalCopy.get() == true) return@hookBefore
            if (!ModuleSettings.isDisableLongPressCopyEnabled(prefs)) return@hookBefore

            val clip = param.args.firstOrNull() as? ClipData ?: return@hookBefore
            val text = extractText(clip) ?: return@hookBefore
            if (shouldPassThrough(text)) {
                log("FreeCopy passed through share text")
                return@hookBefore
            }

            if (!isEnhancedCopyEnabled()) {
                // 只开“去除长按复制”：丢弃这次写入，并屏蔽宿主紧接着弹出的复制提示。
                param.result = null
                CopyToastGate.arm()
                return@hookBefore
            }

            // 预览窗口已经打开时不再叠加窗口；此时多半是用户在窗口内长按选择后
            // 触发的系统复制，放行这次写入。
            if (CopyPreviewDialog.isShowing()) return@hookBefore

            val activity = topActivity?.get()
            if (activity == null || activity.isFinishing || activity.isDestroyed) {
                // 没有可用前台 Activity 时放行，避免复制内容凭空丢失。
                log("FreeCopy passed through: no foreground activity")
                return@hookBefore
            }

            // 消费这次写入，等用户确认后再写回；同时屏蔽宿主紧接着弹出的复制提示。
            param.result = null
            CopyToastGate.arm()
            mainHandler.post { present(activity, text, clip) }
        }

        log("startHook: FreeCopy")
    }

    private fun present(activity: Activity, text: CharSequence, clip: ClipData) {
        if (activity.isFinishing || activity.isDestroyed) {
            // 窗口已经没机会显示，回退为直接写入，至少不丢内容。
            writeOriginal(clip)
            return
        }

        val shown = CopyPreviewDialog.show(activity, text, labels()) {
            writeOriginal(clip)
        }
        if (!shown) {
            log("FreeCopy preview dialog failed, writing original clip")
            writeOriginal(clip)
        }
    }

    private fun writeOriginal(clip: ClipData): Boolean {
        val clipboard = runCatching {
            env.hostContext.getSystemService(ClipboardManager::class.java)
        }.getOrNull() ?: return false

        allowOriginalCopy.set(true)
        return try {
            clipboard.setPrimaryClip(clip)
            true
        } catch (throwable: Throwable) {
            log("FreeCopy write original clip failed", throwable)
            false
        } finally {
            allowOriginalCopy.remove()
        }
    }

    private fun labels(): CopyPreviewDialog.Labels {
        val context = env.moduleContext ?: return CopyPreviewDialog.DEFAULT_LABELS
        return runCatching {
            CopyPreviewDialog.Labels(
                title = context.getString(R.string.free_copy_title),
                cancel = context.getString(R.string.dialog_cancel),
                copy = context.getString(R.string.free_copy_confirm_button),
                copied = context.getString(R.string.free_copy_copied_toast),
                charCountFormat = context.getString(R.string.free_copy_char_count),
            )
        }.getOrElse { throwable ->
            log("FreeCopy labels unavailable", throwable)
            CopyPreviewDialog.DEFAULT_LABELS
        }
    }

    private fun ensureActivityTracking() {
        val application = env.hostContext as? Application ?: currentApplication() ?: return
        if (!callbacksRegistered.compareAndSet(false, true)) return
        runCatching {
            application.registerActivityLifecycleCallbacks(
                object : Application.ActivityLifecycleCallbacks {
                    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

                    override fun onActivityStarted(activity: Activity) = Unit

                    override fun onActivityResumed(activity: Activity) {
                        topActivity = WeakReference(activity)
                    }

                    override fun onActivityPaused(activity: Activity) = Unit

                    override fun onActivityStopped(activity: Activity) = Unit

                    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

                    override fun onActivityDestroyed(activity: Activity) {
                        if (topActivity?.get() === activity) {
                            topActivity = null
                        }
                    }
                },
            )
        }.onFailure { throwable ->
            log("FreeCopy activity tracking unavailable", throwable)
        }
    }

    private fun currentApplication(): Application? = runCatching {
        Class.forName("android.app.ActivityThread")
            .getMethod("currentApplication")
            .invoke(null) as? Application
    }.getOrNull()

    private fun isEnhancedCopyEnabled(): Boolean =
        ModuleSettings.isEnhanceLongPressCopyEnabled(prefs)

    private fun extractText(clip: ClipData): CharSequence? {
        if (clip.itemCount <= 0) return null
        // ClipData 可能同时带纯文本和 HTML/URI 项，逐项取出再去重，
        // 避免分享链接落在非首项时识别不到。
        val texts = LinkedHashSet<String>()
        for (index in 0 until clip.itemCount) {
            val itemText = runCatching {
                clip.getItemAt(index).coerceToText(env.hostContext)
            }.getOrNull() ?: continue
            val value = itemText.toString().trim()
            if (value.isNotEmpty()) texts += value
        }
        if (texts.isEmpty()) return null
        return texts.joinToString("\n")
    }

    private fun shouldPassThrough(text: CharSequence): Boolean {
        val value = text.toString().trim()
        if (value.isEmpty()) return true
        // 纯 BV 号放行，避免影响站内跳转。
        if (BV_ID.matches(value)) return true
        // 只有“整段就是一个站内链”才放行；像“【标题】 https://b23.tv/xxx”
        // 这种带标题、说明文字的分享文案仍然弹预览窗口。
        if (!LINK_ONLY.matches(value)) return false
        return SHARE_HOSTS.any { value.contains(it, ignoreCase = true) }
    }

    private companion object {
        private val callbacksRegistered = AtomicBoolean(false)
        private val BV_ID = Regex("""BV[a-zA-Z0-9]{10}""")
        private val LINK_ONLY =
            Regex("""(?i)(?:https?://)?(?:[a-z0-9-]+\.)+[a-z]{2,}(?::\d+)?(?:[/?#]\S*)?""")
        private val SHARE_HOSTS = listOf(
            "bilibili.com",
            "bilibili.tv",
            "b23.tv",
            "bili2233.cn",
            "bili22.cn",
            "bili33.cn",
        )

        @Volatile
        private var topActivity: WeakReference<Activity>? = null
    }
}
