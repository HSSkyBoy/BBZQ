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
import io.github.bbzq.R
import io.github.bbzq.localizedLabel
import io.github.bbzq.feats.BilibiliSponsorBlock
import io.github.bbzq.feats.BilibiliSponsorBlock.VoteType
import io.github.bbzq.feats.SponsorBlockServers

/**
 * 空降助手面板：列出目前影片（含分 P）的全部片段，可投票、撤銷、改分類，並進入提交。
 * 投票只在這裡提供，跳過提示維持精簡。
 */
internal object SponsorBlockSegmentListDialog {
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    /** [res] 為可解析模組資源的 Context（宿主內為 moduleContext），用於三語文字。 */
    fun show(activity: Activity, res: Context, prefs: SharedPreferences, log: (String, Throwable?) -> Unit) {
        val snapshot = SkipVideoAdState.lastPlayback
        if (snapshot == null) {
            Toast.makeText(activity, res.getString(R.string.sb_need_playback), Toast.LENGTH_SHORT).show()
            return
        }
        val identity = snapshot.identity
        val userId = ModuleSettings.resolveSponsorBlockUserId(prefs, activity.applicationContext)
        SponsorBlockServers.initialize(prefs, activity.applicationContext, log)

        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), dp(activity, 8))
        }
        val dialog = AlertDialog.Builder(activity)
            .setTitle(res.getString(R.string.sb_list_title, identity.bvid))
            .setView(ScrollView(activity).apply { addView(list) })
            .setNegativeButton(res.getString(R.string.sb_close), null)
            .setPositiveButton(res.getString(R.string.sb_list_submit)) { _, _ -> SponsorBlockSubmitDialog.show(activity, res, prefs, log) }
            .create()

        lateinit var reload: (Boolean) -> Unit
        fun render(segments: List<BilibiliSponsorBlock.Segment>?, error: String?) {
            list.removeAllViews()
            if (ModuleSettings.checkSponsorBlockUserId(userId) == ModuleSettings.SponsorBlockUserIdCheck.BELOW_SERVER_MINIMUM) {
                list.addView(note(activity, res.getString(R.string.sb_list_short_id, ModuleSettings.SPONSOR_BLOCK_SERVER_MIN_USER_ID_LENGTH)))
            }
            when {
                segments == null && error == null -> list.addView(note(activity, res.getString(R.string.sb_list_loading)))
                error != null -> list.addView(note(activity, res.getString(R.string.sb_list_failed, error)))
                segments.isNullOrEmpty() -> list.addView(note(activity, res.getString(R.string.sb_list_empty)))
                else -> segments.orEmpty().forEach {
                    list.addView(segmentRow(activity, res, prefs, identity, it, userId, log) {
                        reload(true)
                    })
                }
            }
        }

        reload = { ignoreCache ->
            render(null, null)
            Thread({
                val result = runCatching { BilibiliSponsorBlock.fetchVideoSegments(identity.bvid, ignoreCache = ignoreCache) }
                mainHandler.post {
                    if (!dialog.isShowing) return@post
                    result.fold(
                        onSuccess = { fetch ->
                            when (fetch.status) {
                                BilibiliSponsorBlock.FetchStatus.FAILED -> render(null, res.getString(R.string.sb_list_unreachable))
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

        dialog.show()
        reload(false)
    }

    private fun segmentRow(
        context: Activity,
        res: Context,
        prefs: SharedPreferences,
        identity: SkipVideoAdState.VideoIdentity,
        segment: BilibiliSponsorBlock.Segment,
        userId: String,
        log: (String, Throwable?) -> Unit,
        onMutated: () -> Unit,
    ) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(context, 10), 0, dp(context, 10))
        val category = ModuleSettings.sponsorBlockCategoryFor(segment.category)
        addView(TextView(context).apply {
            text = buildString {
                append(ModuleSettings.sponsorBlockCategoryLabel(res, segment.category))
                append(" · ").append(actionLabel(res, segment.actionType))
                if (segment.locked == 1) append(" · ").append(res.getString(R.string.sb_list_locked))
            }
            setTypeface(typeface, Typeface.BOLD)
            category?.let { setTextColor(it.previewColor) }
        })
        addView(TextView(context).apply {
            text = res.getString(R.string.sb_list_votes, timeRange(res, segment), segment.votes)
            textSize = 13f
        })
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            addView(actionButton(context, "👍") { vote(context, res, prefs, identity, segment, userId, VoteType.UPVOTE, null, log, onMutated) })
            addView(actionButton(context, "👎") { vote(context, res, prefs, identity, segment, userId, VoteType.DOWNVOTE, null, log, onMutated) })
            addView(actionButton(context, res.getString(R.string.sb_vote_undo)) { vote(context, res, prefs, identity, segment, userId, VoteType.UNDO, null, log, onMutated) })
            addView(actionButton(context, res.getString(R.string.sb_vote_change_category)) { chooseCategory(context, res, prefs, identity, segment, userId, log, onMutated) })
        })
    }

    /** 改分類只能改成「同樣允許該動作」的分類（服務端 voteService 的限制）。 */
    private fun chooseCategory(
        context: Activity,
        res: Context,
        prefs: SharedPreferences,
        identity: SkipVideoAdState.VideoIdentity,
        segment: BilibiliSponsorBlock.Segment,
        userId: String,
        log: (String, Throwable?) -> Unit,
        onMutated: () -> Unit,
    ) {
        val candidates = ModuleSettings.skipVideoAdCategories.filter {
            it.key != segment.category && it.key != "aigc" && segment.actionType in it.actions
        }
        if (candidates.isEmpty()) {
            Toast.makeText(context, res.getString(R.string.sb_no_other_category), Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(context)
            .setTitle(res.getString(R.string.sb_choose_new_category))
            .setItems(candidates.map { it.localizedLabel(res) }.toTypedArray()) { _, which ->
                vote(context, res, prefs, identity, segment, userId, null, candidates[which].key, log, onMutated)
            }
            .setNegativeButton(res.getString(R.string.dialog_cancel), null)
            .show()
    }

    private fun vote(
        context: Activity,
        res: Context,
        prefs: SharedPreferences,
        identity: SkipVideoAdState.VideoIdentity,
        segment: BilibiliSponsorBlock.Segment,
        userId: String,
        type: VoteType?,
        category: String?,
        log: (String, Throwable?) -> Unit,
        onMutated: () -> Unit,
    ) {
        if (segment.uuid.isBlank()) return
        if (ModuleSettings.checkSponsorBlockUserId(userId) == ModuleSettings.SponsorBlockUserIdCheck.BELOW_SERVER_MINIMUM) {
            Toast.makeText(context, res.getString(R.string.sb_vote_short_id), Toast.LENGTH_LONG).show()
            return
        }
        val appContext = context.applicationContext
        Thread({
            val result = runCatching { BilibiliSponsorBlock.vote(segment.uuid, userId, type, category, bvid = identity.bvid) }
                .getOrElse { BilibiliSponsorBlock.SubmitResult(false, null, null, it.message ?: it.javaClass.simpleName) }
            log("SponsorBlock vote ${segment.uuid} type=$type category=$category -> ${result.httpStatusCode} ${result.message}", null)
            if (result.success) {
                SkipVideoAdState.refreshSegmentsForVideo(
                    identity = identity,
                    enabledCategories = ModuleSettings.getSkipVideoAdCache(prefs).enabledCategories,
                    log = log,
                )
            }
            mainHandler.post {
                val message = when {
                    result.success -> res.getString(if (category != null) R.string.sb_vote_category_done else R.string.sb_vote_done)
                    result.httpStatusCode == 405 -> res.getString(R.string.sb_vote_duplicate)
                    else -> res.getString(
                        R.string.sb_failed_with,
                        result.httpStatusCode?.toString() ?: res.getString(R.string.sb_network_error),
                        result.message,
                    )
                }
                Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
                if (result.success) onMutated()
            }
        }, "bbzq-sb-vote").start()
    }

    internal fun actionLabel(res: Context, actionType: String): String = when (actionType) {
        BilibiliSponsorBlock.ACTION_SKIP -> res.getString(R.string.sb_action_skip)
        BilibiliSponsorBlock.ACTION_MUTE -> res.getString(R.string.sb_action_mute)
        BilibiliSponsorBlock.ACTION_FULL -> res.getString(R.string.sb_action_full)
        BilibiliSponsorBlock.ACTION_POI -> res.getString(R.string.sb_action_poi)
        else -> actionType
    }

    private fun timeRange(res: Context, segment: BilibiliSponsorBlock.Segment): String = when (segment.actionType) {
        BilibiliSponsorBlock.ACTION_FULL -> res.getString(R.string.sb_whole_video)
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
