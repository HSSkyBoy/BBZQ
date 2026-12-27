package io.github.bbzq.feats.hook.system

import android.app.Dialog
import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import io.github.bbzq.ModuleSettings
import io.github.bbzq.feats.BaseRoamingHook
import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.hookAfterMethod
import java.util.Collections
import java.util.WeakHashMap
import java.util.function.Consumer

class DialogBlurBackgroundHook(env: RoamingEnv) : BaseRoamingHook(env) {

    override fun startHook() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

        isInstalled = env.hookAfterMethod(Dialog::class.java, "onStart") { param ->
            val dialog = param.thisObject as? Dialog ?: return@hookAfterMethod
            val window = dialog.window ?: return@hookAfterMethod
            if (ModuleSettings.isDialogBlurBackgroundEnabled(prefs)) {
                applyBlurBackground(window)
            } else {
                clearBlurBackground(window)
            }
        } > 0
        if (isInstalled) {
            log("DialogBlurBackgroundHook installed (dynamic switch enabled)")
        }
    }

    private fun applyBlurBackground(window: Window) {
        if (appliedStates.containsKey(window)) return

        val _ = runCatching {
            val attrs = window.attributes
            val hadBlurFlag = (attrs.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND) != 0
            val hadDimFlag = (attrs.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0
            val originalBlurBehindRadius = attrs.blurBehindRadius
            val originalDimAmount = attrs.dimAmount

            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            val updatedAttrs = window.attributes
            updatedAttrs.blurBehindRadius = BLUR_RADIUS_PX
            window.attributes = updatedAttrs
            window.setBackgroundBlurRadius(BLUR_RADIUS_PX)

            val listener = Consumer<Boolean> { enabled ->
                val _ = runCatching {
                    window.setDimAmount(if (enabled) BLUR_DIM_AMOUNT else FALLBACK_DIM_AMOUNT)
                }
            }
            val decorView = window.decorView
            val attachListener = object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    val _ = runCatching {
                        window.windowManager.addCrossWindowBlurEnabledListener(listener)
                    }
                }

                override fun onViewDetachedFromWindow(v: View) {
                    val _ = runCatching {
                        window.windowManager.removeCrossWindowBlurEnabledListener(listener)
                    }
                }
            }
            decorView.addOnAttachStateChangeListener(attachListener)
            if (decorView.isAttachedToWindow) {
                window.windowManager.addCrossWindowBlurEnabledListener(listener)
            }

            appliedStates[window] = BlurState(
                hadBlurFlag = hadBlurFlag,
                hadDimFlag = hadDimFlag,
                originalBlurBehindRadius = originalBlurBehindRadius,
                originalDimAmount = originalDimAmount,
                blurListener = listener,
                attachListener = attachListener,
            )
        }
    }

    private fun clearBlurBackground(window: Window) {
        val state = appliedStates.remove(window) ?: return
        val _ = runCatching {
            window.decorView.removeOnAttachStateChangeListener(state.attachListener)
            window.windowManager.removeCrossWindowBlurEnabledListener(state.blurListener)
            if (!state.hadBlurFlag) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            }
            if (!state.hadDimFlag) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            }
            val attrs = window.attributes
            attrs.blurBehindRadius = state.originalBlurBehindRadius
            attrs.dimAmount = state.originalDimAmount
            window.attributes = attrs
            window.setBackgroundBlurRadius(0)
        }
    }

    private class BlurState(
        val hadBlurFlag: Boolean,
        val hadDimFlag: Boolean,
        val originalBlurBehindRadius: Int,
        val originalDimAmount: Float,
        val blurListener: Consumer<Boolean>,
        val attachListener: View.OnAttachStateChangeListener,
    )

    private companion object {
        private const val BLUR_RADIUS_PX = 50
        private const val BLUR_DIM_AMOUNT = 0.1f
        private const val FALLBACK_DIM_AMOUNT = 0.6f
        private val appliedStates = Collections.synchronizedMap(WeakHashMap<Window, BlurState>())
    }
}
