package io.github.bbzq.feats.hook.ad

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.bbzq.ModuleSettings
import io.github.bbzq.feats.BilibiliSponsorBlock
import java.util.Locale

/**
 * 空降助手片段提交對話框。
 *
 * 預填目前影片（BV 號、cid、時長）與播放位置；送出時呼叫
 * SponsorBlockServer 相容的 `POST /api/skipSegments`。
 */
internal object SponsorBlockSubmitDialog {
    /** 可提交的分類：排除需要特殊動作類型的精彩時刻（poi）與整段標籤（full）。 */
    private val EXCLUDED_CATEGORIES = setOf("poi_highlight", "exclusive_access")

    fun show(activity: Activity, log: (String, Throwable?) -> Unit) {
        val snapshot = SkipVideoAdState.lastPlayback
        if (snapshot == null) {
            Toast.makeText(activity, "请先播放视频，再提交空降片段", Toast.LENGTH_SHORT).show()
            return
        }
        val identity = snapshot.identity
        val durationSec = snapshot.durationMs.takeIf { it > 0L }?.div(1000.0)

        val startInput = timeInput(activity, snapshot.positionMs)
        val endInput = timeInput(activity, snapshot.positionMs)
        val categories = ModuleSettings.skipVideoAdCategories.filter { it.key !in EXCLUDED_CATEGORIES }
        val categoryGroup = RadioGroup(activity).apply {
            orientation = RadioGroup.VERTICAL
            categories.forEachIndexed { index, category ->
                addView(RadioButton(activity).apply {
                    id = index + 1
                    text = category.label
                    isChecked = index == 0
                })
            }
        }

        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), 0)
            addView(TextView(activity).apply {
                text = buildString {
                    append(identity.bvid).append(" · cid ").append(identity.cid)
                    if (durationSec != null) append(" · 时长 ").append(formatTime(snapshot.durationMs))
                }
                textSize = 13f
            })
            addView(timeRow(activity, "开始", startInput))
            addView(timeRow(activity, "结束", endInput))
            addView(TextView(activity).apply {
                text = "分类"
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(activity, 12), 0, dp(activity, 4))
            })
            addView(categoryGroup)
            addView(TextView(activity).apply {
                text = "提交后片段会公开收录到空降助手数据库，请确认时间准确。时间格式：分:秒（如 1:23.5）或秒数。"
                textSize = 12f
                setPadding(0, dp(activity, 12), 0, dp(activity, 4))
            })
        }

        val dialog = AlertDialog.Builder(activity)
            .setTitle("提交空降片段")
            .setView(ScrollView(activity).apply { addView(content) })
            .setNegativeButton("取消", null)
            .setPositiveButton("提交", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { button ->
                val start = parseTime(startInput.text.toString())
                val end = parseTime(endInput.text.toString())
                val category = categories.getOrNull(categoryGroup.checkedRadioButtonId - 1)
                val error = when {
                    start == null || end == null -> "时间格式不正确"
                    end <= start -> "结束时间必须晚于开始时间"
                    end - start < MIN_SEGMENT_SEC -> "片段太短"
                    durationSec != null && end > durationSec + 1.0 -> "结束时间超出视频时长"
                    category == null -> "请选择分类"
                    else -> null
                }
                if (error != null) {
                    Toast.makeText(activity, error, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                button.isEnabled = false
                submitAsync(activity, identity, durationSec ?: 0.0, start!!, end!!, category!!.key, log) { success ->
                    if (success) dialog.dismiss() else button.isEnabled = true
                }
            }
        }
        dialog.show()
    }

    private fun submitAsync(
        activity: Activity,
        identity: SkipVideoAdState.VideoIdentity,
        durationSec: Double,
        start: Double,
        end: Double,
        category: String,
        log: (String, Throwable?) -> Unit,
        onDone: (Boolean) -> Unit,
    ) {
        val appContext = activity.applicationContext
        val mainHandler = Handler(Looper.getMainLooper())
        Thread({
            val result = runCatching {
                BilibiliSponsorBlock.submit(
                    bvid = identity.bvid,
                    cid = identity.cid,
                    userId = ModuleSettings.getOrCreateSponsorBlockUserId(appContext),
                    videoDurationSec = durationSec,
                    startSec = start,
                    endSec = end,
                    category = category,
                )
            }.getOrElse { error ->
                log("SponsorBlock submit failed", error)
                BilibiliSponsorBlock.SubmitResult(false, null, null, error.message ?: error.javaClass.simpleName)
            }
            log("SponsorBlock submit ${identity.bvid} cid=${identity.cid} $category [$start,$end] -> ${result.httpStatusCode} ${result.message}", null)
            mainHandler.post {
                val message = if (result.success) {
                    "提交成功，感谢贡献！"
                } else {
                    "提交失败（${result.httpStatusCode ?: "网络错误"}）：${result.message}"
                }
                Toast.makeText(appContext, message, Toast.LENGTH_LONG).show()
                onDone(result.success)
            }
        }, "bbzq-sb-submit").start()
    }

    private fun timeRow(context: Context, label: String, input: EditText) = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(context, 8), 0, 0)
        addView(TextView(context).apply { text = label }, LinearLayout.LayoutParams(dp(context, 40), LinearLayout.LayoutParams.WRAP_CONTENT))
        addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(Button(context).apply {
            text = "设为当前"
            isAllCaps = false
            setOnClickListener {
                SkipVideoAdState.lastPlayback?.let { input.setText(formatTime(it.positionMs)) }
            }
        })
    }

    private fun timeInput(context: Context, positionMs: Long) = EditText(context).apply {
        setText(formatTime(positionMs))
        inputType = InputType.TYPE_CLASS_TEXT
        isSingleLine = true
    }

    private fun formatTime(ms: Long): String {
        val totalTenths = (ms.coerceAtLeast(0L) + 50L) / 100L
        val minutes = totalTenths / 600L
        val seconds = (totalTenths % 600L) / 10.0
        return String.format(Locale.ROOT, "%d:%04.1f", minutes, seconds)
    }

    /** 支援「秒」「分:秒」「時:分:秒」，秒可帶小數。 */
    internal fun parseTime(raw: String): Double? {
        val parts = raw.trim().split(':')
        if (parts.isEmpty() || parts.size > 3 || parts.any { it.isBlank() }) return null
        var total = 0.0
        parts.forEachIndexed { index, part ->
            val value = part.trim().toDoubleOrNull() ?: return null
            if (value < 0 || (index > 0 && value >= 60)) return null
            total = total * 60 + value
        }
        return total
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()

    private const val MIN_SEGMENT_SEC = 1.0
}
