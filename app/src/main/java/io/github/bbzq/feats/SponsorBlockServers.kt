package io.github.bbzq.feats

import android.content.Context
import android.content.SharedPreferences
import io.github.bbzq.BuildConfig
import io.github.bbzq.ModuleSettings
import io.github.bbzq.feats.SponsorBlockServerCatalog.CatalogRole
import io.github.bbzq.feats.SponsorBlockServerCatalog.NodeMode
import io.github.bbzq.feats.SponsorBlockServerCatalog.ParsedCatalog
import io.github.bbzq.feats.SponsorBlockServerCatalog.ServerNode
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToLong
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * 空降助手（BilibiliSponsorBlock）伺服器路由，行為對齊 `BilibiliSponsorBlock/plugin` 的 `ServerRouter`：
 *
 * - 節點清單自動由 `https://nkbe.top/bilisponsorblock/servers.v4.json` 匯入與背景同步（24 小時 TTL），
 *   支援於設定頁手動重新同步、匯入自訂源或指定優先主站。
 * - 讀取（Hash 片段查詢、使用者資訊）：維持黏性 `activeAddress`、指數退避（15m/1h/6h/24h 含 ±10% 抖動）、
 *   高優先節點漸進式恢復探測（間隔 5 分鐘，連續 2 次成功切回）、全熔斷輪詢探測、
 *   以及同前綴 Hash 併發去重與 JSON 完整性驗證（6 秒逾時快速容錯）。
 * - 寫入（提交、投票、改名、觀看回報）：依目錄 `mode`（排除 `read-only`）與 `/api/capabilities` 路由，
 *   優先送主站，其次 `read-write` / `upstream-first` 節點；遇到 `405 read_only_mirror` 自動標記並切換。
 */
object SponsorBlockServers {
    private const val REQUEST_ORIGIN = "BBZQ"
    private val USER_AGENT = "Mozilla/5.0 (Linux; Android; Xposed; NkBe) BBZQ/${BuildConfig.RELEASE_NAME}"
    private val BACKOFF_MS = longArrayOf(15 * 60_000L, 60 * 60_000L, 6 * 60 * 60_000L, 24 * 60 * 60_000L)
    private const val RECOVERY_PROBE_INTERVAL_MS = 5 * 60_000L
    private const val RECOVERY_SUCCESS_THRESHOLD = 2
    private const val HASH_REQUEST_TIMEOUT_MS = 6_000L
    private const val OTHER_REQUEST_TIMEOUT_MS = 15_000L
    private const val CAPABILITIES_TTL_MS = 6 * 60 * 60_000L
    private const val CATALOG_REFRESH_INTERVAL_MS = 24 * 60 * 60_000L
    private const val CATALOG_RETRY_AFTER_FAILURE_MS = 6 * 60 * 60_000L
    private const val HEALTH_CHECK_ENDPOINT = "/api/ready"
    private const val VIDEO_LABELS_BATCH_ENDPOINT = "/api/videoLabels/batch"
    private const val READ_ONLY_MIRROR = "read_only_mirror"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private const val LOCAL_PREFS_NAME = "bbzq_sponsor_block"
    private const val LOCAL_KEY_CATALOG_JSON = "server_catalog_json"
    private const val LOCAL_KEY_CATALOG_FETCHED_AT = "server_catalog_fetched_at"
    private const val LOCAL_KEY_CATALOG_FAILED_AT = "server_catalog_failed_at"
    private const val LOCAL_KEY_ROUTER_STATE = "server_router_state_v1"

    enum class Role { PRIMARY, MIRROR }

    enum class NodeHealthState {
        ACTIVE,
        AVAILABLE,
        RECOVERING,
        OPEN,
    }

    data class NodeStatus(
        val node: ServerNode,
        val active: Boolean,
        val state: NodeHealthState,
        val openUntil: Long,
        val recoverySuccesses: Int,
    )

    data class RouterStatus(
        val activeAddress: String,
        val sourceUrl: String,
        val updatedAt: String,
        val lastSyncAt: Long,
        val preferredPrimary: String,
        val nodes: List<NodeStatus>,
    )

    data class ProbeResult(
        val address: String,
        val available: Boolean,
        val httpCode: Int?,
        val latencyMs: Long,
        val message: String,
    )

    class WriteResponse(val address: String, val code: Int, val body: String) {
        val isSuccessful: Boolean get() = code in 200..299
    }

    internal data class NodeHealth(
        var openUntil: Long = 0L,
        var backoffLevel: Int = 0,
        var recoverySuccesses: Int = 0,
        var nextRecoveryProbeAt: Long = 0L,
        var lastFailureAt: Long = 0L,
    )

    private class Capabilities(val role: Role, val fetchedAt: Long)

    private class InFlightResult(
        val latch: CountDownLatch = CountDownLatch(1),
        @Volatile var result: Result<WriteResponse>? = null,
    )

    private val stateLock = Any()
    @Volatile
    private var catalog: ParsedCatalog = SponsorBlockServerCatalog.builtinFallbackCatalog()
    @Volatile
    private var configuredSourceUrl: String = SponsorBlockServerCatalog.COMMUNITY_SERVER_CONFIG_URL
    @Volatile
    private var preferredPrimary: String = ""
    @Volatile
    private var activeAddress: String = catalog.primary
    @Volatile
    private var lastUnavailableProbeAddress: String = ""
    @Volatile
    private var lastCatalogSyncAt: Long = 0L
    @Volatile
    private var lastCatalogFailureAt: Long = 0L
    @Volatile
    private var localPrefs: SharedPreferences? = null

    private val health = ConcurrentHashMap<String, NodeHealth>()
    private val capabilities = ConcurrentHashMap<String, Capabilities>()
    private val recoveryProbesInFlight = ConcurrentHashMap.newKeySet<String>()
    private val inFlightHashRequests = ConcurrentHashMap<String, InFlightResult>()
    private val backgroundCatalogRefreshRunning = AtomicBoolean(false)

    internal var clock: () -> Long = System::currentTimeMillis
    internal var randomSource: () -> Double = Math::random

    val ADDRESSES: List<String>
        get() = effectiveCatalog().addresses

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(OTHER_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .writeTimeout(OTHER_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    val hashHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(HASH_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(HASH_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .callTimeout(HASH_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .build()
    }

    fun requestBuilder(url: String, ignoreServerCache: Boolean = false): Request.Builder =
        Request.Builder()
            .url(url)
            .header("accept", "application/json")
            .header("origin", REQUEST_ORIGIN)
            .header("user-agent", USER_AGENT)
            .header("x-ext-version", BuildConfig.RELEASE_NAME)
            .apply {
                if (ignoreServerCache) {
                    header("X-SKIP-CACHE", "1")
                }
            }

    /**
     * 載入已儲存的 `nkbe.top` 節點目錄與路由健康狀態，並在快取過期時於背景自動同步。
     * 可於宿主進程（`SkipVideoAdHook`）與模組設定頁安全重複呼叫。
     */
    fun initialize(
        prefs: SharedPreferences?,
        context: Context?,
        log: ((String, Throwable?) -> Unit)? = null,
    ) {
        val local = context?.applicationContext?.let {
            runCatching { it.getSharedPreferences(LOCAL_PREFS_NAME, Context.MODE_PRIVATE) }.getOrNull()
        }
        if (local != null) {
            localPrefs = local
        }

        val sourceUrl = prefs?.let(ModuleSettings::getSponsorBlockServerSourceUrl)
            ?: SponsorBlockServerCatalog.COMMUNITY_SERVER_CONFIG_URL
        val primaryOverride = prefs?.let(ModuleSettings::getSponsorBlockPrimaryServer).orEmpty()

        val prefsCatalogJson = prefs?.let(ModuleSettings::getSponsorBlockServerCatalogJson).orEmpty()
        val prefsCatalogUpdatedAt = prefs?.let(ModuleSettings::getSponsorBlockServerCatalogUpdatedAt) ?: 0L
        val localCatalogJson = local?.getString(LOCAL_KEY_CATALOG_JSON, null).orEmpty()
        val localCatalogUpdatedAt = local?.getLong(LOCAL_KEY_CATALOG_FETCHED_AT, 0L) ?: 0L
        val localFailedAt = local?.getLong(LOCAL_KEY_CATALOG_FAILED_AT, 0L) ?: 0L

        val parsedFromPrefs = prefsCatalogJson.takeIf { it.isNotBlank() }
            ?.let { SponsorBlockServerCatalog.parseImportText(it, sourceUrl) }
        val parsedFromLocal = localCatalogJson.takeIf { it.isNotBlank() }
            ?.let { SponsorBlockServerCatalog.parseImportText(it, sourceUrl) }

        val chosenCatalog: ParsedCatalog
        val chosenSyncAt: Long
        when {
            parsedFromPrefs != null && (parsedFromLocal == null || prefsCatalogUpdatedAt >= localCatalogUpdatedAt) -> {
                chosenCatalog = parsedFromPrefs
                chosenSyncAt = prefsCatalogUpdatedAt
            }
            parsedFromLocal != null -> {
                chosenCatalog = parsedFromLocal
                chosenSyncAt = localCatalogUpdatedAt
            }
            else -> {
                chosenCatalog = SponsorBlockServerCatalog.builtinFallbackCatalog()
                chosenSyncAt = 0L
            }
        }

        synchronized(stateLock) {
            configuredSourceUrl = sourceUrl
            preferredPrimary = primaryOverride
            lastCatalogSyncAt = chosenSyncAt
            lastCatalogFailureAt = localFailedAt
            loadRouterStateLocked(local)
            applyCatalogLocked(chosenCatalog)
        }

        maybeRefreshCatalogInBackground(log)
    }

    /** 自遠端設定 URL（預設 `https://nkbe.top/bilisponsorblock/servers.v4.json`）拉取並匯入節點清單。 */
    fun refreshCatalogFromSource(
        sourceUrl: String = configuredSourceUrl,
        saveToPrefs: SharedPreferences? = null,
    ): Result<ParsedCatalog> {
        val normalizedSource = SponsorBlockServerCatalog.isServerConfigUrl(sourceUrl)
            ?: SponsorBlockServerCatalog.COMMUNITY_SERVER_CONFIG_URL
        val candidates = if (normalizedSource == SponsorBlockServerCatalog.COMMUNITY_SERVER_CONFIG_URL) {
            listOf(normalizedSource, SponsorBlockServerCatalog.LEGACY_SERVER_CONFIG_URL)
        } else {
            listOf(normalizedSource)
        }

        var lastError: Throwable = IOException("无法获取服务器列表")
        for (url in candidates) {
            val fetched = fetchCatalogUrl(url)
            if (fetched.isSuccess) {
                val parsed = fetched.getOrThrow()
                val now = clock()
                synchronized(stateLock) {
                    configuredSourceUrl = normalizedSource
                    lastCatalogSyncAt = now
                    lastCatalogFailureAt = 0L
                    applyCatalogLocked(parsed)
                    persistCatalogLocked(parsed, now, saveToPrefs)
                }
                return Result.success(effectiveCatalog())
            }
            lastError = fetched.exceptionOrNull() ?: lastError
        }

        val now = clock()
        synchronized(stateLock) {
            lastCatalogFailureAt = now
            localPrefs?.edit()?.putLong(LOCAL_KEY_CATALOG_FAILED_AT, now)?.apply()
        }
        return Result.failure(lastError)
    }

    /** 匯入使用者輸入的設定 URL、JSON 或純文字伺服器位址清單。 */
    fun importUserInput(raw: String, saveToPrefs: SharedPreferences? = null): Result<ParsedCatalog> {
        val configUrl = SponsorBlockServerCatalog.isServerConfigUrl(raw)
        if (configUrl != null) {
            saveToPrefs?.edit()?.putString(ModuleSettings.KEY_SPONSOR_BLOCK_SERVER_SOURCE_URL, configUrl)?.apply()
            return refreshCatalogFromSource(configUrl, saveToPrefs)
        }
        val parsed = SponsorBlockServerCatalog.parseImportText(raw, sourceUrl = "manual")
            ?: return Result.failure(IllegalArgumentException("invalid server config"))
        val now = clock()
        synchronized(stateLock) {
            lastCatalogSyncAt = now
            lastCatalogFailureAt = 0L
            applyCatalogLocked(parsed)
            persistCatalogLocked(parsed, now, saveToPrefs)
        }
        return Result.success(effectiveCatalog())
    }

    /** 更新使用者手動偏好的優先節點／鏡像源（空白表示依目錄自動選擇）。 */
    fun setPreferredPrimary(address: String?, saveToPrefs: SharedPreferences? = null) {
        val normalized = SponsorBlockServerCatalog.normalizeServerAddress(address).orEmpty()
        synchronized(stateLock) {
            preferredPrimary = normalized
            saveToPrefs?.edit()?.putString(ModuleSettings.KEY_SPONSOR_BLOCK_PRIMARY_SERVER, normalized)?.apply()
            applyCatalogLocked(catalog)
            activeAddress = if (normalized.isNotEmpty()) {
                normalized
            } else {
                val effective = effectiveCatalog()
                effective.addresses.firstOrNull { isHealthyLocked(it) } ?: effective.primary
            }
            persistRouterStateLocked()
        }
    }

    /** 清除所有節點退避與能力快取，並重新指定優先節點為活躍節點。 */
    fun resetHealth() {
        synchronized(stateLock) {
            health.clear()
            capabilities.clear()
            recoveryProbesInFlight.clear()
            lastUnavailableProbeAddress = ""
            activeAddress = effectiveCatalog().primary
            persistRouterStateLocked()
        }
    }

    /** 取得目前路由狀態供設定頁顯示。 */
    fun getRouterStatus(now: Long = clock()): RouterStatus {
        val currentCatalog = effectiveCatalog()
        val active = currentActiveAddress(currentCatalog)
        val statuses = currentCatalog.nodes.map { node ->
            val entry = health[node.url]
            val isActive = node.url == active
            val state = when {
                isActive -> NodeHealthState.ACTIVE
                entry != null && entry.openUntil > now -> NodeHealthState.OPEN
                entry != null && entry.backoffLevel > 0 -> NodeHealthState.RECOVERING
                else -> NodeHealthState.AVAILABLE
            }
            NodeStatus(
                node = node,
                active = isActive,
                state = state,
                openUntil = entry?.openUntil ?: 0L,
                recoverySuccesses = entry?.recoverySuccesses ?: 0,
            )
        }
        return RouterStatus(
            activeAddress = active,
            sourceUrl = configuredSourceUrl,
            updatedAt = currentCatalog.updatedAt,
            lastSyncAt = lastCatalogSyncAt,
            preferredPrimary = preferredPrimary,
            nodes = statuses,
        )
    }

    /** 探測單一節點的 `/api/ready` 可用性與延遲，並更新路由器健康狀態。 */
    fun probeNode(address: String): ProbeResult {
        val normalized = SponsorBlockServerCatalog.normalizeServerAddress(address)
            ?: return ProbeResult(address, false, null, 0L, "invalid url")
        val startedAt = System.nanoTime()
        return try {
            hashHttpClient.newCall(requestBuilder("$normalized$HEALTH_CHECK_ENDPOINT").get().build()).execute().use { resp ->
                val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
                if (resp.isSuccessful) {
                    markSuccess(normalized)
                    ProbeResult(normalized, true, resp.code, elapsedMs, "OK")
                } else {
                    markFailure(normalized, switchActiveNode = true)
                    ProbeResult(normalized, false, resp.code, elapsedMs, "HTTP ${resp.code}")
                }
            }
        } catch (error: IOException) {
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
            markFailure(normalized, switchActiveNode = true)
            ProbeResult(normalized, false, null, elapsedMs, error.message ?: error.javaClass.simpleName)
        }
    }

    /**
     * 讀取順序（對齊 `bsb-plugin` `ServerRouter.selectRequestNode`）：
     * 1. 若有高於目前活躍節點且到期需探測恢復的節點，置於首位嘗試（半開探測）；
     * 2. 目前活躍節點（若健康）優先，其餘健康節點依目錄順序接續；
     * 3. 全部熔斷時採輪詢順序，避免持續只打同一個故障節點。
     */
    fun readOrder(now: Long = clock()): List<String> =
        readOrderFor(ADDRESSES, now, reserveRecoveryProbe = false).addresses

    fun markSuccess(address: String, now: Long = clock()) {
        val normalized = SponsorBlockServerCatalog.normalizeServerAddress(address) ?: return
        var changed = false
        synchronized(stateLock) {
            val entry = health[normalized]
            if (entry != null && entry.backoffLevel > 0) {
                if (entry.recoverySuccesses > 0 && entry.nextRecoveryProbeAt > now) {
                    return
                }
                entry.openUntil = 0L
                entry.recoverySuccesses += 1
                if (entry.recoverySuccesses < RECOVERY_SUCCESS_THRESHOLD) {
                    entry.nextRecoveryProbeAt = now + RECOVERY_PROBE_INTERVAL_MS
                } else {
                    health.remove(normalized)
                    activeAddress = normalized
                }
                changed = true
            }
            if (changed) persistRouterStateLocked()
        }
    }

    fun markFailure(
        address: String,
        now: Long = clock(),
        switchActiveNode: Boolean = false,
    ) {
        val normalized = SponsorBlockServerCatalog.normalizeServerAddress(address) ?: return
        synchronized(stateLock) {
            val entry = health.getOrPut(normalized) { NodeHealth() }
            var changed = false
            if (entry.openUntil <= now) {
                val level = entry.backoffLevel.coerceAtMost(BACKOFF_MS.lastIndex)
                val jitter = 0.9 + randomSource().coerceIn(0.0, 1.0) * 0.2
                entry.openUntil = now + (BACKOFF_MS[level] * jitter).roundToLong()
                entry.backoffLevel = (level + 1).coerceAtMost(BACKOFF_MS.lastIndex)
                entry.recoverySuccesses = 0
                entry.nextRecoveryProbeAt = entry.openUntil
                entry.lastFailureAt = now
                changed = true
            }
            if (switchActiveNode && activeAddress == normalized) {
                val alternative = ADDRESSES.firstOrNull { it != normalized && isHealthyLocked(it) }
                if (alternative != null) {
                    activeAddress = alternative
                    changed = true
                }
            }
            if (changed) persistRouterStateLocked()
        }
    }

    /**
     * 執行 Hash 前綴片段查詢（`/api/skipSegments/{prefix}`）：
     * - 6 秒快速逾時，避免 IPv6-only 或受阻節點卡住播放；
     * - 同前綴併發去重（in-flight dedup）；
     * - 驗證 HTTP 200 回應必為合法 JSON 陣列，防止劫持頁或錯誤頁污染快取；
     * - HTTP 404 視為有效終止回應（對齊 `bsb-plugin`，不再逐一輪詢剩餘十多個鏡像）。
     */
    fun fetchHashSegments(
        hashPrefix: String,
        ignoreServerCache: Boolean = false,
    ): Result<WriteResponse> {
        val flightKey = "$hashPrefix|skipCache=$ignoreServerCache"
        if (!ignoreServerCache) {
            val existing = inFlightHashRequests[flightKey]
            if (existing != null) {
                existing.latch.await(OTHER_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                return existing.result ?: Result.failure(IOException("in-flight request aborted"))
            }
        }

        val flight = InFlightResult()
        val joined = if (!ignoreServerCache) inFlightHashRequests.putIfAbsent(flightKey, flight) else null
        if (joined != null) {
            joined.latch.await(OTHER_REQUEST_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            return joined.result ?: Result.failure(IOException("in-flight request aborted"))
        }

        val result = try {
            executeHashQuery(hashPrefix, ignoreServerCache)
        } finally {
            if (!ignoreServerCache) {
                inFlightHashRequests.remove(flightKey, flight)
            }
        }
        flight.result = result
        flight.latch.countDown()
        return result
    }

    private fun executeHashQuery(hashPrefix: String, ignoreServerCache: Boolean): Result<WriteResponse> {
        val now = clock()
        val addresses = ADDRESSES
        if (addresses.isEmpty()) return Result.failure(IOException("没有可用的空降助手服务器"))

        val plan = readOrderFor(addresses, now, reserveRecoveryProbe = true)
        var lastError: Throwable = IOException("无法连接任何空降助手服务器")
        try {
            for ((index, address) in plan.addresses.withIndex()) {
                val isProbe = index == 0 && plan.recoveryProbeAddress == address
                try {
                    val request = requestBuilder(
                        url = "$address/api/skipSegments/$hashPrefix",
                        ignoreServerCache = ignoreServerCache,
                    ).get().build()
                    val response = hashHttpClient.newCall(request).execute().use { it.toWriteResponse(address) }

                    val retryable = isRetryableHashResponse(response)
                    if (retryable) {
                        markFailure(address, switchActiveNode = false)
                        lastError = IOException("HTTP ${response.code}")
                        continue
                    }

                    if (isUsableHashResponse(response)) {
                        if (!isProbe && (index > 0 || address != activeAddress)) {
                            setActiveNode(address)
                        }
                        markSuccess(address)
                    } else if (isProbe) {
                        postponeRecoveryProbe(address)
                    }
                    return Result.success(response)
                } catch (error: IOException) {
                    markFailure(address, switchActiveNode = false)
                    lastError = error
                }
            }
        } finally {
            plan.recoveryProbeAddress?.let(recoveryProbesInFlight::remove)
        }
        return Result.failure(lastError)
    }

    /**
     * 批次查詢影片標籤（`POST /api/videoLabels/batch`，單次 1–100 個 BV 號）。
     * 採讀取路由與 6 秒快速逾時；若節點回傳 404/405/501（尚未支援此端點）會自動切換下一節點且不觸發熔斷。
     */
    fun fetchVideoLabelsBatch(
        requestBodyJson: String,
        ignoreServerCache: Boolean = false,
    ): Result<WriteResponse> {
        val now = clock()
        val addresses = ADDRESSES
        if (addresses.isEmpty()) return Result.failure(IOException("没有可用的空降助手服务器"))

        val body = requestBodyJson.toRequestBody(JSON_MEDIA_TYPE)
        val plan = readOrderFor(addresses, now, reserveRecoveryProbe = true)
        var lastError: Throwable = IOException("无法连接任何空降助手服务器")
        try {
            for ((index, address) in plan.addresses.withIndex()) {
                val isProbe = index == 0 && plan.recoveryProbeAddress == address
                try {
                    val request = requestBuilder(
                        url = "$address$VIDEO_LABELS_BATCH_ENDPOINT",
                        ignoreServerCache = ignoreServerCache,
                    ).post(body).build()
                    val response = hashHttpClient.newCall(request).execute().use { it.toWriteResponse(address) }

                    if (isUnsupportedBatchLabelsResponse(response)) {
                        lastError = IOException("HTTP ${response.code} (batch endpoint unsupported)")
                        continue
                    }
                    if (isRetryableBatchLabelsResponse(response)) {
                        markFailure(address, switchActiveNode = false)
                        lastError = IOException("HTTP ${response.code}")
                        continue
                    }
                    if (response.code == 200) {
                        if (!isProbe && (index > 0 || address != activeAddress)) {
                            setActiveNode(address)
                        }
                        markSuccess(address)
                    } else if (isProbe) {
                        postponeRecoveryProbe(address)
                    }
                    return Result.success(response)
                } catch (error: IOException) {
                    markFailure(address, switchActiveNode = false)
                    lastError = error
                }
            }
        } finally {
            plan.recoveryProbeAddress?.let(recoveryProbesInFlight::remove)
        }
        return Result.failure(lastError)
    }

    /**
     * 送出寫入請求。只有連線失敗或節點表明自己是唯讀鏡像時才改送下一個可寫節點；
     * 其餘任何 HTTP 回應（含 4xx 業務錯誤）都直接回傳，避免同一筆資料重複寫到多個主站。
     */
    fun write(buildRequest: (address: String) -> Request): Result<WriteResponse> {
        var lastError: Throwable = IOException("没有可写入的空降助手主站")
        for (address in writeOrder()) {
            try {
                val response = httpClient.newCall(buildRequest(address)).execute().use { it.toWriteResponse(address) }
                if (response.code == 405 && response.body.contains(READ_ONLY_MIRROR)) {
                    capabilities[address] = Capabilities(Role.MIRROR, clock())
                    continue
                }
                if (response.code == 408 || response.code >= 500) {
                    markFailure(address, switchActiveNode = false)
                    lastError = IOException("HTTP ${response.code}")
                    continue
                }
                markSuccess(address)
                return Result.success(response)
            } catch (error: IOException) {
                markFailure(address, switchActiveNode = false)
                lastError = error
            }
        }
        return Result.failure(lastError)
    }

    /** 送出一般讀取請求（如 `/api/userInfo`），依讀取順序嘗試，回傳第一個非 5xx/408 回應。 */
    fun read(buildRequest: (address: String) -> Request): Result<WriteResponse> {
        var lastError: Throwable = IOException("无法连接任何空降助手服务器")
        val plan = readOrderFor(ADDRESSES, clock(), reserveRecoveryProbe = true)
        try {
            for ((index, address) in plan.addresses.withIndex()) {
                val isProbe = index == 0 && plan.recoveryProbeAddress == address
                try {
                    val response = httpClient.newCall(buildRequest(address)).execute().use { it.toWriteResponse(address) }
                    if (response.code == 408 || response.code >= 500) {
                        markFailure(address, switchActiveNode = false)
                        lastError = IOException("HTTP ${response.code}")
                        continue
                    }
                    if (!isProbe && (index > 0 || address != activeAddress) && (response.isSuccessful || response.code == 404)) {
                        setActiveNode(address)
                    }
                    markSuccess(address)
                    return Result.success(response)
                } catch (error: IOException) {
                    markFailure(address, switchActiveNode = false)
                    lastError = error
                }
            }
        } finally {
            plan.recoveryProbeAddress?.let(recoveryProbesInFlight::remove)
        }
        return Result.failure(lastError)
    }

    /**
     * 寫入順序：
     * 1. 排除目錄標示為 `read-only` 或經 `/api/capabilities` / 405 確認為唯讀的鏡像；
     * 2. 主站（`role == PRIMARY` 或 capabilities `PRIMARY`）優先，其次可寫/回源鏡像（`read-write`/`upstream-first`），最後未知模式；
     * 3. 各分組內皆以健康節點優先、熔斷節點在後。
     */
    internal fun writeOrder(now: Long = clock()): List<String> {
        val current = effectiveCatalog()
        val nodesByUrl = current.nodes.associateBy { it.url }
        val baseOrder = readOrderFor(current.addresses, now, reserveRecoveryProbe = false).addresses

        val primaryHealthy = mutableListOf<String>()
        val writableMirrors = mutableListOf<String>()
        val unknownMode = mutableListOf<String>()
        val openFallback = mutableListOf<String>()

        for (address in baseOrder) {
            val node = nodesByUrl[address]
            if (node?.mode == NodeMode.READ_ONLY) continue
            val cachedCap = capabilities[address]?.takeIf { now - it.fetchedAt < CAPABILITIES_TTL_MS }?.role
            if (cachedCap == Role.MIRROR) continue

            val isOpen = (health[address]?.openUntil ?: 0L) > now
            val isPrimary = cachedCap == Role.PRIMARY || node?.role == CatalogRole.PRIMARY
            val isWritableMirror = node?.mode?.isWritableHint == true

            when {
                isOpen -> openFallback += address
                isPrimary -> primaryHealthy += address
                isWritableMirror -> writableMirrors += address
                else -> unknownMode += address
            }
        }

        val combined = primaryHealthy + writableMirrors + unknownMode + openFallback
        return combined.ifEmpty { baseOrder }
    }

    internal fun setCatalogForTest(newCatalog: ParsedCatalog, preferred: String = "") {
        synchronized(stateLock) {
            preferredPrimary = SponsorBlockServerCatalog.normalizeServerAddress(preferred).orEmpty()
            health.clear()
            capabilities.clear()
            recoveryProbesInFlight.clear()
            lastUnavailableProbeAddress = ""
            applyCatalogLocked(newCatalog)
        }
    }

    internal fun isRetryableHashResponse(response: WriteResponse): Boolean {
        if (response.code == 408 || response.code >= 500) return true
        if (response.code != 200) return false
        val body = response.body.trim()
        if (body.isEmpty()) return false
        return try {
            JSONArray(body)
            false
        } catch (_: JSONException) {
            true
        }
    }

    internal fun isUnsupportedBatchLabelsResponse(response: WriteResponse): Boolean =
        response.code == 404 || response.code == 405 || response.code == 501

    internal fun isRetryableBatchLabelsResponse(response: WriteResponse): Boolean {
        if (isUnsupportedBatchLabelsResponse(response)) return false
        if (response.code == 408 || response.code >= 500) return true
        if (response.code != 200) return false
        val body = response.body.trim()
        if (body.isEmpty()) return true
        return try {
            JSONArray(body)
            false
        } catch (_: JSONException) {
            true
        }
    }

    private fun isUsableHashResponse(response: WriteResponse): Boolean =
        response.code == 404 || (response.code == 200 && !isRetryableHashResponse(response))

    private fun maybeRefreshCatalogInBackground(log: ((String, Throwable?) -> Unit)?) {
        val now = clock()
        val needsRefresh = when {
            lastCatalogSyncAt == 0L && now - lastCatalogFailureAt >= CATALOG_RETRY_AFTER_FAILURE_MS -> true
            lastCatalogSyncAt > 0L && now - lastCatalogSyncAt >= CATALOG_REFRESH_INTERVAL_MS &&
                now - lastCatalogFailureAt >= CATALOG_RETRY_AFTER_FAILURE_MS -> true
            else -> false
        }
        if (!needsRefresh) return
        if (!backgroundCatalogRefreshRunning.compareAndSet(false, true)) return

        Thread({
            try {
                val result = refreshCatalogFromSource(configuredSourceUrl)
                result.onSuccess { synced ->
                    log?.invoke(
                        "SponsorBlock catalog synced from $configuredSourceUrl: nodes=${synced.nodes.size}, updatedAt=${synced.updatedAt}",
                        null,
                    )
                }.onFailure { error ->
                    log?.invoke("SponsorBlock catalog sync failed ($configuredSourceUrl): ${error.message}", null)
                }
            } finally {
                backgroundCatalogRefreshRunning.set(false)
            }
        }, "bbzq-sb-catalog-sync").apply {
            isDaemon = true
            start()
        }
    }

    private fun fetchCatalogUrl(url: String): Result<ParsedCatalog> = runCatching {
        val request = requestBuilder(url).get().build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val bytes = response.body.source().use { source ->
                source.request((SponsorBlockServerCatalog.MAX_IMPORT_BYTES + 1).toLong())
                if (source.buffer.size > SponsorBlockServerCatalog.MAX_IMPORT_BYTES) {
                    throw IOException("server catalog exceeds ${SponsorBlockServerCatalog.MAX_IMPORT_BYTES} bytes")
                }
                source.buffer.readByteArray()
            }
            val text = bytes.toString(Charsets.UTF_8)
            SponsorBlockServerCatalog.parseImportText(text, sourceUrl = url)
                ?: throw IOException("invalid server catalog format")
        }
    }

    private data class ReadPlan(
        val addresses: List<String>,
        val recoveryProbeAddress: String?,
    )

    private fun readOrderFor(
        addresses: List<String>,
        now: Long,
        reserveRecoveryProbe: Boolean,
    ): ReadPlan {
        if (addresses.isEmpty()) return ReadPlan(emptyList(), null)

        synchronized(stateLock) {
            val activeIdx = addresses.indexOf(activeAddress).let { if (it >= 0) it else 0 }
            var probeAddress: String? = null
            if (activeIdx > 0) {
                val due = addresses.subList(0, activeIdx).firstOrNull { addr ->
                    !recoveryProbesInFlight.contains(addr) && isRecoveryProbeDueLocked(addr, now)
                }
                if (due != null) {
                    if (!reserveRecoveryProbe || recoveryProbesInFlight.add(due)) {
                        probeAddress = due
                    }
                }
            }

            val ordered = LinkedHashSet<String>()
            if (probeAddress != null) {
                ordered += probeAddress
            }
            val active = addresses[activeIdx]
            if (isHealthyLocked(active)) {
                ordered += active
            }
            for (addr in addresses) {
                if (isHealthyLocked(addr)) {
                    ordered += addr
                }
            }

            if (ordered.isEmpty()) {
                val prevIdx = addresses.indexOf(lastUnavailableProbeAddress)
                val startIdx = if (prevIdx >= 0) prevIdx else activeIdx
                val nextIdx = (startIdx + 1) % addresses.size
                val chosen = addresses[nextIdx]
                if (reserveRecoveryProbe && lastUnavailableProbeAddress != chosen) {
                    lastUnavailableProbeAddress = chosen
                    persistRouterStateLocked()
                }
                ordered += chosen
            }

            val remaining = addresses
                .filterNot { it in ordered }
                .sortedBy { health[it]?.openUntil ?: 0L }
            ordered.addAll(remaining)

            return ReadPlan(ordered.toList(), probeAddress)
        }
    }

    private fun isHealthyLocked(address: String): Boolean =
        (health[address]?.backoffLevel ?: 0) == 0

    private fun isRecoveryProbeDueLocked(address: String, now: Long): Boolean {
        val entry = health[address] ?: return false
        if (entry.backoffLevel == 0 || entry.openUntil > now) return false
        return entry.nextRecoveryProbeAt <= now
    }

    private fun postponeRecoveryProbe(address: String) {
        synchronized(stateLock) {
            val entry = health.getOrPut(address) { NodeHealth() }
            entry.nextRecoveryProbeAt = clock() + RECOVERY_PROBE_INTERVAL_MS
            persistRouterStateLocked()
        }
    }

    private fun setActiveNode(address: String) {
        synchronized(stateLock) {
            if (activeAddress == address) return
            activeAddress = address
            persistRouterStateLocked()
        }
    }

    private fun effectiveCatalog(): ParsedCatalog =
        SponsorBlockServerCatalog.applyPreferredPrimary(catalog, preferredPrimary)

    private fun currentActiveAddress(currentCatalog: ParsedCatalog): String {
        val addresses = currentCatalog.addresses
        if (addresses.isEmpty()) return ""
        val current = activeAddress
        return if (current in addresses) current else addresses.first()
    }

    private fun applyCatalogLocked(nextCatalog: ParsedCatalog) {
        catalog = nextCatalog
        val effective = effectiveCatalog()
        val valid = effective.addresses.toSet()
        health.keys.retainAll(valid)
        if (activeAddress !in valid) {
            activeAddress = effective.addresses.firstOrNull { isHealthyLocked(it) } ?: effective.primary
        }
        if (lastUnavailableProbeAddress !in valid) {
            lastUnavailableProbeAddress = ""
        }
    }

    private fun persistCatalogLocked(parsed: ParsedCatalog, syncedAt: Long, saveToPrefs: SharedPreferences?) {
        val serialized = parsed.toJson()
        localPrefs?.edit()
            ?.putString(LOCAL_KEY_CATALOG_JSON, serialized)
            ?.putLong(LOCAL_KEY_CATALOG_FETCHED_AT, syncedAt)
            ?.putLong(LOCAL_KEY_CATALOG_FAILED_AT, 0L)
            ?.apply()
        saveToPrefs?.edit()
            ?.putString(ModuleSettings.KEY_SPONSOR_BLOCK_SERVER_CATALOG, serialized)
            ?.putLong(ModuleSettings.KEY_SPONSOR_BLOCK_SERVER_CATALOG_UPDATED_AT, syncedAt)
            ?.apply()
        persistRouterStateLocked()
    }

    private fun loadRouterStateLocked(local: SharedPreferences?) {
        val raw = local?.getString(LOCAL_KEY_ROUTER_STATE, null) ?: return
        try {
            val obj = JSONObject(raw)
            if (obj.optInt("version") != 1) return
            activeAddress = SponsorBlockServerCatalog.normalizeServerAddress(obj.optString("activeAddress")).orEmpty()
            lastUnavailableProbeAddress =
                SponsorBlockServerCatalog.normalizeServerAddress(obj.optString("lastUnavailableProbeAddress")).orEmpty()
            health.clear()
            val healthObj = obj.optJSONObject("health") ?: return
            val keys = healthObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val normalized = SponsorBlockServerCatalog.normalizeServerAddress(key) ?: continue
                val item = healthObj.optJSONObject(key) ?: continue
                health[normalized] = NodeHealth(
                    openUntil = item.optLong("openUntil", 0L),
                    backoffLevel = item.optInt("backoffLevel", 0).coerceIn(0, BACKOFF_MS.lastIndex),
                    recoverySuccesses = item.optInt("recoverySuccesses", 0).coerceAtLeast(0),
                    nextRecoveryProbeAt = item.optLong("nextRecoveryProbeAt", 0L),
                    lastFailureAt = item.optLong("lastFailureAt", 0L),
                )
            }
        } catch (_: Throwable) {
            // 忽略損壞的本機快取狀態
        }
    }

    private fun persistRouterStateLocked() {
        val local = localPrefs ?: return
        try {
            val healthJson = JSONObject()
            health.forEach { (addr, entry) ->
                healthJson.put(
                    addr,
                    JSONObject()
                        .put("openUntil", entry.openUntil)
                        .put("backoffLevel", entry.backoffLevel)
                        .put("recoverySuccesses", entry.recoverySuccesses)
                        .put("nextRecoveryProbeAt", entry.nextRecoveryProbeAt)
                        .put("lastFailureAt", entry.lastFailureAt),
                )
            }
            val stateJson = JSONObject()
                .put("version", 1)
                .put("activeAddress", activeAddress)
                .put("lastUnavailableProbeAddress", lastUnavailableProbeAddress)
                .put("health", healthJson)
                .toString()
            local.edit().putString(LOCAL_KEY_ROUTER_STATE, stateJson).apply()
        } catch (_: Throwable) {
            // 忽略寫入失敗
        }
    }

    private fun Response.toWriteResponse(address: String) = WriteResponse(address, code, body.string())
}
