package io.github.bbzq.feats.hook.home

import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.bbzq.ModuleSettings
import io.github.bbzq.feats.BaseRoamingHook
import io.github.bbzq.feats.BbzqExecutors
import io.github.bbzq.feats.RoamingEnv
import io.github.bbzq.feats.allFields
import io.github.bbzq.feats.allMethods
import io.github.bbzq.feats.hookAfter
import io.github.bbzq.feats.hookBefore
import java.util.Collections
import java.util.WeakHashMap
import org.json.JSONObject

class BottomBarHook(env: RoamingEnv) : BaseRoamingHook(env) {
    private var cachedBottomEntriesLoaded = false
    private var cacheReaderFailureLogged = false
    private var unmatchedHiddenLogged = false
    private val attachedContainerListeners =
        Collections.synchronizedMap(WeakHashMap<ViewGroup, View.OnLayoutChangeListener>())
    private val attachedBgListeners =
        Collections.synchronizedMap(WeakHashMap<ImageView, View.OnLayoutChangeListener>())
    private val attachedHostListeners =
        Collections.synchronizedMap(WeakHashMap<ViewGroup, View.OnLayoutChangeListener>())
    private val adjustingBg = ThreadLocal<Boolean>()
    private val cacheExecutor by lazy { BbzqExecutors.newSingleDaemonExecutor("BBZQ-BottomCache") }

    override fun startHook() {
        ModuleSettings.refreshKnownBottomBarItemsCache(prefs)
        cacheExecutor.execute(::saveCachedBottomEntries)
        Handler(Looper.getMainLooper()).postDelayed(
            { cacheExecutor.execute(::saveCachedBottomEntries) },
            HOME_TAB_CACHE_READ_DELAY_MS,
        )
        val symbols = env.symbols?.bottomBar?.restore(classLoader)
        val tabHostSetTabsMethods = symbols?.tabHostSetTabsMethods.orEmpty()
        val tabHostGetTabsMethods = symbols?.tabHostGetTabsMethods.orEmpty()
        val baseOnViewCreatedMethods = symbols?.baseOnViewCreatedMethods.orEmpty()

        tabHostSetTabsMethods.forEach { method ->
            env.hookBefore(method) { param ->
                runCatching {
                    val tabs = param.args.getOrNull(0) as? List<*> ?: return@runCatching
                    dispatch(tabs)
                }.onFailure {
                    log("Bottom bar TabHost processor failed at ${method.declaringClass.name}.${method.name}", it)
                }
            }
            env.hookAfter(method) { param ->
                runCatching {
                    val tabs = param.args.getOrNull(0) as? List<*> ?: return@runCatching
                    val host = param.thisObject as? ViewGroup
                    hideTabs(host, tabs)
                    adjustTabBackground(host)
                }.onFailure {
                    log("Bottom bar TabHost post processor failed at ${method.declaringClass.name}.${method.name}", it)
                }
            }
        }

        val tabHostClass = tabHostSetTabsMethods.firstOrNull()?.declaringClass
            ?: tabHostGetTabsMethods.firstOrNull()?.declaringClass
        if (tabHostClass != null) {
            tabHostClass.allMethods()
                .filter { method ->
                    method.parameterCount == 2 &&
                        method.parameterTypes[1] == Boolean::class.javaPrimitiveType &&
                        method.returnType == Void.TYPE &&
                        method.parameterTypes[0].name.endsWith(".Garb")
                }
                .forEach { method ->
                    env.hookAfter(method) { param ->
                        runCatching {
                            adjustTabBackground(param.thisObject as? ViewGroup)
                        }.onFailure {
                            log("Bottom bar TabHost garb processor failed", it)
                        }
                    }
                }
        }

        baseOnViewCreatedMethods.forEach { method ->
            env.hookAfter(method) { param ->
                runCatching {
                    val fragment = param.thisObject ?: return@runCatching
                    saveCachedBottomEntries()
                    fragment.extractSourceBottomEntries()
                        .takeIf { it.isNotEmpty() }
                        ?.let { entries ->
                            saveKnownEntries(
                                entries,
                                preserveMissing = shouldPreserveMissing(entries.map(BottomBarEntry::id)),
                            )
                        }
                    val host = fragment.findTabHost(tabHostClass) as? ViewGroup ?: return@runCatching
                    val getTabs = tabHostGetTabsMethods.firstOrNull { it.declaringClass.isInstance(host) }
                        ?: return@runCatching
                    val tabs = getTabs.invoke(host) as? List<*> ?: return@runCatching
                    dispatch(tabs)
                    hideTabs(host, tabs)
                    adjustTabBackground(host)
                }.onFailure {
                    log("Bottom bar onViewCreated processor failed at ${method.declaringClass.name}.${method.name}", it)
                }
            }
        }

        val totalMethods = tabHostSetTabsMethods.size + baseOnViewCreatedMethods.size
        if (totalMethods == 0) {
            log("startHook: BottomBar, no hook point found")
        } else {
            log("startHook: BottomBar, methods=$totalMethods")
        }
    }

    private fun dispatch(tabs: List<*>) {
        saveCachedBottomEntries()
        val hiddenIds = ModuleSettings.getHiddenBottomBarItems(prefs)
        val knownItems = linkedSetOf<String>()
        val observedIds = linkedSetOf<String>()

        tabs.forEach { item ->
            val entry = item?.extractBottomEntry()
            if (entry == null) return@forEach
            observedIds += entry.id
            knownItems += encodeBottomItem(
                order = knownItems.size,
                id = entry.id,
                name = entry.name,
                uri = entry.uri,
            )
        }

        saveKnownItems(knownItems, preserveMissing = hiddenIds.any { it !in observedIds })
    }

    private fun hideTabs(host: Any?, tabs: List<*>) {
        val container = host?.findTabContainer(tabs.size) ?: return
        val enabled = ModuleSettings.isCustomBottomBarEnabled(prefs)
        val hiddenKeys = if (enabled) ModuleSettings.getHiddenBottomBarItems(prefs) else emptySet()
        val knownItems = ModuleSettings.getKnownBottomBarItems(prefs).mapNotNull(::decodeBottomItem)

        fun applyTabVisibilities() {
            tabs.forEachIndexed { index, item ->
                val entry = item?.extractBottomEntry() ?: return@forEachIndexed
                val child = container.getChildAt(index) ?: return@forEachIndexed
                val hidden = enabled && isEntryHidden(entry, hiddenKeys, knownItems)
                val targetVisibility = if (hidden) View.GONE else View.VISIBLE
                if (child.visibility != targetVisibility) {
                    child.visibility = targetVisibility
                }
                (child.layoutParams as? android.widget.LinearLayout.LayoutParams)?.let { lp ->
                    val targetWeight = if (hidden) 0f else 1f
                    if (lp.weight != targetWeight) {
                        lp.weight = targetWeight
                        if (hidden) lp.width = 0
                        child.layoutParams = lp
                    }
                }
                child.isClickable = !hidden
                child.isEnabled = !hidden
                child.alpha = if (hidden) 0f else 1f
            }
        }

        if (enabled && hiddenKeys.isNotEmpty() && !unmatchedHiddenLogged) {
            val entries = tabs.mapNotNull { it?.extractBottomEntry() }
            if (entries.isNotEmpty() && entries.none { isEntryHidden(it, hiddenKeys, knownItems) }) {
                unmatchedHiddenLogged = true
                log("Bottom bar hidden items matched no tab: hidden=$hiddenKeys tabs=${entries.joinToString { "${it.id}/${it.name}" }}")
            }
        }

        applyTabVisibilities()
        attachContainerLayoutListener(container, ::applyTabVisibilities)
    }

    private fun attachContainerLayoutListener(container: ViewGroup, onLayout: () -> Unit) {
        if (attachedContainerListeners.containsKey(container)) return
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            onLayout()
        }
        container.addOnLayoutChangeListener(listener)
        attachedContainerListeners[container] = listener
    }

    private fun adjustTabBackground(host: ViewGroup?) {
        if (host == null) return
        val imageView = host.findTabBackground() ?: return

        fun apply() {
            if (adjustingBg.get() == true) return
            val drawable = imageView.drawable ?: return
            val dw = drawable.intrinsicWidth.toFloat()
            val dh = drawable.intrinsicHeight.toFloat()
            if (dw <= 0f || dh <= 0f) return

            try {
                adjustingBg.set(true)
                val viewWidth = if (imageView.width > 0) imageView.width else host.width
                val effectiveWidth = if (viewWidth > 0) {
                    viewWidth.toFloat()
                } else {
                    host.context.resources.displayMetrics.widthPixels.toFloat()
                }
                val scale = effectiveWidth / dw
                val scaledHeight = (dh * scale).toInt()

                val hostHeight = host.height
                val targetHeight = if (hostHeight > 0) maxOf(hostHeight, scaledHeight) else scaledHeight

                var lpChanged = false
                val lp = imageView.layoutParams
                if (lp != null && lp.height != targetHeight && targetHeight > 0) {
                    lp.height = targetHeight
                    if (lp is FrameLayout.LayoutParams) {
                        lp.gravity = Gravity.BOTTOM
                    }
                    imageView.layoutParams = lp
                    lpChanged = true
                }

                val matrix = Matrix()
                matrix.setScale(scale, scale, 0f, 0f)
                val currentViewHeight = if (imageView.height > 0) imageView.height else targetHeight
                if (currentViewHeight > scaledHeight) {
                    matrix.postTranslate(0f, (currentViewHeight - scaledHeight).toFloat())
                }
                imageView.scaleType = ImageView.ScaleType.MATRIX
                imageView.imageMatrix = matrix

                host.clipChildren = false
                host.clipToPadding = false

                if (lpChanged) {
                    imageView.requestLayout()
                } else {
                    imageView.invalidate()
                }
            } finally {
                adjustingBg.set(false)
            }
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            apply()
        } else {
            imageView.post(::apply)
        }
        attachBgLayoutListener(imageView) { apply() }
        attachHostLayoutListener(host) { apply() }
    }

    private fun ViewGroup.findTabBackground(): ImageView? {
        val bgId = context.resources.getIdentifier("tab_background", "id", context.packageName)
        if (bgId != 0) {
            findViewById<ImageView>(bgId)?.let { return it }
        }
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child is ImageView) return child
        }
        return null
    }

    private fun attachBgLayoutListener(imageView: ImageView, onLayout: () -> Unit) {
        if (attachedBgListeners.containsKey(imageView)) return
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            onLayout()
        }
        imageView.addOnLayoutChangeListener(listener)
        attachedBgListeners[imageView] = listener
    }

    private fun attachHostLayoutListener(host: ViewGroup, onLayout: () -> Unit) {
        if (attachedHostListeners.containsKey(host)) return
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            onLayout()
        }
        host.addOnLayoutChangeListener(listener)
        attachedHostListeners[host] = listener
    }

    private fun isEntryHidden(
        entry: BottomBarEntry,
        hiddenKeys: Set<String>,
        knownItems: Collection<KnownBottomBarItem>,
    ): Boolean {
        if (hiddenKeys.isEmpty()) return false
        if (entry.id in hiddenKeys || entry.name in hiddenKeys || (entry.uri.isNotBlank() && entry.uri in hiddenKeys)) {
            return true
        }
        for (known in knownItems) {
            val matchesEntry = (entry.id.isNotBlank() && entry.id.equals(known.id, ignoreCase = true)) ||
                (entry.name.isNotBlank() && entry.name.equals(known.name, ignoreCase = true)) ||
                (entry.uri.isNotBlank() && entry.uri.equals(known.uri, ignoreCase = true))
            if (matchesEntry) {
                if (known.id in hiddenKeys || known.name in hiddenKeys || (known.uri.isNotBlank() && known.uri in hiddenKeys)) {
                    return true
                }
            }
        }
        return false
    }

    private fun Any.findTabContainer(tabCount: Int): ViewGroup? {
        if (this is ViewGroup) {
            val containerId = context.resources.getIdentifier("container", "id", context.packageName)
            if (containerId != 0) {
                findViewById<ViewGroup>(containerId)?.takeIf { it.childCount >= tabCount }?.let { return it }
            }
            if (childCount >= tabCount) {
                return this
            }
            findMatchingViewGroup(this, tabCount)?.let { return it }
        }
        return javaClass.allFields()
            .mapNotNull { field ->
                runCatching { field.get(this) as? ViewGroup }.getOrNull()
            }
            .firstOrNull { container -> container.childCount >= tabCount }
    }

    private fun findMatchingViewGroup(parent: ViewGroup, tabCount: Int): ViewGroup? {
        for (i in 0 until parent.childCount) {
            val child = parent.getChildAt(i)
            if (child is ViewGroup) {
                if (child.childCount >= tabCount) return child
                findMatchingViewGroup(child, tabCount)?.let { return it }
            }
        }
        return null
    }

    private fun saveCachedBottomEntries() {
        if (cachedBottomEntriesLoaded) return
        runCatching {
            val file = env.hostContext.filesDir.resolve(HOME_TAB_CACHE_FILE)
            if (!file.isFile) return
            val bottom = JSONObject(file.readText()).optJSONObject("data")?.optJSONArray("bottom") ?: return
            val entries = ArrayList<BottomBarEntry>(bottom.length())
            for (index in 0 until bottom.length()) {
                val item = bottom.optJSONObject(index) ?: continue
                val id = item.optString("id").trim()
                val name = item.optString("name").trim()
                val uri = item.optString("uri").trim()
                if (id.isNotBlank() && name.isNotBlank()) {
                    entries += BottomBarEntry(id, name, uri)
                }
            }
            if (entries.size >= MIN_BOTTOM_BAR_ITEMS) {
                // Tab ids are server-assigned; keep hidden ones that are no longer served so they still match by name.
                saveKnownEntries(entries, preserveMissing = shouldPreserveMissing(entries.map(BottomBarEntry::id)))
                cachedBottomEntriesLoaded = true
            }
        }.onFailure {
            if (!cacheReaderFailureLogged) {
                cacheReaderFailureLogged = true
                log("Bottom bar cache reader failed", it)
            }
        }
    }

    private fun Any.extractBottomEntry(): BottomBarEntry? {
        val fields = javaClass.allFields().toList()
        val strings = fields
            .mapNotNull { field ->
                runCatching { field.get(this) as? String }.getOrNull()?.trim()
            }
            .filter { it.isNotEmpty() }
            .distinct()

        // Tab items also carry icon URLs, so prefer an app scheme over http(s).
        val guessedUri = strings.firstOrNull { looksLikeUri(it) && !looksLikeHttpUrl(it) }
            ?: strings.firstOrNull(::looksLikeUri)
        val guessedName = strings.firstOrNull(::looksLikeDisplayName)
        val guessedId = strings.firstOrNull { it != guessedUri && it != guessedName && looksLikeAsciiId(it) }
            ?: strings.firstOrNull { it != guessedUri && it != guessedName && looksLikeBottomBarId(it) }
            ?: strings.firstOrNull { it != guessedUri && it != guessedName }

        val intId = fields.firstNotNullOfOrNull { field ->
            if (field.name.equals("id", ignoreCase = true) || field.name.equals("mId", ignoreCase = true)) {
                runCatching { field.get(this) }.getOrNull()?.toString()?.takeIf { it.isNotBlank() && it != "0" && it != "-1" }
            } else null
        }

        if (guessedId == null && guessedName == null && guessedUri == null && intId == null) return null
        val resolvedId = guessedId ?: intId ?: guessedName ?: guessedUri ?: return null
        val resolvedName = guessedName ?: guessedId ?: intId ?: return null
        return BottomBarEntry(resolvedId, resolvedName, guessedUri.orEmpty())
    }

    private fun Any.extractSourceBottomEntries(): List<BottomBarEntry> =
        javaClass.allFields()
            .mapNotNull { field ->
                runCatching { field.get(this) as? List<*> }.getOrNull()
            }
            .mapNotNull { list ->
                list.mapNotNull { item -> item?.extractBottomEntryDeep() }
                    .takeIf { entries ->
                        entries.size == list.size &&
                            entries.size >= MIN_BOTTOM_BAR_ITEMS &&
                            entries.all { it.uri.isNotBlank() }
                    }
            }
            .maxByOrNull { it.size }
            .orEmpty()

    private fun Any.extractBottomEntryDeep(): BottomBarEntry? =
        extractBottomEntry()
            ?: javaClass.allFields()
                .mapNotNull { field ->
                    runCatching { field.get(this) }.getOrNull()
                }
                .firstNotNullOfOrNull { value ->
                    value.takeUnless { it === this || it is Collection<*> || it.javaClass.isArray }
                        ?.extractBottomEntry()
                }

    private fun Any.findTabHost(tabHostClass: Class<*>?): Any? {
        if (tabHostClass == null) return null
        if (tabHostClass.isInstance(this)) return this
        val fieldHost = javaClass.allFields()
            .firstNotNullOfOrNull { field ->
                runCatching { field.get(this) }
                    .getOrNull()
                    ?.takeIf(tabHostClass::isInstance)
            }
        if (fieldHost != null) return fieldHost
        val view = runCatching {
            javaClass.getMethod("getView").invoke(this) as? ViewGroup
        }.getOrNull()
        if (view != null) {
            if (tabHostClass.isInstance(view)) return view
            return findTabHostInViewTree(view, tabHostClass)
        }
        return null
    }

    private fun findTabHostInViewTree(viewGroup: ViewGroup, tabHostClass: Class<*>): View? {
        for (i in 0 until viewGroup.childCount) {
            val child = viewGroup.getChildAt(i)
            if (tabHostClass.isInstance(child)) return child
            if (child is ViewGroup) {
                findTabHostInViewTree(child, tabHostClass)?.let { return it }
            }
        }
        return null
    }

    private fun looksLikeUri(value: String): Boolean =
        "://" in value || value.startsWith("bilibili://", ignoreCase = true) ||
            value.startsWith("activity://", ignoreCase = true) ||
            value.startsWith("http://", ignoreCase = true) ||
            value.startsWith("https://", ignoreCase = true)

    private fun looksLikeHttpUrl(value: String): Boolean =
        value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)

    private fun looksLikeDisplayName(value: String): Boolean {
        if (looksLikeUri(value)) return false
        if (value.length < 2) return false
        return value.any { it.isLetter() || it.code in 0x4E00..0x9FFF }
    }

    private fun looksLikeBottomBarId(value: String): Boolean {
        if (looksLikeUri(value)) return false
        if (value.length !in 1..48) return false
        if (value.any(Char::isWhitespace)) return false
        return value.any { it.isLetterOrDigit() || it == '_' || it == '-' }
    }

    private fun looksLikeAsciiId(value: String): Boolean {
        if (!looksLikeBottomBarId(value)) return false
        return value.all { it.code in 0x21..0x7E }
    }

    private fun saveKnownEntries(entries: Collection<BottomBarEntry>, preserveMissing: Boolean) {
        val items = entries.mapIndexedTo(linkedSetOf()) { index, entry ->
            encodeBottomItem(
                order = index,
                id = entry.id,
                name = entry.name,
                uri = entry.uri,
            )
        }
        saveKnownItems(items, preserveMissing)
    }

    private fun shouldPreserveMissing(observedIds: Collection<String>): Boolean {
        val observed = observedIds.toSet()
        return ModuleSettings.getHiddenBottomBarItems(prefs).any { it !in observed }
    }

    private fun saveKnownItems(items: Set<String>, preserveMissing: Boolean) {
        if (items.isEmpty()) return
        val oldItems = ModuleSettings.getKnownBottomBarItems(prefs)
        val updatedItems = if (preserveMissing) mergeKnownItems(oldItems, items) else normalizeKnownItems(items)
        if (oldItems == updatedItems) return
        ModuleSettings.cacheKnownBottomBarItems(updatedItems)
        prefs.edit()
            .putStringSet(ModuleSettings.KEY_KNOWN_BOTTOM_BAR_ITEMS, updatedItems.toMutableSet())
            .apply()
    }

    private fun mergeKnownItems(oldItems: Set<String>, observedItems: Set<String>): Set<String> {
        val merged = linkedMapOf<String, KnownBottomBarItem>()
        fun itemKey(item: KnownBottomBarItem) = item.name.ifBlank { item.uri.ifBlank { item.id } }
        oldItems.mapNotNull(::decodeBottomItem).forEach { item ->
            merged.putIfAbsent(itemKey(item), item)
        }
        observedItems.mapNotNull(::decodeBottomItem).forEach { item ->
            val key = itemKey(item)
            val oldItem = merged[key]
            merged[key] = item.copy(order = oldItem?.order ?: item.order)
        }
        return encodeKnownItems(merged.values)
    }

    private fun normalizeKnownItems(items: Set<String>): Set<String> =
        encodeKnownItems(items.mapNotNull(::decodeBottomItem))

    private fun encodeKnownItems(items: Collection<KnownBottomBarItem>): Set<String> =
        items.asSequence()
            .filter { it.id.isNotBlank() && it.name.isNotBlank() }
            .distinctBy { it.name.ifBlank { it.uri.ifBlank { it.id } } }
            .sortedWith(compareBy<KnownBottomBarItem> { it.order }.thenBy { it.name }.thenBy { it.id })
            .mapIndexed { index, item ->
                encodeBottomItem(
                    order = index,
                    id = item.id,
                    name = item.name,
                    uri = item.uri,
                )
            }
            .toMutableSet()

    private fun decodeBottomItem(raw: String): KnownBottomBarItem? {
        val parts = raw.split(ITEM_SEPARATOR, limit = 4)
        if (parts.size == 4) {
            val order = parts[0].toIntOrNull() ?: return null
            return KnownBottomBarItem(order, parts[1], parts[2], parts[3])
        }
        if (parts.size == 3) {
            return KnownBottomBarItem(Int.MAX_VALUE, parts[0], parts[1], parts[2])
        }
        return null
    }

    private fun encodeBottomItem(order: Int, id: String, name: String, uri: String): String =
        listOf(order.toString(), id, name, uri)
            .joinToString(ITEM_SEPARATOR) { it.sanitizeItemPart() }

    private fun String.sanitizeItemPart(): String =
        replace('\t', ' ')
            .replace('\n', ' ')
            .replace('\r', ' ')

    private data class BottomBarEntry(
        val id: String,
        val name: String,
        val uri: String,
    )

    private data class KnownBottomBarItem(
        val order: Int,
        val id: String,
        val name: String,
        val uri: String,
    )

    private companion object {
        private const val ITEM_SEPARATOR = "\t"
        private const val MIN_BOTTOM_BAR_ITEMS = 3
        private const val HOME_TAB_CACHE_FILE = "home_tab_v2.data"
        private const val HOME_TAB_CACHE_READ_DELAY_MS = 2_000L
    }
}
