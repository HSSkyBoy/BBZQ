package io.github.bbzq.ui.settings

import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.bbzq.ModuleSettings
import io.github.bbzq.R
import io.github.bbzq.feats.BilibiliSponsorBlock
import io.github.bbzq.feats.SponsorBlockServerCatalog
import io.github.bbzq.feats.SponsorBlockServerCatalog.CatalogRole
import io.github.bbzq.feats.SponsorBlockServerCatalog.NodeMode
import io.github.bbzq.feats.SponsorBlockServers
import io.github.bbzq.feats.SponsorBlockServers.NodeHealthState
import java.net.URI

/**
 * 空降助手 API 伺服器管理：支援從 `nkbe.top/bilisponsorblock/servers.v4.json` 匯入/同步節點、
 * 檢視各節點健康狀態與地區/寫入模式、探測 `/api/ready` 連通性、切換優先主站及手動匯入。
 */
internal fun SettingsContentFactory.sponsorBlockPreferredNodeSummaryText(): String {
    SponsorBlockServers.initialize(prefs, context)
    val status = SponsorBlockServers.getRouterStatus()
    val preferredLabel = if (status.preferredPrimary.isBlank()) {
        context.getString(R.string.sb_server_primary_auto)
    } else {
        hostDisplay(status.preferredPrimary)
    }
    return context.getString(
        R.string.sb_server_select_node_summary,
        preferredLabel,
        hostDisplay(status.activeAddress),
    )
}

internal fun SettingsContentFactory.sponsorBlockServerSummaryText(): String {
    SponsorBlockServers.initialize(prefs, context)
    val status = SponsorBlockServers.getRouterStatus()
    val activeHost = hostDisplay(status.activeAddress)
    val sourceLabel = status.updatedAt.ifBlank { context.getString(R.string.sb_server_source_nkbe) }
    return context.getString(R.string.sb_server_entry_summary, activeHost, status.nodes.size, sourceLabel)
}

internal fun SettingsContentFactory.showSelectSponsorBlockNodeDialog() {
    SponsorBlockServers.initialize(prefs, context)
    showSelectPrimaryServerDialog(SponsorBlockServers.getRouterStatus())
}

internal fun SettingsContentFactory.syncSponsorBlockCatalogFromNkbe() {
    SponsorBlockServers.initialize(prefs, context)
    syncCatalogFromNkbe()
}

internal fun SettingsContentFactory.showSponsorBlockServerDialog() {
    SponsorBlockServers.initialize(prefs, context)
    val status = SponsorBlockServers.getRouterStatus()

    val summaryText = buildString {
        append(
            context.getString(
                R.string.sb_server_dialog_header,
                hostDisplay(status.activeAddress),
                status.sourceUrl.ifBlank { SponsorBlockServerCatalog.COMMUNITY_SERVER_CONFIG_URL },
                status.updatedAt.ifBlank { "—" },
                status.nodes.size,
                status.preferredPrimary.ifBlank { context.getString(R.string.sb_server_primary_auto) },
            ),
        )
        append("\n\n").append(context.getString(R.string.sb_server_nodes_heading))
        status.nodes.forEach { entry ->
            append('\n')
            append(if (entry.active) "● " else "○ ")
            append(hostDisplay(entry.node.url))
            append(" [").append(healthLabel(entry.state)).append(']')
            val tags = buildList {
                add(
                    context.getString(
                        if (entry.node.role == CatalogRole.PRIMARY) R.string.sb_server_role_primary
                        else R.string.sb_server_role_mirror,
                    ),
                )
                if (entry.node.region.isNotBlank()) add(entry.node.region)
                when (entry.node.mode) {
                    NodeMode.READ_WRITE -> add(context.getString(R.string.sb_server_mode_rw))
                    NodeMode.UPSTREAM_FIRST -> add(context.getString(R.string.sb_server_mode_upstream))
                    NodeMode.READ_ONLY -> add(context.getString(R.string.sb_server_mode_ro))
                    NodeMode.UNKNOWN -> Unit
                }
                if (entry.node.ipStack.equals("IPv6", ignoreCase = true)) add("IPv6")
            }
            if (tags.isNotEmpty()) {
                append(" · ").append(tags.joinToString(" / "))
            }
        }
    }

    val detailsView = TextView(context).apply {
        text = summaryText
        textSize = 13f
        setTextColor(summaryTextColor)
        setPadding(dp(20), dp(12), dp(20), dp(12))
    }

    AlertDialog.Builder(context)
        .setTitle(R.string.sb_server_manage_title)
        .setView(ScrollView(context).apply { addView(detailsView) })
        .setPositiveButton(R.string.sb_server_action_probe_active) { _, _ ->
            probeActiveServer(status.activeAddress)
        }
        .setNeutralButton(R.string.sb_server_action_more) { _, _ ->
            showServerMoreActionsDialog(status)
        }
        .setNegativeButton(R.string.sb_close, null)
        .show()
}

private fun SettingsContentFactory.showServerMoreActionsDialog(status: SponsorBlockServers.RouterStatus) {
    AlertDialog.Builder(context)
        .setTitle(R.string.sb_server_title)
        .setItems(
            arrayOf(
                context.getString(R.string.sb_server_action_select_primary),
                context.getString(R.string.sb_server_action_sync_nkbe),
                context.getString(R.string.sb_server_action_manual_import),
                context.getString(R.string.sb_server_action_reset),
            ),
        ) { _, which ->
            when (which) {
                0 -> showSelectPrimaryServerDialog(status)
                1 -> syncCatalogFromNkbe()
                2 -> showManualServerImportDialog()
                3 -> resetServerConfigToDefault()
            }
        }
        .setNegativeButton(R.string.dialog_cancel, null)
        .show()
}

private fun SettingsContentFactory.syncCatalogFromNkbe() {
    val mainHandler = Handler(Looper.getMainLooper())
    val appContext = context.applicationContext
    Toast.makeText(context, R.string.sb_server_syncing, Toast.LENGTH_SHORT).show()
    Thread({
        prefs.edit()
            .putString(ModuleSettings.KEY_SPONSOR_BLOCK_SERVER_SOURCE_URL, SponsorBlockServerCatalog.COMMUNITY_SERVER_CONFIG_URL)
            .apply()
        val result = SponsorBlockServers.refreshCatalogFromSource(
            sourceUrl = SponsorBlockServerCatalog.COMMUNITY_SERVER_CONFIG_URL,
            saveToPrefs = prefs,
        )
        mainHandler.post {
            result.fold(
                onSuccess = { synced ->
                    BilibiliSponsorBlock.clearSegmentCache()
                    val activity = context as? android.app.Activity
                    if (activity == null || (!activity.isFinishing && !activity.isDestroyed)) refresh()
                    Toast.makeText(
                        appContext,
                        appContext.getString(
                            R.string.sb_server_sync_success,
                            synced.nodes.size,
                            synced.updatedAt.ifBlank { appContext.getString(R.string.sb_server_source_nkbe) },
                        ),
                        Toast.LENGTH_LONG,
                    ).show()
                },
                onFailure = { error ->
                    Toast.makeText(
                        appContext,
                        appContext.getString(R.string.sb_server_sync_failed, error.message ?: error.javaClass.simpleName),
                        Toast.LENGTH_LONG,
                    ).show()
                },
            )
        }
    }, "bbzq-sb-sync-nkbe").apply {
        isDaemon = true
        start()
    }
}

private fun SettingsContentFactory.showSelectPrimaryServerDialog(status: SponsorBlockServers.RouterStatus) {
    val addresses = listOf("") + status.nodes.map { it.node.url }
    val labels = buildList {
        add(context.getString(R.string.sb_server_primary_auto))
        status.nodes.forEach { entry ->
            val role = context.getString(
                if (entry.node.role == CatalogRole.PRIMARY) R.string.sb_server_role_primary
                else R.string.sb_server_role_mirror,
            )
            val region = entry.node.region.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
            val mode = when (entry.node.mode) {
                NodeMode.READ_WRITE -> " · ${context.getString(R.string.sb_server_mode_rw)}"
                NodeMode.UPSTREAM_FIRST -> " · ${context.getString(R.string.sb_server_mode_upstream)}"
                NodeMode.READ_ONLY -> " · ${context.getString(R.string.sb_server_mode_ro)}"
                NodeMode.UNKNOWN -> ""
            }
            val stack = if (entry.node.ipStack.equals("IPv6", ignoreCase = true)) " · IPv6" else ""
            add("${hostDisplay(entry.node.url)} ($role$region$mode$stack)")
        }
    }.toTypedArray()
    val selected = addresses.indexOf(status.preferredPrimary).coerceAtLeast(0)
    AlertDialog.Builder(context)
        .setTitle(R.string.sb_server_action_select_primary)
        .setSingleChoiceItems(labels, selected) { dialog, which ->
            dialog.dismiss()
            SponsorBlockServers.setPreferredPrimary(addresses[which], saveToPrefs = prefs)
            refresh()
            Toast.makeText(context, R.string.sb_server_primary_updated, Toast.LENGTH_SHORT).show()
        }
        .setNegativeButton(R.string.dialog_cancel, null)
        .show()
}

private fun SettingsContentFactory.probeActiveServer(address: String) {
    if (address.isBlank()) return
    val mainHandler = Handler(Looper.getMainLooper())
    val appContext = context.applicationContext
    Toast.makeText(context, context.getString(R.string.sb_server_probing, hostDisplay(address)), Toast.LENGTH_SHORT).show()
    Thread({
        val probe = SponsorBlockServers.probeNode(address)
        mainHandler.post {
            val activity = context as? android.app.Activity
            if (activity == null || (!activity.isFinishing && !activity.isDestroyed)) refresh()
            val msg = if (probe.available) {
                appContext.getString(R.string.sb_server_probe_ok, hostDisplay(probe.address), probe.latencyMs)
            } else {
                appContext.getString(R.string.sb_server_probe_failed, hostDisplay(probe.address), probe.message)
            }
            Toast.makeText(appContext, msg, Toast.LENGTH_LONG).show()
        }
    }, "bbzq-sb-probe").apply {
        isDaemon = true
        start()
    }
}

private fun SettingsContentFactory.showManualServerImportDialog() {
    val input = EditText(context).apply {
        setText(ModuleSettings.getSponsorBlockServerSourceUrl(prefs))
        hint = context.getString(R.string.sb_server_manual_hint)
        minLines = 2
        maxLines = 6
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
    }
    val container = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(8), dp(20), 0)
        addView(input)
    }
    AlertDialog.Builder(context)
        .setTitle(R.string.sb_server_manual_title)
        .setMessage(R.string.sb_server_manual_message)
        .setView(container)
        .setNegativeButton(R.string.dialog_cancel, null)
        .setPositiveButton(R.string.dialog_save) { _, _ ->
            val raw = input.text?.toString()?.trim().orEmpty()
            if (raw.isBlank()) {
                Toast.makeText(context, R.string.sb_server_manual_invalid, Toast.LENGTH_SHORT).show()
                return@setPositiveButton
            }
            val mainHandler = Handler(Looper.getMainLooper())
            val appContext = context.applicationContext
            Toast.makeText(context, R.string.sb_server_syncing, Toast.LENGTH_SHORT).show()
            Thread({
                val result = SponsorBlockServers.importUserInput(raw, saveToPrefs = prefs)
                mainHandler.post {
                    result.fold(
                        onSuccess = { imported ->
                            BilibiliSponsorBlock.clearSegmentCache()
                            val activity = context as? android.app.Activity
                            if (activity == null || (!activity.isFinishing && !activity.isDestroyed)) refresh()
                            Toast.makeText(
                                appContext,
                                appContext.getString(
                                    R.string.sb_server_sync_success,
                                    imported.nodes.size,
                                    imported.updatedAt.ifBlank { hostDisplay(imported.primary) },
                                ),
                                Toast.LENGTH_LONG,
                            ).show()
                        },
                        onFailure = { error ->
                            val msg = if (error is IllegalArgumentException) {
                                appContext.getString(R.string.sb_server_manual_invalid)
                            } else {
                                appContext.getString(R.string.sb_server_sync_failed, error.message ?: error.javaClass.simpleName)
                            }
                            Toast.makeText(appContext, msg, Toast.LENGTH_LONG).show()
                        },
                    )
                }
            }, "bbzq-sb-manual-import").apply {
                isDaemon = true
                start()
            }
        }
        .show()
}

private fun SettingsContentFactory.resetServerConfigToDefault() {
    prefs.edit()
        .putString(ModuleSettings.KEY_SPONSOR_BLOCK_SERVER_SOURCE_URL, SponsorBlockServerCatalog.COMMUNITY_SERVER_CONFIG_URL)
        .remove(ModuleSettings.KEY_SPONSOR_BLOCK_PRIMARY_SERVER)
        .remove(ModuleSettings.KEY_SPONSOR_BLOCK_SERVER_CATALOG)
        .remove(ModuleSettings.KEY_SPONSOR_BLOCK_SERVER_CATALOG_UPDATED_AT)
        .apply()
    SponsorBlockServers.initialize(prefs, context)
    SponsorBlockServers.resetHealth()
    BilibiliSponsorBlock.clearSegmentCache()
    refresh()
    Toast.makeText(context, R.string.sb_server_reset_done, Toast.LENGTH_SHORT).show()
}

private fun SettingsContentFactory.healthLabel(state: NodeHealthState): String = when (state) {
    NodeHealthState.ACTIVE -> context.getString(R.string.sb_server_state_active)
    NodeHealthState.AVAILABLE -> context.getString(R.string.sb_server_state_available)
    NodeHealthState.RECOVERING -> context.getString(R.string.sb_server_state_recovering)
    NodeHealthState.OPEN -> context.getString(R.string.sb_server_state_open)
}

private fun hostDisplay(url: String): String =
    runCatching { URI(url).host?.takeIf { it.isNotBlank() } }.getOrNull() ?: url.ifBlank { "—" }
