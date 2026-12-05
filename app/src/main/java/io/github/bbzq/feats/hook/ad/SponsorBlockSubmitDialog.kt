package io.github.bbzq.feats.hook.ad

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.bbzq.ModuleSettings
import io.github.bbzq.SponsorBlockCategory
import io.github.bbzq.feats.BilibiliSponsorBlock
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * 空降助手片段提交。一次可提交多個片段，送出前依服務端
 * （BilibiliSponsorBlock SponsorBlockServer fork）的校驗規則先行檢查：
 *
 * - skip / mute：0 ≤ start < end ≤ 時長；sponsor 跳過至少 1 秒（minimumSkipDuration）
 * - poi：start == end 且 ≥ 2 秒（poiMinimumStartTime）
 * - full：固定 [0, 0]
 * - 片段（不含 padding）合併後不得超過影片時長的 80%（exceedsSubmissionCoverage）
 *
 * BBZQ 不做靜音，因此一般分類不提供 mute；驚嚇片段在服務端只允許 mute，提交時照送 mute，
 * 播放時由 BBZQ 直接跳過。
 */
internal object SponsorBlockSubmitDialog {
    private const val MIN_POI_START_SEC = 2.0
    private const val MAX_COVERAGE_RATIO = 0.8
    private const val DUPLICATE_OVERLAP_RATIO = 0.8
    private const val CATEGORY_PADDING = "padding"
    private const val CATEGORY_JUMPSCARE = "jumpscare"

    private class Draft(var category: SponsorBlockCategory, var action: String, var start: String, var end: String)

    /** 未送出的草稿，依影片（bvid + cid）保存，直到本次宿主進程結束。 */
    private val drafts = ConcurrentHashMap<String, MutableList<Draft>>()
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    /** BBZQ 提供的提交動作：跳過、整段標籤、精彩時刻；驚嚇片段只有服務端要求的 mute。 */
    private fun submittableActions(category: SponsorBlockCategory): List<String> =
        if (category.key == CATEGORY_JUMPSCARE) {
            listOf(BilibiliSponsorBlock.ACTION_MUTE)
        } else {
            category.actions.filter { it != BilibiliSponsorBlock.ACTION_MUTE }
        }

    private val submittableCategories: List<SponsorBlockCategory>
        get() = ModuleSettings.skipVideoAdCategories.filter { submittableActions(it).isNotEmpty() }

    fun show(activity: Activity, prefs: SharedPreferences, log: (String, Throwable?) -> Unit) {
        val snapshot = SkipVideoAdState.lastPlayback
        if (snapshot == null) {
            Toast.makeText(activity, "请先播放视频，再提交空降片段", Toast.LENGTH_SHORT).show()
            return
        }
        val identity = snapshot.identity
        val durationSec = snapshot.durationMs.takeIf { it > 0L }?.div(1000.0)
        val userId = ModuleSettings.resolveSponsorBlockUserId(prefs, activity.applicationContext)
        val videoDrafts = drafts.getOrPut(identity.key) { mutableListOf() }
        if (videoDrafts.isEmpty()) videoDrafts += newDraft(snapshot.positionMs)

        // 背景取得現有片段，用於重複提示；取不到不影響提交。
        var existing: List<BilibiliSponsorBlock.Segment> = emptyList()
        Thread({
            val fetched = runCatching { BilibiliSponsorBlock.fetchVideoSegments(identity.bvid).segments }.getOrNull()
            if (fetched != null) existing = fetched.filter { it.cid.isBlank() || it.cid == identity.cid }
        }, "bbzq-sb-existing").start()

        val rows = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        fun rebuild() {
            rows.removeAllViews()
            videoDrafts.forEachIndexed { index, draft ->
                rows.addView(draftRow(activity, index, draft, onChanged = ::rebuild) {
                    videoDrafts.remove(draft)
                    rebuild()
                })
            }
        }
        rebuild()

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
            if (ModuleSettings.checkSponsorBlockUserId(userId) == ModuleSettings.SponsorBlockUserIdCheck.BELOW_SERVER_MINIMUM) {
                addView(note(activity, "你的私人 ID 少于 ${ModuleSettings.SPONSOR_BLOCK_SERVER_MIN_USER_ID_LENGTH} 位，默认配置的服务器会拒绝提交。"))
            }
            addView(rows)
            addView(Button(activity).apply {
                text = "＋ 添加片段"
                isAllCaps = false
                setOnClickListener {
                    videoDrafts += newDraft(SkipVideoAdState.lastPlayback?.positionMs ?: 0L)
                    rebuild()
                }
            })
            addView(note(activity, "提交后片段会公开收录到空降助手数据库，请确认时间准确。时间格式：分:秒（如 1:23.5）或秒数。"))
        }

        val dialog = AlertDialog.Builder(activity)
            .setTitle("提交空降片段")
            .setView(ScrollView(activity).apply { addView(content) })
            .setNegativeButton("关闭", null)
            .setPositiveButton("提交", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { button ->
                val parsed = validate(videoDrafts, durationSec)
                parsed.error?.let {
                    Toast.makeText(activity, it, Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                val segments = parsed.segments
                val confirmations = buildList {
                    if (ModuleSettings.checkSponsorBlockUserId(userId) == ModuleSettings.SponsorBlockUserIdCheck.BELOW_SERVER_MINIMUM) {
                        add("私人 ID 少于 ${ModuleSettings.SPONSOR_BLOCK_SERVER_MIN_USER_ID_LENGTH} 位，服务器很可能拒绝。")
                    }
                    duplicateOf(segments, existing)?.let { add("与已有片段重叠：$it") }
                }
                val send = {
                    button.isEnabled = false
                    submitAsync(activity, identity, durationSec ?: 0.0, userId, segments, log) { success ->
                        if (success) {
                            drafts.remove(identity.key)
                            dialog.dismiss()
                        } else {
                            button.isEnabled = true
                        }
                    }
                }
                if (confirmations.isEmpty()) {
                    send()
                } else {
                    AlertDialog.Builder(activity)
                        .setTitle("确认提交？")
                        .setMessage(confirmations.joinToString("\n\n"))
                        .setNegativeButton("取消", null)
                        .setPositiveButton("仍要提交") { _, _ -> send() }
                        .show()
                }
            }
        }
        dialog.show()
    }

    private fun newDraft(positionMs: Long): Draft {
        val category = submittableCategories.first()
        val time = formatTime(positionMs)
        return Draft(category, submittableActions(category).first(), time, time)
    }

    private fun draftRow(
        activity: Activity,
        index: Int,
        draft: Draft,
        onChanged: () -> Unit,
        onRemove: () -> Unit,
    ) = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(activity, 12), 0, 0)
        addView(LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(activity).apply {
                text = "片段 ${index + 1}"
                setTypeface(typeface, Typeface.BOLD)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(smallButton(activity, "删除") { onRemove() })
        })
        addView(smallButton(activity, "分类：${draft.category.label}") {
            val categories = submittableCategories
            AlertDialog.Builder(activity)
                .setTitle("选择分类")
                .setItems(categories.map { it.label }.toTypedArray()) { _, which ->
                    draft.category = categories[which]
                    if (draft.action !in submittableActions(draft.category)) {
                        draft.action = submittableActions(draft.category).first()
                    }
                    onChanged()
                }
                .show()
        })
        val actions = submittableActions(draft.category)
        if (actions.size > 1) {
            addView(smallButton(activity, "动作：${SponsorBlockSegmentListDialog.actionLabel(draft.action)}") {
                draft.action = actions[(actions.indexOf(draft.action) + 1) % actions.size]
                onChanged()
            })
        }
        when (draft.action) {
            BilibiliSponsorBlock.ACTION_FULL -> addView(note(activity, "整段标签：标记整个视频属于此分类，不需要时间。"))
            BilibiliSponsorBlock.ACTION_POI -> addView(timeRow(activity, "时间点", draft.start) { draft.start = it })
            else -> {
                addView(timeRow(activity, "开始", draft.start) { draft.start = it })
                addView(timeRow(activity, "结束", draft.end) { draft.end = it })
            }
        }
    }

    private class Validation(val segments: List<BilibiliSponsorBlock.NewSegment>, val error: String?)

    private fun validate(drafts: List<Draft>, durationSec: Double?): Validation {
        if (drafts.isEmpty()) return Validation(emptyList(), "请至少添加一个片段")
        val segments = mutableListOf<BilibiliSponsorBlock.NewSegment>()
        drafts.forEachIndexed { index, draft ->
            val label = "片段 ${index + 1}"
            val segment = when (draft.action) {
                BilibiliSponsorBlock.ACTION_FULL -> BilibiliSponsorBlock.NewSegment(0.0, 0.0, draft.category.key, draft.action)
                BilibiliSponsorBlock.ACTION_POI -> {
                    val time = parseTime(draft.start) ?: return Validation(emptyList(), "$label：时间格式不正确")
                    if (time < MIN_POI_START_SEC) return Validation(emptyList(), "$label：精彩时刻不能早于 ${MIN_POI_START_SEC.toInt()} 秒")
                    if (durationSec != null && time > durationSec) return Validation(emptyList(), "$label：超出视频时长")
                    BilibiliSponsorBlock.NewSegment(time, time, draft.category.key, draft.action)
                }
                else -> {
                    val start = parseTime(draft.start) ?: return Validation(emptyList(), "$label：开始时间格式不正确")
                    val end = parseTime(draft.end) ?: return Validation(emptyList(), "$label：结束时间格式不正确")
                    if (end <= start) return Validation(emptyList(), "$label：结束时间必须晚于开始时间")
                    if (durationSec != null && end > durationSec) return Validation(emptyList(), "$label：结束时间超出视频时长")
                    val minimum = draft.category.minimumSkipDurationSec
                    if (draft.action == BilibiliSponsorBlock.ACTION_SKIP && end - start < minimum) {
                        return Validation(emptyList(), "$label：${draft.category.label}至少需要 ${minimum.toInt()} 秒")
                    }
                    BilibiliSponsorBlock.NewSegment(start, end, draft.category.key, draft.action)
                }
            }
            segments += segment
        }
        if (durationSec != null && durationSec > 0 && coverage(segments) > durationSec * MAX_COVERAGE_RATIO) {
            return Validation(emptyList(), "片段合计超过视频时长的 80%，服务器会拒绝")
        }
        return Validation(segments, null)
    }

    /** 與服務端 exceedsSubmissionCoverage 一致：合併重疊區間後加總，排除 padding、整段標籤與時間點。 */
    private fun coverage(segments: List<BilibiliSponsorBlock.NewSegment>): Double {
        val ranges = segments
            .filter { it.category != CATEGORY_PADDING && it.end > it.start }
            .map { it.start to it.end }
            .sortedBy { it.first }
        var total = 0.0
        var currentStart = Double.NaN
        var currentEnd = Double.NaN
        for ((start, end) in ranges) {
            if (currentStart.isNaN() || start > currentEnd) {
                if (!currentStart.isNaN()) total += currentEnd - currentStart
                currentStart = start
                currentEnd = end
            } else if (end > currentEnd) {
                currentEnd = end
            }
        }
        if (!currentStart.isNaN()) total += currentEnd - currentStart
        return total
    }

    /** 同分類、重疊達較短片段 80% 視為可能重複，回傳描述；沒有則為 null。 */
    private fun duplicateOf(
        segments: List<BilibiliSponsorBlock.NewSegment>,
        existing: List<BilibiliSponsorBlock.Segment>,
    ): String? {
        for (segment in segments) {
            val match = existing.firstOrNull { old ->
                old.category == segment.category && old.actionType == segment.actionType && when (segment.actionType) {
                    BilibiliSponsorBlock.ACTION_FULL -> true
                    BilibiliSponsorBlock.ACTION_POI -> kotlin.math.abs(old.start - segment.start) < 2.0
                    else -> {
                        val overlap = minOf(old.end.toDouble(), segment.end) - maxOf(old.start.toDouble(), segment.start)
                        val shorter = minOf(old.end - old.start, (segment.end - segment.start).toFloat())
                        shorter > 0 && overlap >= shorter * DUPLICATE_OVERLAP_RATIO
                    }
                }
            } ?: continue
            val label = ModuleSettings.skipVideoAdCategories.firstOrNull { it.key == match.category }?.label ?: match.category
            return "$label ${formatTime((match.start * 1000).toLong())} – ${formatTime((match.end * 1000).toLong())}（票数 ${match.votes}）。重复提交可能被扣信誉，确认不是同一段吗？"
        }
        return null
    }

    private fun submitAsync(
        activity: Activity,
        identity: SkipVideoAdState.VideoIdentity,
        durationSec: Double,
        userId: String,
        segments: List<BilibiliSponsorBlock.NewSegment>,
        log: (String, Throwable?) -> Unit,
        onDone: (Boolean) -> Unit,
    ) {
        val appContext = activity.applicationContext
        Thread({
            val result = runCatching {
                BilibiliSponsorBlock.submit(identity.bvid, identity.cid, userId, durationSec, segments)
            }.getOrElse { error ->
                log("SponsorBlock submit failed", error)
                BilibiliSponsorBlock.SubmitResult(false, null, null, error.message ?: error.javaClass.simpleName)
            }
            log("SponsorBlock submit ${identity.bvid} cid=${identity.cid} n=${segments.size} -> ${result.httpStatusCode} ${result.message}", null)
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

    private fun timeRow(context: Context, label: String, initial: String, onChange: (String) -> Unit) =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val input = EditText(context).apply {
                setText(initial)
                inputType = InputType.TYPE_CLASS_TEXT
                isSingleLine = true
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: android.text.Editable?) = onChange(s?.toString().orEmpty())
                })
            }
            addView(TextView(context).apply { text = label }, LinearLayout.LayoutParams(dp(context, 52), LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(smallButton(context, "设为当前") {
                SkipVideoAdState.lastPlayback?.let { input.setText(formatTime(it.positionMs)) }
            })
        }

    private fun smallButton(context: Context, label: String, onClick: () -> Unit) = Button(context).apply {
        text = label
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun note(context: Context, text: String) = TextView(context).apply {
        this.text = text
        textSize = 12f
        setPadding(0, dp(context, 8), 0, dp(context, 4))
    }

    internal fun formatTime(ms: Long): String {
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
}
