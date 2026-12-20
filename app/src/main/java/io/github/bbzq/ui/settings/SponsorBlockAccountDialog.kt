package io.github.bbzq.ui.settings

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.bbzq.ModuleSettings
import io.github.bbzq.ModuleSettings.SponsorBlockUserIdCheck
import io.github.bbzq.R
import io.github.bbzq.feats.BilibiliSponsorBlock
import io.github.bbzq.feats.SponsorBlockServers
import java.util.Locale

/**
 * 空降助手貢獻者帳號：公開 ID 與貢獻統計、使用者名、私人 ID 的查看與更換。
 *
 * 私人 ID 只存在模組設定（不納入設定匯出）。允許自訂（例如沿用其他平台的 ID）：
 * 少於 4 字元或含空白一律拒絕；少於 30 字元（服務端預設 minUserIDLength）提示提交會被拒、投票不計。
 */
internal fun SettingsContentFactory.showSponsorBlockAccountDialog() {
    SponsorBlockServers.initialize(prefs, context)
    val mainHandler = Handler(Looper.getMainLooper())
    val privateId = ModuleSettings.getOrCreateSponsorBlockUserId(prefs)

    val status = TextView(context).apply {
        text = context.getString(R.string.sb_account_loading)
        textSize = 14f
    }
    val content = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(8), dp(20), dp(8))
        addView(status)
        if (ModuleSettings.checkSponsorBlockUserId(privateId) == SponsorBlockUserIdCheck.BELOW_SERVER_MINIMUM) {
            addView(TextView(context).apply {
                text = context.getString(R.string.sb_account_short_id_warning, ModuleSettings.SPONSOR_BLOCK_SERVER_MIN_USER_ID_LENGTH)
                textSize = 13f
                setPadding(0, dp(10), 0, 0)
            })
        }
    }
    val dialog = AlertDialog.Builder(context)
        .setTitle(R.string.sb_account_title)
        .setView(ScrollView(context).apply { addView(content) })
        .setItems(
            arrayOf(
                context.getString(R.string.sb_account_copy_public_id),
                context.getString(R.string.sb_account_set_username),
                context.getString(R.string.sb_account_show_private_id),
                context.getString(R.string.sb_account_change_private_id),
            ),
        ) { _, which ->
            when (which) {
                0 -> copyText(context, BilibiliSponsorBlock.publicUserId(privateId), R.string.sb_account_public_id_copied)
                1 -> promptUsername(privateId)
                2 -> showPrivateId(privateId)
                3 -> promptChangePrivateId(privateId)
            }
        }
        .setNegativeButton(R.string.dialog_cancel, null)
        .create()
    dialog.show()

    Thread({
        val publicId = BilibiliSponsorBlock.publicUserId(privateId)
        val info = BilibiliSponsorBlock.getUserInfo(publicId, ignoreServerCache = true)
        mainHandler.post {
            if (!dialog.isShowing) return@post
            status.text = info.fold(
                onSuccess = { user ->
                    buildString {
                        append(context.getString(R.string.sb_account_username, user.userName.ifBlank { "—" }))
                        append('\n').append(context.getString(R.string.sb_account_segments, user.segmentCount))
                        append('\n').append(context.getString(R.string.sb_account_views, user.viewCount))
                        append('\n').append(
                            context.getString(
                                R.string.sb_account_minutes_saved,
                                String.format(Locale.ROOT, "%.1f", user.minutesSaved),
                            ),
                        )
                        if (user.vip) append('\n').append(context.getString(R.string.sb_account_vip))
                        if (user.warnings > 0) {
                            append('\n').append(context.getString(R.string.sb_account_warnings, user.warnings, user.warningReason))
                        }
                        if (user.banned) append('\n').append(context.getString(R.string.sb_account_banned))
                        append("\n\n").append(context.getString(R.string.sb_account_public_id, publicId))
                    }
                },
                onFailure = { context.getString(R.string.sb_account_load_failed, it.message ?: it.javaClass.simpleName) },
            )
        }
    }, "bbzq-sb-account").apply {
        isDaemon = true
        start()
    }
}

private fun SettingsContentFactory.promptUsername(privateId: String) {
    val input = EditText(context).apply {
        inputType = InputType.TYPE_CLASS_TEXT
        isSingleLine = true
        hint = context.getString(R.string.sb_account_username_hint)
    }
    AlertDialog.Builder(context)
        .setTitle(R.string.sb_account_set_username)
        .setView(input.withPadding(this))
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.dialog_save) { _, _ ->
            val name = input.text.toString().trim()
            when {
                name.isEmpty() || name.length > 64 -> toast(R.string.sb_account_username_invalid)
                // 服務端拒絕與私人 ID 相同的使用者名，避免私人 ID 外洩。
                name == privateId -> toast(R.string.sb_account_username_is_private_id)
                else -> runWrite(R.string.sb_account_username_updated) { BilibiliSponsorBlock.setUsername(privateId, name) }
            }
        }
        .show()
}

private fun SettingsContentFactory.showPrivateId(privateId: String) {
    AlertDialog.Builder(context)
        .setTitle(R.string.sb_account_show_private_id)
        .setMessage(context.getString(R.string.sb_account_private_id_message, privateId))
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.sb_account_copy) { _, _ ->
            copyText(context, privateId, R.string.sb_account_private_id_copied)
        }
        .show()
}

private fun SettingsContentFactory.promptChangePrivateId(currentId: String) {
    val input = EditText(context).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        isSingleLine = true
        hint = context.getString(R.string.sb_account_change_hint)
    }
    AlertDialog.Builder(context)
        .setTitle(R.string.sb_account_change_private_id)
        .setMessage(context.getString(R.string.sb_account_change_message, ModuleSettings.SPONSOR_BLOCK_MIN_USER_ID_LENGTH))
        .setView(input.withPadding(this))
        .setNegativeButton(R.string.dialog_cancel, null)
        .setNeutralButton(R.string.sb_account_generate) { _, _ ->
            confirmChange(currentId, ModuleSettings.generateSponsorBlockUserId(), null)
        }
        .setPositiveButton(R.string.dialog_save) { _, _ ->
            // 不自動去除中間字元：服務端以原字串雜湊，與其他平台對應需完全一致；僅忽略首尾空白。
            val newId = input.text.toString().trim()
            when (ModuleSettings.checkSponsorBlockUserId(newId)) {
                SponsorBlockUserIdCheck.TOO_SHORT ->
                    toast(context.getString(R.string.sb_account_id_too_short, ModuleSettings.SPONSOR_BLOCK_MIN_USER_ID_LENGTH))
                SponsorBlockUserIdCheck.INVALID_CHARACTERS -> toast(R.string.sb_account_id_invalid_chars)
                SponsorBlockUserIdCheck.BELOW_SERVER_MINIMUM -> confirmChange(
                    currentId,
                    newId,
                    context.getString(R.string.sb_account_short_id_warning, ModuleSettings.SPONSOR_BLOCK_SERVER_MIN_USER_ID_LENGTH),
                )
                SponsorBlockUserIdCheck.OK -> confirmChange(currentId, newId, null)
            }
        }
        .show()
}

private fun SettingsContentFactory.confirmChange(currentId: String, newId: String, extraWarning: String?) {
    if (newId == currentId) return
    val message = buildString {
        append(context.getString(R.string.sb_account_change_confirm))
        if (extraWarning != null) append("\n\n").append(extraWarning)
    }
    AlertDialog.Builder(context)
        .setTitle(R.string.sb_account_change_private_id)
        .setMessage(message)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setNeutralButton(R.string.sb_account_copy_old_id) { _, _ ->
            copyText(context, currentId, R.string.sb_account_private_id_copied)
        }
        .setPositiveButton(R.string.sb_account_change_apply) { _, _ ->
            prefs.edit().putString(ModuleSettings.KEY_SPONSOR_BLOCK_PRIVATE_USER_ID, newId).apply()
            toast(R.string.sb_account_changed)
        }
        .show()
}

private fun SettingsContentFactory.runWrite(successRes: Int, block: () -> BilibiliSponsorBlock.SubmitResult) {
    val mainHandler = Handler(Looper.getMainLooper())
    val appContext = context.applicationContext
    Thread({
        val result = runCatching(block)
            .getOrElse { BilibiliSponsorBlock.SubmitResult(false, null, null, it.message ?: it.javaClass.simpleName) }
        mainHandler.post {
            Toast.makeText(
                appContext,
                if (result.success) {
                    appContext.getString(successRes)
                } else {
                    appContext.getString(R.string.sb_account_write_failed, (result.httpStatusCode ?: "—").toString(), result.message)
                },
                Toast.LENGTH_LONG,
            ).show()
        }
    }, "bbzq-sb-account-write").apply {
        isDaemon = true
        start()
    }
}

private fun SettingsContentFactory.toast(resId: Int) = toast(context.getString(resId))

private fun SettingsContentFactory.toast(message: String) =
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()

private fun EditText.withPadding(factory: SettingsContentFactory) = LinearLayout(context).apply {
    setPadding(factory.dp(20), factory.dp(8), factory.dp(20), 0)
    addView(this@withPadding, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
}

private fun copyText(context: Context, text: String, toastRes: Int) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("BBZQ", text))
    Toast.makeText(context, toastRes, Toast.LENGTH_SHORT).show()
}
