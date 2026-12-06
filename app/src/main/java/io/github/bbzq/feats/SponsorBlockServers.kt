package io.github.bbzq.feats

import io.github.bbzq.BuildConfig
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject

/**
 * 空降助手（BilibiliSponsorBlock）伺服器路由，行為對齊官方擴充套件的 serverRouter：
 *
 * - 讀取（片段查詢、使用者資訊）：依優先順序嘗試，失敗的節點依 15 分 / 1 時 / 6 時 / 24 時退避，
 *   退避期滿後由下一次真實請求順帶探測（半開）。
 * - 寫入（提交、投票、改名、觀看回報）：只送往 primary。節點角色由 `GET /api/capabilities` 判定並快取；
 *   鏡像（`mode: mirror`）對寫入回 `405 {"error":"read_only_mirror"}`，遇到即標記並改送下一個節點。
 */
object SponsorBlockServers {
    /**
     * 讀取優先順序：BBZQ 預設鏡像 bsb.nkbe.top → 主站 bsb.prts.cc → 鏡像 bsb.mugendaimewtype.com。
     * 來源：https://nkbe.top/bilisponsorblock/servers.json（primary: bsb.prts.cc）。
     */
    val ADDRESSES = listOf(
        "https://bsb.nkbe.top",
        "https://bsb.prts.cc",
        "https://bsb.mugendaimewtype.com",
    )

    /** servers.json 標示的主站；capabilities 取不到時，寫入仍優先送這裡。 */
    private const val PRIMARY_HINT = "https://bsb.prts.cc"

    /** servers.json 標示的鏡像；capabilities 取不到時不送寫入。 */
    private val MIRROR_HINTS = setOf("https://bsb.nkbe.top", "https://bsb.mugendaimewtype.com")

    private const val REQUEST_ORIGIN = "BBZQ"
    private val USER_AGENT = "Mozilla/5.0 (Linux; Android; Xposed; NkBe) BBZQ/${BuildConfig.RELEASE_NAME}"
    private val BACKOFF_MS = longArrayOf(15 * 60_000L, 60 * 60_000L, 6 * 60 * 60_000L, 24 * 60 * 60_000L)
    private const val CAPABILITIES_TTL_MS = 6 * 60 * 60_000L
    private const val READ_ONLY_MIRROR = "read_only_mirror"

    enum class Role { PRIMARY, MIRROR }

    private class Health(var level: Int = 0, var openUntil: Long = 0L)
    private class Capabilities(val role: Role, val fetchedAt: Long)

    private val health = ConcurrentHashMap<String, Health>()
    private val capabilities = ConcurrentHashMap<String, Capabilities>()

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    fun requestBuilder(url: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("accept", "application/json")
            .header("origin", REQUEST_ORIGIN)
            .header("user-agent", USER_AGENT)
            .header("x-ext-version", BuildConfig.RELEASE_NAME)

    /** 讀取順序：未熔斷的節點依優先順序在前；全部熔斷時仍依序嘗試，避免完全不可用。 */
    fun readOrder(now: Long = System.currentTimeMillis()): List<String> {
        val (available, open) = ADDRESSES.partition { (health[it]?.openUntil ?: 0L) <= now }
        return available + open.sortedBy { health[it]?.openUntil ?: 0L }
    }

    fun markSuccess(address: String) {
        health.remove(address)
    }

    fun markFailure(address: String, now: Long = System.currentTimeMillis()) {
        val entry = health.getOrPut(address) { Health() }
        synchronized(entry) {
            entry.openUntil = now + BACKOFF_MS[entry.level.coerceAtMost(BACKOFF_MS.lastIndex)]
            entry.level = (entry.level + 1).coerceAtMost(BACKOFF_MS.lastIndex)
        }
    }

    private fun roleOf(address: String, now: Long = System.currentTimeMillis()): Role? {
        capabilities[address]?.takeIf { now - it.fetchedAt < CAPABILITIES_TTL_MS }?.let { return it.role }
        val role = runCatching {
            httpClient.newCall(requestBuilder("$address/api/capabilities").get().build()).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val json = JSONObject(response.body.string())
                if (json.optString("role") == "primary" && !json.optBoolean("readOnly", false)) Role.PRIMARY else Role.MIRROR
            }
        }.getOrNull() ?: return null
        capabilities[address] = Capabilities(role, now)
        return role
    }

    /**
     * 寫入順序：capabilities 確認的 primary 在前；角色未知時依 servers.json 的提示，
     * 主站提示優先、鏡像提示排除，其餘未知節點最後。
     */
    private fun writeOrder(): List<String> {
        val order = readOrder()
        val roles = order.associateWith { address ->
            roleOf(address) ?: when (address) {
                PRIMARY_HINT -> Role.PRIMARY
                in MIRROR_HINTS -> Role.MIRROR
                else -> null
            }
        }
        val primaries = order.filter { roles[it] == Role.PRIMARY }.sortedByDescending { it == PRIMARY_HINT }
        return primaries + order.filter { roles[it] == null }
    }

    class WriteResponse(val address: String, val code: Int, val body: String) {
        val isSuccessful: Boolean get() = code in 200..299
    }

    /**
     * 送出寫入請求。只有連線失敗或節點表明自己是唯讀鏡像時才改送下一個節點；
     * 其餘任何 HTTP 回應（含 4xx 業務錯誤）都直接回傳，避免同一筆資料重複寫到多個主站。
     */
    fun write(buildRequest: (address: String) -> Request): Result<WriteResponse> {
        var lastError: Throwable = IOException("没有可写入的空降助手主站")
        for (address in writeOrder()) {
            try {
                val response = httpClient.newCall(buildRequest(address)).execute().use { it.toWriteResponse(address) }
                if (response.code == 405 && response.body.contains(READ_ONLY_MIRROR)) {
                    capabilities[address] = Capabilities(Role.MIRROR, System.currentTimeMillis())
                    continue
                }
                markSuccess(address)
                return Result.success(response)
            } catch (error: IOException) {
                markFailure(address)
                lastError = error
            }
        }
        return Result.failure(lastError)
    }

    /** 送出讀取請求，依讀取順序嘗試，回傳第一個 2xx 或明確的 4xx 回應。 */
    fun read(buildRequest: (address: String) -> Request): Result<WriteResponse> {
        var lastError: Throwable = IOException("无法连接任何空降助手服务器")
        for (address in readOrder()) {
            try {
                val response = httpClient.newCall(buildRequest(address)).execute().use { it.toWriteResponse(address) }
                if (response.code >= 500) {
                    markFailure(address)
                    lastError = IOException("HTTP ${response.code}")
                    continue
                }
                markSuccess(address)
                return Result.success(response)
            } catch (error: IOException) {
                markFailure(address)
                lastError = error
            }
        }
        return Result.failure(lastError)
    }

    private fun Response.toWriteResponse(address: String) = WriteResponse(address, code, body.string())
}
