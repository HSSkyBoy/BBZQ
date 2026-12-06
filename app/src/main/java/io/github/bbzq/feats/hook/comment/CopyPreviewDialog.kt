package io.github.bbzq.feats.hook.comment

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * 自由复制的预览窗口。
 *
 * 不依赖宿主的布局与主题资源，全部用 framework 控件和代码绘制，
 * 避免宿主版本更新后资源 ID / 主题变化导致弹窗异常。
 */
internal object CopyPreviewDialog {

    /** 弹窗文案；由调用方从模块资源读取，读不到时用默认中文。 */
    data class Labels(
        val title: String,
        val cancel: String,
        val copy: String,
        val copied: String,
        val charCountFormat: String,
    ) {
        fun charCount(length: Int): String = charCountFormat.format(length)
    }

    val DEFAULT_LABELS = Labels(
        title = "自由复制",
        cancel = "取消",
        copy = "复制",
        copied = "已复制",
        charCountFormat = "%1\$d 字",
    )

    /** 当前正在展示的预览窗口；用于去重以及让窗口内的“复制”直接写系统剪贴板。 */
    @Volatile
    private var current: Dialog? = null

    fun isShowing(): Boolean = current?.isShowing == true

    fun dismiss() {
        val dialog = current ?: return
        current = null
        val _ = runCatching { dialog.dismiss() }
    }

    /**
     * 展示预览窗口。
     *
     * @param onCopy 用户点“复制”时调用，返回是否写入成功；失败时不提示“已复制”。
     * @return 窗口是否成功展示；失败时调用方应回退为直接写入原剪贴板。
     */
    fun show(
        activity: Activity,
        text: CharSequence,
        labels: Labels = DEFAULT_LABELS,
        onCopy: () -> Boolean,
    ): Boolean = runCatching {
        if (activity.isFinishing || activity.isDestroyed) return false
        if (isShowing()) return false

        val night = (activity.resources.configuration.uiMode and
            Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val palette = Palette(night)
        val dialog = Dialog(activity)
        val card = buildCard(activity, palette, labels, text, dialog, onCopy)

        dialog.setCanceledOnTouchOutside(true)
        dialog.setContentView(card)
        dialog.setOnDismissListener {
            if (current === dialog) current = null
        }
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0.45f)
            setLayout(
                (activity.resources.displayMetrics.widthPixels * 0.9f).toInt(),
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
        dialog.show()
        current = dialog
        true
    }.getOrDefault(false)

    private fun buildCard(
        activity: Activity,
        palette: Palette,
        labels: Labels,
        content: CharSequence,
        dialog: Dialog,
        onCopy: () -> Boolean,
    ): LinearLayout {
        val dp = { value: Int -> (value * activity.resources.displayMetrics.density + 0.5f).toInt() }

        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(palette.card, dp(22))
            elevation = dp(12).toFloat()
        }

        // 顶部小把手
        val handle = View(activity).apply { background = rounded(palette.handle, dp(2)) }
        card.addView(
            handle,
            LinearLayout.LayoutParams(dp(34), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = dp(10)
            },
        )

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(20), dp(12))
        }
        header.addView(
            TextView(activity).apply {
                text = labels.title
                textSize = 19f
                setTextColor(palette.primary)
                setTypeface(Typeface.DEFAULT_BOLD)
            },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
        )
        header.addView(
            TextView(activity).apply {
                text = labels.charCount(content.length)
                textSize = 11f
                setTextColor(palette.accent)
                setPadding(dp(9), dp(4), dp(9), dp(4))
                background = rounded(palette.chip, dp(10))
            },
        )
        card.addView(header)

        card.addView(divider(activity, palette, dp))

        val body = TextView(activity).apply {
            this.text = content
            textSize = 15f
            setTextColor(palette.primary)
            setTextIsSelectable(true)
            setLineSpacing(dp(4).toFloat(), 1f)
            setPadding(dp(20), dp(14), dp(20), dp(14))
        }
        val maxHeight = (activity.resources.displayMetrics.heightPixels * 0.46f).toInt()
        card.addView(
            LimitedScrollView(activity, maxHeight).apply { addView(body) },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )

        card.addView(divider(activity, palette, dp))

        val actions = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(14))
        }

        actions.addView(
            TextView(activity).apply {
                text = labels.cancel
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(palette.secondary)
                setPadding(dp(18), dp(11), dp(18), dp(11))
                background = selectableBackground(activity)
                isClickable = true
                isFocusable = true
                setOnClickListener { dialog.dismiss() }
            },
        )

        actions.addView(
            TextView(activity).apply {
                text = labels.copy
                textSize = 15f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL))
                setPadding(dp(24), dp(11), dp(24), dp(11))
                background = rounded(palette.accent, dp(20))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    val written = runCatching { onCopy() }.getOrDefault(false)
                    if (written) {
                        // 窗口自己的“已复制”提示要能穿过复制瞬间的 toast 屏蔽。
                        CopyToastGate.allowNextToast()
                        Toast.makeText(activity, labels.copied, Toast.LENGTH_SHORT).show()
                    }
                    dialog.dismiss()
                }
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { marginStart = dp(8) },
        )
        card.addView(actions)

        return card
    }

    private fun divider(activity: Activity, palette: Palette, dp: (Int) -> Int): View =
        View(activity).apply {
            setBackgroundColor(palette.divider)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(1).coerceAtLeast(1),
            ).apply { setMargins(dp(16), 0, dp(16), 0) }
        }

    private fun rounded(color: Int, radius: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun selectableBackground(activity: Activity): Drawable? {
        val value = TypedValue()
        return if (activity.theme.resolveAttribute(
                android.R.attr.selectableItemBackground,
                value,
                true,
            )
        ) {
            activity.getDrawable(value.resourceId)
        } else {
            null
        }
    }

    private data class Palette(
        val card: Int,
        val primary: Int,
        val secondary: Int,
        val divider: Int,
        val accent: Int,
        val chip: Int,
        val handle: Int,
    ) {
        constructor(night: Boolean) : this(
            card = if (night) 0xFF1E1E24.toInt() else Color.WHITE,
            primary = if (night) 0xFFF2F2F6.toInt() else 0xFF1A1A1A.toInt(),
            secondary = if (night) 0xFF9A9AA5.toInt() else 0xFF747983.toInt(),
            divider = if (night) 0xFF2C2C35.toInt() else 0xFFECEDF1.toInt(),
            accent = 0xFFFB7299.toInt(),
            chip = if (night) 0xFF33222A.toInt() else 0xFFFFF0F4.toInt(),
            handle = if (night) 0xFF3A3A44.toInt() else 0xFFE2E2E8.toInt(),
        )
    }

    /** 限制正文高度，短文本不会留白，长文本在窗口内滚动。 */
    private class LimitedScrollView(context: Context, private val maxHeight: Int) :
        ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            super.onMeasure(
                widthMeasureSpec,
                View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST),
            )
        }
    }
}
