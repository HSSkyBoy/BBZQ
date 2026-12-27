package io.github.bbzq

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.bbzq.feats.HookHealthTracker
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import io.github.bbzq.prefs.CustomSkinConfigPorter
import io.github.bbzq.prefs.ReadableModulePreferences
import io.github.bbzq.ui.AccountWatermarkView
import io.github.bbzq.ui.LocaleHelper
import io.github.bbzq.ui.settings.SettingsCategory
import io.github.bbzq.ui.settings.SettingsContentFactory
import io.github.bbzq.ui.settings.SettingsSearchDialog
import io.github.bbzq.ui.settings.SettingsSearchTarget
import io.github.bbzq.ui.settings.dp
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SettingsActivity : Activity() {
    private val prefs by lazy {
        val base = getSharedPreferences(ModuleSettings.PREFS_NAME, MODE_PRIVATE)
        ReadableModulePreferences(this, base)
    }

    private var hostEntry = false

    private var pendingImportArchive: ByteArray? = null
    private var currentFactory: SettingsContentFactory? = null
    private var pendingSearchRevealKey: String? = null
    private var searchHighlightView: View? = null
    private var searchHighlightDrawable: GradientDrawable? = null
    private var searchHighlightAnimator: ValueAnimator? = null
    private var searchHighlightRunnable: Runnable? = null

    private val pageStack = ArrayDeque<String>()
    private val pageScrollPositions = mutableMapOf<String, Int>()
    private var currentPage: String? = null
    private lateinit var toolbarTitleView: TextView
    private lateinit var backButtonView: TextView
    private lateinit var contentContainer: FrameLayout

    // Android 13+ Predictive Back callback
    private var backInvokedCallback: OnBackInvokedCallback? = null
    private var isBackCallbackRegistered = false

    // Track current bottom inset so new pages get it applied immediately
    private var currentBottomInset: Int = 0
    private var toolbarBaseTop: Int = 0

    override fun attachBaseContext(newBase: Context) {
        val basePrefs = newBase.getSharedPreferences(ModuleSettings.PREFS_NAME, Context.MODE_PRIVATE)
        val lang = ModuleSettings.getAppLanguage(basePrefs)
        super.attachBaseContext(LocaleHelper.wrapContext(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            val savedStack = savedInstanceState.getStringArrayList(KEY_PAGE_STACK)
            if (!savedStack.isNullOrEmpty()) {
                pageStack.clear()
                savedStack.forEach { pageStack.addLast(allowedPage(it)) }
            }
            savedInstanceState.getBundle(KEY_PAGE_SCROLL_POSITIONS)?.let { positions ->
                positions.keySet().forEach { page ->
                    pageScrollPositions[page] = positions.getInt(page)
                }
            }
        }
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        hostEntry = intent.hasExtra(RuntimeEnvironmentInfo.EXTRA_RUNTIME_VALUES)
        RuntimeEnvironmentInfo.applyRuntimeSnapshotFromIntent(intent, prefs)
        importHookHealthFromIntent(intent)
        LinkerGuard.triggerConflict(this)

        when (RuntimeEnvironmentInfo.frameworkGate(prefs)) {
            RuntimeEnvironmentInfo.FrameworkGate.ALLOWED -> setupContent()
            // 尚未验证过 Root 时先说明用途，用户确认后才发起 su 请求。
            RuntimeEnvironmentInfo.FrameworkGate.NEEDS_ROOT -> if (ModuleSettings.isRootGateVerified(prefs)) {
                verifyRootThenSetup()
            } else {
                showFrameworkGateDialog(
                    R.string.framework_gate_root_title,
                    R.string.framework_gate_root_guide_message,
                    R.string.framework_gate_continue,
                )
            }
            RuntimeEnvironmentInfo.FrameworkGate.BLOCKED -> finish()
        }
    }

    private fun verifyRootThenSetup() {
        Thread {
            val granted = RootUtils.executeSuCommand("id").isSuccess
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                prefs.edit().putBoolean(ModuleSettings.KEY_ROOT_GATE_VERIFIED, granted).apply()
                if (granted) {
                    setupContent()
                } else {
                    showFrameworkGateDialog(
                        R.string.framework_gate_root_title,
                        R.string.framework_gate_root_message,
                        R.string.framework_gate_retry,
                    )
                }
            }
        }.start()
    }

    private fun showFrameworkGateDialog(titleRes: Int, messageRes: Int, positiveRes: Int) {
        AlertDialog.Builder(this)
            .setTitle(titleRes)
            .setMessage(messageRes)
            .setCancelable(false)
            .setPositiveButton(positiveRes) { _, _ -> verifyRootThenSetup() }
            .setNegativeButton(R.string.framework_gate_exit) { _, _ -> finish() }
            .show()
    }

    private fun setupContent() {
        val initialPage = pageStack.lastOrNull() ?: allowedPage(intent.getStringExtra(EXTRA_PAGE) ?: PAGE_ROOT)
        if (pageStack.isEmpty()) {
            pageStack.addLast(initialPage)
        }

        val toolbar = createToolbar(initialPage)
        contentContainer = FrameLayout(this)

        val factory = buildFactory(initialPage)
        currentFactory = factory
        val scrollView = factory.createScrollView()
        contentContainer.addView(
            scrollView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        val contentRoot = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.page_background))
            addView(toolbar)
            addView(
                contentContainer,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                ),
            )
        }

        val root = FrameLayout(this).apply {
            addView(
                contentRoot,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
            createAccountWatermark()?.let { watermark ->
                addView(
                    watermark,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
            }
        }

        setContentView(root)
        applyWindowInsets(contentRoot, toolbar, scrollView)
        restorePageScrollPosition(initialPage, scrollView)
        updateBackCallback()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        saveCurrentScrollPosition()
        outState.putStringArrayList(KEY_PAGE_STACK, ArrayList(pageStack))
        outState.putBundle(KEY_PAGE_SCROLL_POSITIONS, Bundle().apply {
            pageScrollPositions.forEach { (page, scrollY) -> putInt(page, scrollY) }
        })
    }

    override fun onDestroy() {
        unregisterBackCallback()
        clearSettingsSearchHighlight()
        currentFactory?.destroy()
        currentFactory = null
        super.onDestroy()
    }

    private fun importHookHealthFromIntent(intent: Intent?) {
        val raw = intent?.getStringExtra(HookHealthTracker.EXTRA_HOOK_HEALTH_JSON) ?: return
        HookHealthTracker.importJson(raw)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        hostEntry = intent.hasExtra(RuntimeEnvironmentInfo.EXTRA_RUNTIME_VALUES)
        RuntimeEnvironmentInfo.applyRuntimeSnapshotFromIntent(intent, prefs)
        importHookHealthFromIntent(intent)
        LinkerGuard.triggerConflict(this)
        if (!::contentContainer.isInitialized) return
        val targetPage = allowedPage(intent.getStringExtra(EXTRA_PAGE) ?: PAGE_ROOT)
        if (targetPage == PAGE_ROOT) {
            pageStack.clear()
            pageStack.addLast(PAGE_ROOT)
            switchContent(PAGE_ROOT)
        } else {
            navigateTo(targetPage)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return

        when (requestCode) {
            REQUEST_EXPORT_CONFIG -> data?.data?.let(::doExport)
            REQUEST_IMPORT_CONFIG -> data?.data?.let(::loadImportArchive)
            REQUEST_IMPORT_CUSTOM_SKIN -> data?.data?.let(::loadCustomSkinFile)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
            if (pageStack.size > 1) {
                navigateBack()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (pageStack.size > 1) {
            navigateBack()
        } else {
            finish()
        }
    }

    // ── In-activity Navigation ────────────────────────────────────────────────

    private fun allowedPage(page: String): String =
        if (hostEntry || page in STANDALONE_PAGES) page else PAGE_ROOT

    private fun navigateTo(page: String) {
        if (!hostEntry && page !in STANDALONE_PAGES) return
        if (pageStack.lastOrNull() == page) return
        pageStack.addLast(page)
        switchContent(page)
    }

    private fun navigateBack() {
        if (pageStack.size <= 1) { finish(); return }
        pageStack.removeLast()
        switchContent(pageStack.last())
    }

    private fun updateBackCallback() {
        val shouldIntercept = pageStack.size > 1
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (shouldIntercept && !isBackCallbackRegistered) {
                val callback = backInvokedCallback ?: OnBackInvokedCallback { navigateBack() }.also {
                    backInvokedCallback = it
                }
                onBackInvokedDispatcher.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    callback,
                )
                isBackCallbackRegistered = true
            } else if (!shouldIntercept && isBackCallbackRegistered) {
                unregisterBackCallback()
            }
        }
    }

    private fun unregisterBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && isBackCallbackRegistered) {
            backInvokedCallback?.let { onBackInvokedDispatcher.unregisterOnBackInvokedCallback(it) }
            isBackCallbackRegistered = false
        }
    }

    private fun switchContent(page: String) {
        saveCurrentScrollPosition()
        clearSettingsSearchHighlight()
        currentFactory?.destroy()
        currentFactory = null
        contentContainer.removeAllViews()
        toolbarTitleView.text = toolbarTitle(page)
        backButtonView.visibility = if (pageStack.size > 1) View.VISIBLE else View.GONE
        updateBackCallback()

        val factory = buildFactory(page)
        currentFactory = factory
        val scrollView = factory.createScrollView()
        if (currentBottomInset > 0) {
            scrollView.setPadding(
                scrollView.paddingLeft,
                scrollView.paddingTop,
                scrollView.paddingRight,
                scrollView.paddingBottom + currentBottomInset,
            )
        }
        contentContainer.addView(
            scrollView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        restorePageScrollPosition(page, scrollView)
    }

    private fun saveCurrentScrollPosition() {
        val page = currentPage ?: return
        if (!::contentContainer.isInitialized) return
        val scrollView = contentContainer.getChildAt(0) as? ScrollView ?: return
        pageScrollPositions[page] = scrollView.scrollY
    }

    private fun restorePageScrollPosition(page: String, scrollView: ScrollView) {
        currentPage = page
        val scrollY = pageScrollPositions[page] ?: 0
        // ScrollView clamps its offset during layout, so restore once the content is measured.
        scrollView.viewTreeObserver.addOnGlobalLayoutListener(object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                scrollView.viewTreeObserver.removeOnGlobalLayoutListener(this)
                if (contentContainer.getChildAt(0) !== scrollView) return
                scrollView.scrollTo(0, scrollY)
                revealPendingSearchTarget()
            }
        })
    }

    private fun buildFactory(page: String): SettingsContentFactory =
        SettingsContentFactory(
            context = this,
            prefs = prefs,
            page = page,
            hostEntry = hostEntry,
            openPage = { targetPage -> navigateTo(targetPage) },
            onExportClick = { launchExportConfig() },
            onImportClick = { launchImportConfig() },
            onCustomSkinImportClick = { launchCustomSkinImport() },
            onOpenEnabledSettings = { showSettingsSearchDialog(initialEnabledOnly = true) },
        )

    // ── File Picking / Import / Export ────────────────────────────────────────

    private fun launchExportConfig() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/zip"
            putExtra(Intent.EXTRA_TITLE, buildExportFileName())
        }
        runCatching {
            startActivityForResult(intent, REQUEST_EXPORT_CONFIG)
        }.onFailure { throwable ->
            Toast.makeText(
                this,
                getString(R.string.config_export_failed, throwable.message ?: "無法開啟檔案選擇器"),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun launchImportConfig() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf(
                    "application/zip",
                    "application/x-zip-compressed",
                    "application/octet-stream",
                ),
            )
        }
        runCatching {
            startActivityForResult(intent, REQUEST_IMPORT_CONFIG)
        }.onFailure { throwable ->
            Toast.makeText(
                this,
                getString(R.string.config_import_failed, throwable.message ?: "無法開啟檔案選擇器"),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun launchCustomSkinImport() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(
                Intent.EXTRA_MIME_TYPES,
                arrayOf("application/json", "application/zip", "application/x-zip-compressed", "application/octet-stream"),
            )
        }
        startActivityForResult(intent, REQUEST_IMPORT_CUSTOM_SKIN)
    }

    private fun loadCustomSkinFile(uri: Uri) {
        val result = runCatching {
            contentResolver.openInputStream(uri)?.use { CustomSkinConfigPorter.read(it.readBytes()) }
                ?: CustomSkinConfigPorter.Result.Failure("无法读取文件")
        }.getOrElse { CustomSkinConfigPorter.Result.Failure(it.message ?: "无法读取文件") }
        when (result) {
            is CustomSkinConfigPorter.Result.Success -> {
                prefs.edit()
                    .putString(ModuleSettings.KEY_CUSTOM_SKIN_JSON, result.json)
                    .putBoolean(ModuleSettings.KEY_CUSTOM_SKIN_ENABLED, true)
                    .apply()
                Toast.makeText(this, R.string.custom_skin_config_imported, Toast.LENGTH_SHORT).show()
                recreate()
            }
            is CustomSkinConfigPorter.Result.Failure -> Toast.makeText(this, result.reason, Toast.LENGTH_LONG).show()
        }
    }

    private fun doExport(uri: Uri) {
        val packageInfo = ConfigPorter.exportToZip(this, prefs)
        runCatching {
            contentResolver.openOutputStream(uri, "w")?.use { output ->
                output.write(packageInfo.bytes)
                output.flush()
            } ?: throw IOException("無法開啟匯出檔案")
        }.onSuccess {
            Toast.makeText(
                this,
                getString(
                    R.string.config_export_success,
                    packageInfo.switchCount,
                    packageInfo.manualCount,
                ),
                Toast.LENGTH_SHORT,
            ).show()
        }.onFailure { throwable ->
            Toast.makeText(
                this,
                getString(R.string.config_export_failed, throwable.message ?: "未知錯誤"),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun loadImportArchive(uri: Uri) {
        runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                input.readBytes()
            } ?: throw IOException("無法讀取匯入檔案")
        }.onSuccess { bytes ->
            pendingImportArchive = bytes
            showImportConfirmDialog()
        }.onFailure { throwable ->
            Toast.makeText(
                this,
                getString(R.string.config_import_failed, throwable.message ?: "未知錯誤"),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun showImportConfirmDialog() {
        val archive = pendingImportArchive ?: return
        AlertDialog.Builder(this)
            .setTitle(R.string.config_import_confirm_title)
            .setMessage(R.string.config_import_confirm_message)
            .setNegativeButton(R.string.dialog_cancel) { _, _ ->
                pendingImportArchive = null
            }
            .setPositiveButton(R.string.skip_mode_confirm) { _, _ ->
                performImport(archive)
            }
            .setOnCancelListener {
                pendingImportArchive = null
            }
            .show()
    }

    private fun performImport(archive: ByteArray) {
        pendingImportArchive = null
        when (val result = ConfigPorter.importFromZip(archive, prefs)) {
            is ConfigPorter.ImportResult.Success -> {
                Toast.makeText(
                    this,
                    getString(
                        R.string.config_import_success,
                        result.switchCount,
                        result.manualCount,
                        result.skippedCount,
                    ),
                    Toast.LENGTH_SHORT,
                ).show()
                recreate()
            }

            is ConfigPorter.ImportResult.Failure -> {
                Toast.makeText(
                    this,
                    getString(R.string.config_import_failed, result.reason),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    private fun buildExportFileName(): String {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        return "bbzq_config_$timestamp.zip"
    }

    // ── Toolbar ───────────────────────────────────────────────────────────────

    private fun toolbarRipple(rippleBaseColor: Int): RippleDrawable {
        val rippleColor = Color.argb(
            0x2C,
            Color.red(rippleBaseColor),
            Color.green(rippleBaseColor),
            Color.blue(rippleBaseColor),
        )
        val mask = GradientDrawable().apply {
            cornerRadius = dp(8).toFloat()
            setColor(Color.WHITE)
        }
        return RippleDrawable(ColorStateList.valueOf(rippleColor), null, mask)
    }

    private fun createToolbar(page: String): LinearLayout {
        val titleColor = getColor(R.color.title_text)
        val accentColor = getColor(R.color.accent_pink)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(getColor(R.color.toolbar_background))
            setPadding(dp(16), dp(14), dp(16), dp(14))
            elevation = dp(2).toFloat()

            addView(TextView(this@SettingsActivity).apply {
                text = "←"
                textSize = 22f
                setTextColor(titleColor)
                isClickable = true
                isFocusable = true
                background = toolbarRipple(titleColor)
                setPadding(dp(4), dp(2), dp(10), dp(2))
                visibility = if (pageStack.size > 1) View.VISIBLE else View.GONE
                setOnClickListener { navigateBack() }
                backButtonView = this
            })

            addView(TextView(this@SettingsActivity).apply {
                text = toolbarTitle(page)
                textSize = 20f
                setTextColor(titleColor)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                toolbarTitleView = this
            })

            addView(ImageView(this@SettingsActivity).apply {
                setImageResource(R.drawable.ic_search)
                contentDescription = getString(R.string.settings_search_description)
                isClickable = true
                isFocusable = true
                background = toolbarRipple(titleColor)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                visibility = if (hostEntry) View.VISIBLE else View.GONE
                setOnClickListener { showSettingsSearchDialog() }
            })

            addView(TextView(this@SettingsActivity).apply {
                text = getString(R.string.toolbar_save_and_restart)
                visibility = if (hostEntry) View.VISIBLE else View.GONE
                textSize = 15f
                setTextColor(accentColor)
                isClickable = true
                isFocusable = true
                background = toolbarRipple(accentColor)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener {
                    RootUtils.showRestartBilibiliDialog(this@SettingsActivity, prefs)
                }
            })

            addView(TextView(this@SettingsActivity).apply {
                text = getString(R.string.settings_done)
                textSize = 15f
                setTextColor(accentColor)
                isClickable = true
                isFocusable = true
                background = toolbarRipple(accentColor)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener { finish() }
            })
        }
    }

    private fun toolbarTitle(page: String): String = when (page) {
        PAGE_SKIP_VIDEO_AD_SWITCH -> getString(R.string.about_skip_video_ad_switch_title)
        PAGE_SKIP_VIDEO_AD_CATEGORY -> getString(R.string.about_skip_video_ad_category_title)
        PAGE_HIDDEN_FEATURES -> getString(R.string.about_hidden_features_title)
        PAGE_UPDATE -> getString(R.string.about_update_title)
        PAGE_CONFIG_BACKUP -> getString(R.string.about_config_backup_title)
        PAGE_SEA_BANGUMI_UNLOCK -> getString(R.string.sea_bangumi_unlock_title)
        PAGE_ABOUT -> getString(R.string.about_page_title)
        else -> SettingsCategory.forPage(page)?.let { getString(it.titleRes) }
            ?: getString(R.string.settings_title)
    }

    private fun showSettingsSearchDialog(initialEnabledOnly: Boolean = false) {
        SettingsSearchDialog.show(
            activity = this,
            targets = globalSearchFactory().collectSearchTargets(),
            initialEnabledOnly = initialEnabledOnly,
            onPick = ::revealSearchTarget,
        )
    }

    // 分类页只收录自己的设置项，搜索需要覆盖全部页面，所以统一由首页工厂建立索引。
    private fun globalSearchFactory(): SettingsContentFactory =
        currentFactory?.takeIf { pageStack.lastOrNull() == PAGE_ROOT } ?: buildFactory(PAGE_ROOT)

    private fun revealSearchTarget(target: SettingsSearchTarget) {
        if (target.page != pageStack.lastOrNull()) {
            pendingSearchRevealKey = target.item.key
            openSearchTargetPage(target.page)
            return
        }
        val view = currentFactory?.findSearchTarget(target.item.key)?.view ?: target.view ?: return
        scrollAndHighlightSearchTarget(view)
    }

    private fun openSearchTargetPage(page: String) {
        if (pageStack.lastOrNull() == page) {
            revealPendingSearchTarget()
            return
        }
        pageStack.clear()
        pageStack.addLast(PAGE_ROOT)
        if (page != PAGE_ROOT) pageStack.addLast(page)
        switchContent(page)
    }

    private fun revealPendingSearchTarget() {
        val key = pendingSearchRevealKey ?: return
        val target = currentFactory?.findSearchTarget(key) ?: return
        pendingSearchRevealKey = null
        val view = target.view ?: return
        scrollAndHighlightSearchTarget(view)
    }

    private fun scrollAndHighlightSearchTarget(targetView: View) {
        val scrollView = contentContainer.getChildAt(0) as? ScrollView ?: return
        scrollView.post {
            if (isFinishing || isDestroyed || targetView.parent == null) return@post
            val rect = Rect()
            targetView.getDrawingRect(rect)
            scrollView.offsetDescendantRectToMyCoords(targetView, rect)
            val topPadding = (28 * resources.displayMetrics.density).toInt()
            scrollView.smoothScrollTo(0, (rect.top - topPadding).coerceAtLeast(0))
            scheduleSettingsSearchHighlight(targetView)
        }
    }

    private fun clearSettingsSearchHighlight() {
        val highlightView = searchHighlightView
        val highlightDrawable = searchHighlightDrawable
        val highlightAnimator = searchHighlightAnimator
        val highlightRunnable = searchHighlightRunnable
        searchHighlightView = null
        searchHighlightDrawable = null
        searchHighlightAnimator = null
        searchHighlightRunnable = null
        if (highlightRunnable != null) highlightView?.removeCallbacks(highlightRunnable)
        highlightAnimator?.cancel()
        if (highlightDrawable != null) highlightView?.overlay?.remove(highlightDrawable)
    }

    private fun scheduleSettingsSearchHighlight(targetView: View) {
        clearSettingsSearchHighlight()
        searchHighlightView = targetView
        val highlightRunnable = object : Runnable {
            override fun run() {
                if (searchHighlightRunnable !== this) return
                searchHighlightRunnable = null
                if (isFinishing || isDestroyed || !targetView.isAttachedToWindow ||
                    targetView.width <= 0 || targetView.height <= 0
                ) {
                    clearSettingsSearchHighlight()
                    return
                }
                val density = resources.displayMetrics.density
                val accent = getColor(R.color.accent_pink)
                val highlightDrawable = GradientDrawable().apply {
                    cornerRadius = 12f * density
                    setColor(Color.argb(0x42, Color.red(accent), Color.green(accent), Color.blue(accent)))
                    setStroke(
                        (2f * density).toInt().coerceAtLeast(1),
                        Color.argb(0xD0, Color.red(accent), Color.green(accent), Color.blue(accent)),
                    )
                    bounds = Rect(0, 0, targetView.width, targetView.height)
                    alpha = 0
                }
                targetView.overlay.add(highlightDrawable)
                searchHighlightDrawable = highlightDrawable
                val highlightAnimator = ValueAnimator.ofFloat(0f, 1f, 0f).apply {
                    duration = SETTINGS_SEARCH_HIGHLIGHT_DURATION_MS
                    addUpdateListener { animator ->
                        highlightDrawable.alpha = (255f * (animator.animatedValue as Float)).toInt()
                    }
                    addListener(object : AnimatorListenerAdapter() {
                        private fun finish(animation: Animator) {
                            targetView.overlay.remove(highlightDrawable)
                            if (searchHighlightAnimator === animation) {
                                searchHighlightAnimator = null
                                searchHighlightDrawable = null
                                searchHighlightView = null
                            }
                        }

                        override fun onAnimationEnd(animation: Animator) = finish(animation)
                        override fun onAnimationCancel(animation: Animator) = finish(animation)
                    })
                }
                searchHighlightAnimator = highlightAnimator
                highlightAnimator.start()
            }
        }
        searchHighlightRunnable = highlightRunnable
        targetView.postDelayed(highlightRunnable, SETTINGS_SEARCH_HIGHLIGHT_DELAY_MS)
    }

    // ── Watermark ─────────────────────────────────────────────────────────────

    private fun createAccountWatermark(): AccountWatermarkView? {
        val uid = prefs.getString(ModuleSettings.KEY_HOST_ACCOUNT_UID, "").orEmpty()
        val userName = prefs.getString(ModuleSettings.KEY_HOST_ACCOUNT_NAME, "").orEmpty()
        val text = listOfNotNull(
            userName.takeIf { it.isNotBlank() },
            uid.takeIf { it.isNotBlank() }?.let { "UID $it" },
        ).joinToString(" · ")
        return text.takeIf { it.isNotBlank() }?.let { AccountWatermarkView(this, it) }
    }

    // ── Window Insets ─────────────────────────────────────────────────────────

    private fun applyWindowInsets(
        root: LinearLayout,
        toolbar: LinearLayout,
        initialContent: ScrollView,
    ) {
        val toolbarLeft = toolbar.paddingLeft
        toolbarBaseTop = toolbar.paddingTop
        val toolbarRight = toolbar.paddingRight
        val toolbarBottom = toolbar.paddingBottom
        val contentLeft = initialContent.paddingLeft
        val contentTop = initialContent.paddingTop
        val contentRight = initialContent.paddingRight
        val contentBottom = initialContent.paddingBottom

        root.setOnApplyWindowInsetsListener { _, insets ->
            val safeInsetTop: Int
            val safeInsetBottom: Int
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val safeInsets =
                    insets.getInsets(
                        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
                    )
                safeInsetTop = safeInsets.top
                safeInsetBottom = safeInsets.bottom
            } else {
                val cutout = insets.displayCutout
                @Suppress("DEPRECATION")
                safeInsetTop =
                    maxOf(insets.systemWindowInsetTop, cutout?.safeInsetTop ?: 0)
                @Suppress("DEPRECATION")
                safeInsetBottom =
                    maxOf(insets.systemWindowInsetBottom, cutout?.safeInsetBottom ?: 0)
            }
            toolbar.setPadding(
                toolbarLeft,
                toolbarBaseTop + safeInsetTop,
                toolbarRight,
                toolbarBottom,
            )
            // Track bottom inset so future page switches apply it to new ScrollViews
            currentBottomInset = safeInsetBottom
            // Apply to whichever ScrollView is currently shown
            val activeScroll = contentContainer.getChildAt(0) as? ScrollView
            activeScroll?.setPadding(
                contentLeft,
                contentTop,
                contentRight,
                contentBottom + safeInsetBottom,
            )
            insets
        }
        root.requestApplyInsets()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val KEY_PAGE_STACK = "bbzq_page_stack"
        private const val KEY_PAGE_SCROLL_POSITIONS = "bbzq_page_scroll_positions"
        const val EXTRA_PAGE = "settings_page"
        const val PAGE_ROOT = "root"
        const val PAGE_SKIP_VIDEO_AD_SWITCH = "skip_video_ad_switch"
        const val PAGE_SKIP_VIDEO_AD_CATEGORY = "skip_video_ad_category"
        const val PAGE_HIDDEN_FEATURES = "hidden_features"
        const val PAGE_UPDATE = "update"
        const val PAGE_CONFIG_BACKUP = "config_backup"
        const val PAGE_SEA_BANGUMI_UNLOCK = "sea_bangumi_unlock"
        const val PAGE_ABOUT = "about"
        private val STANDALONE_PAGES = setOf(PAGE_ROOT, PAGE_UPDATE, PAGE_ABOUT)
        const val PAGE_CATEGORY_APPEARANCE = "category_appearance"
        const val PAGE_CATEGORY_SHARE = "category_share"
        const val PAGE_CATEGORY_STARTUP = "category_startup"
        const val PAGE_CATEGORY_NETWORK = "category_network"
        const val PAGE_CATEGORY_HOME = "category_home"
        const val PAGE_CATEGORY_SEARCH = "category_search"
        const val PAGE_CATEGORY_PLAYBACK = "category_playback"
        const val PAGE_CATEGORY_STORY = "category_story"
        const val PAGE_CATEGORY_LIVE = "category_live"
        const val PAGE_CATEGORY_COMMENT = "category_comment"
        const val PAGE_CATEGORY_DYNAMIC = "category_dynamic"
        const val PAGE_CATEGORY_MINE = "category_mine"
        private const val REQUEST_EXPORT_CONFIG = 0x5001
        private const val REQUEST_IMPORT_CONFIG = 0x5002
        private const val REQUEST_IMPORT_CUSTOM_SKIN = 0x5003
        private const val SETTINGS_SEARCH_HIGHLIGHT_DELAY_MS = 240L
        private const val SETTINGS_SEARCH_HIGHLIGHT_DURATION_MS = 560L
    }
}
