package io.github.bbzq.feats.hook.ad

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.bbzq.ModuleSettings
import io.github.bbzq.feats.BilibiliSponsorBlock
import io.github.bbzq.feats.BilibiliSponsorBlock.VoteType

/**
 * 空降助手面板：列出目前影片（含分 P）的全部片段，可投票、撤銷、改分類，並進入提交。
 * 投票只在這裡提供，跳過提示維持精簡。
 */
internal object SponsorBlockSegmentListDialog {
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    fun show(activity: Activity, prefs: SharedPreferences, log: (String, Throwable?) -> Unit) {
        val snapshot = SkipVideoAdState.lastPlayback
        if (snapshot == null) {
            Toast.makeText(activity, "请先播放视频，再打开空降助手", Toast.LENGTH_SHORT).show()
            return
        }
        val identity = snapshot.identity
        val userId = ModuleSettings.resolveSponsorBlockUserId(prefs, activity.applicationContext)

        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), dp(activity, 8))
        }
        val dialog = AlertDialog.Builder(activity)
            .setTitle("空降助手 · ${identity.bvid}")
            .setView(ScrollView(activity).apply { addView(list) })
            .setNegativeButton("关闭", null)
            .setPositiveButton("提交片段") { _, _ -> SponsorBlockSubmitDialog.show(activity, prefs, log) }
            .create()

        fun render(segments: List<BilibiliSponsorBlock.Segment>?, error: String?) {
            list.removeAllViews()
            if (ModuleSettings.checkSponsorBlockUserId(userId) == ModuleSettings.SponsorBlockUserIdCheck.BELOW_SERVER_MINIMUM) {
                list.addView(note(activity, "你的私人 ID 少于 ${ModuleSettings.SPONSOR_BLOCK_SERVER_MIN_USER_ID_LENGTH} 位：服务器会忽略投票、拒绝提交。"))
            }
            when {
                segments == null && error == null -> list.addView(note(activity, "正在获取片段…"))
                error != null -> list.addView(note(activity, "获取失败：$error"))
                segments.isNullOrEmpty() -> list.addView(note(activity, "这个视频（当前分 P）还没有片段。"))
                else -> segments.orEmpty().forEach { list.addView(segmentRow(activity, it, userId, log)) }
            }
        }

        render(null, null)
        dialog.show()
        Thread({
            val result = runCatching { BilibiliSponsorBlock.fetchVideoSegments(identity.bvid) }
            mainHandler.post {
                if (!dialog.isShowing) return@post
                result.fold(
                    onSuccess = { fetch ->
                        when (fetch.status) {
                            BilibiliSponsorBlock.FetchStatus.FAILED -> render(null, "无法连接空降助手服务器")
                            else -> render(
                                fetch.segments
                                    .filter { it.cid.isBlank() || it.cid == identity.cid }
                                    .sortedBy { it.start },
                                null,
                            )
                        }
                    },
                    onFailure = { render(null, it.message ?: it.javaClass.simpleName) },
                )
            }
        }, "bbzq-sb-list").start()
    }

    private fun segmentRow(
        context: Activity,
        segment: BilibiliSponsorBlock.Segment,
        userId: String,
        log: (String, Throwable?) -> Unit,
    ) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(context, 10), 0, dp(context, 10))
        val category = ModuleSettings.skipVideoAdCategories.firstOrNull { it.key == segment.category }
        addView(TextView(context).apply {
            text = buildString {
                append(category?.label ?: segment.category)
                append(" · ").append(actionLabel(segment.actionType))
                if (segment.locked == 1) append(" · 已锁定")
            }
            setTypeface(typeface, Typeface.BOLD)
            category?.let { setTextColor(it.previewColor) }
        })
        addView(TextView(context).apply {
            text = "${timeRange(segment)} · 票数 ${segment.votes}"
            textSize = 13f
        })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            addView(actionButton(context, "👍") { vote(context, segment, userId, VoteType.UPVOTE, null, log) })
            addView(actionButton(context, "👎") { vote(context, segment, userId, VoteType.DOWNVOTE, null, log) })
            addView(actionButton(context, "撤销") { vote(context, segment, userId, VoteType.UNDO, null, log) })
            addView(actionButton(context, "改分类") { chooseCategory(context, segment, userId, log) })
        })
    }

    /** 改分類只能改成「同樣允許該動作」的分類（服務端 voteService 的限制）。 */
    private fun chooseCategory(
        context: Activity,
        segment: BilibiliSponsorBlock.Segment,
        userId: String,
        log: (String, Throwable?) -> Unit,
    ) {
        val candidates = ModuleSettings.skipVideoAdCategories.filter {
            it.key != segment.category && segment.actionType in it.actions
        }
        if (candidates.isEmpty()) {
            Toast.makeText(context, "没有可改成的分类", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(context)
            .setTitle("改为哪个分类？")
            .setItems(candidates.map { it.label }.toTypedArray()) { _, which ->
                vote(context, segment, userId, null, candidates[which].key, log)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun vote(
        context: Activity,
        segment: BilibiliSponsorBlock.Segment,
        userId: String,
        type: VoteType?,
        category: String?,
        log: (String, Throwable?) -> Unit,
    ) {
        if (segment.uuid.isBlank()) return
        if (ModuleSettings.checkSponsorBlockUserId(userId) == ModuleSettings.SponsorBlockUserIdCheck.BELOW_SERVER_MINIMUM) {
            Toast.makeText(context, "私人 ID 过短，服务器不会计入这次投票", Toast.LENGTH_LONG).show()
            return
        }
        val appContext = context.applicationContext
        Thread({
            val result = runCatching { BilibiliSponsorBlock.vote(segment.uuid, userId, type, category) }
                .getOrElse { BilibiliSponsorBlock.SubmitResult(false, null, null, it.message ?: it.javaClass.simpleName) }
            log("SponsorBlock vote ${segment.uuid} type=$type category=$category -> ${result.httpStatusCode} ${result.message}", null)
            mainHandler.post {
                val message = if (result.success) {
                    if (category != null) "已提交改分类" else "投票成功"
                } else {
                    "失败（${result.httpStatusCode ?: "网络错误"}）：${result.message}"
                }
                Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
            }
        }, "bbzq-sb-vote").start()
    }

    internal fun actionLabel(actionType: String): String = when (actionType) {
        BilibiliSponsorBlock.ACTION_SKIP -> "跳过"
        BilibiliSponsorBlock.ACTION_MUTE -> "静音（BBZQ 按跳过处理）"
        BilibiliSponsorBlock.ACTION_FULL -> "整段标签"
        BilibiliSponsorBlock.ACTION_POI -> "精彩时刻"
        else -> actionType
    }

    private fun timeRange(segment: BilibiliSponsorBlock.Segment): String = when (segment.actionType) {
        BilibiliSponsorBlock.ACTION_FULL -> "整个视频"
        BilibiliSponsorBlock.ACTION_POI -> SponsorBlockSubmitDialog.formatTime((segment.start * 1000).toLong())
        else -> "${SponsorBlockSubmitDialog.formatTime((segment.start * 1000).toLong())} – " +
            SponsorBlockSubmitDialog.formatTime((segment.end * 1000).toLong())
    }

    private fun actionButton(context: Context, label: String, onClick: () -> Unit) = Button(context).apply {
        text = label
        isAllCaps = false
        minWidth = 0
        minimumWidth = 0
        setOnClickListener { onClick() }
    }

    private fun note(context: Context, text: String) = TextView(context).apply {
        this.text = text
        textSize = 13f
        setPadding(0, dp(context, 6), 0, dp(context, 6))
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()
}
