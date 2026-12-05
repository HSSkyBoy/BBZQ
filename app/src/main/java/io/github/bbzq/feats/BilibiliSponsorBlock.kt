package io.github.bbzq.feats

import io.github.bbzq.BuildConfig
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

class BilibiliSponsorBlock(
    private val bvid: String,
    private val cid: String,
    private val enabledCategories: Set<String>,
) {
    fun getSegments(): FetchResult {
        val trimmedBvid = bvid.trim()
        if (trimmedBvid.isEmpty()) {
            return FetchResult(FetchStatus.FAILED, emptyList())
        }

        val hash = trimmedBvid.sha256()
        require(hash.length >= HASH_PREFIX_LENGTH) { "SHA-256 hash length must be at least $HASH_PREFIX_LENGTH" }
        val hashPrefix = hash.take(HASH_PREFIX_LENGTH)

        val result = getSegmentsWithFallback(hashPrefix, trimmedBvid)
        return result.filterByCategories(enabledCategories).filterByCid(cid)
    }

    private fun getSegmentsWithFallback(hashPrefix: String, targetBvid: String): FetchResult {
        var lastResult: FetchResult? = null
        for (baseUrl in orderedBaseUrls()) {
            val result = fetchSegments(buildRequest(baseUrl, hashPrefix), targetBvid)
            lastResult = result
            if (result.status != FetchStatus.FAILED) {
                // 有回應（含 404）的伺服器即視為可用，下次優先嘗試，減少主站故障時的逐一重試。
                preferredBaseUrl = baseUrl
            }
            if (result.status != FetchStatus.FAILED && result.status != FetchStatus.NOT_FOUND) {
                return result
            }
        }
        return lastResult ?: FetchResult(FetchStatus.FAILED, emptyList())
    }

    private fun buildRequest(baseUrl: String, hashPrefix: String): Request =
        Request.Builder()
            .url("$baseUrl$SKIP_SEGMENTS_PATH/$hashPrefix")
            .header("accept", "application/json")
            .header("origin", REQUEST_ORIGIN)
            .header("user-agent", USER_AGENT)
            .header("x-ext-version", BuildConfig.RELEASE_NAME)
            .build()

    private fun fetchSegments(request: Request, targetBvid: String): FetchResult {
        return try {
            httpClient.newCall(request).execute().use { response ->
                val statusCode = response.code
                when {
                    statusCode == 404 -> FetchResult(FetchStatus.NOT_FOUND, emptyList(), statusCode)
                    !response.isSuccessful -> FetchResult(FetchStatus.FAILED, emptyList(), statusCode)
                    else -> {
                        val body = response.body.string()
                        if (body.isBlank()) {
                            FetchResult(FetchStatus.EMPTY, emptyList(), statusCode)
                        } else {
                            parseSegments(body, targetBvid, statusCode)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            FetchResult(FetchStatus.FAILED, emptyList())
        }
    }

    private fun parseSegments(
        json: String,
        targetBvid: String,
        statusCode: Int,
    ): FetchResult {
        return try {
            val payload = JSONArray(json)
            if (payload.length() == 0) {
                return FetchResult(FetchStatus.EMPTY, emptyList(), statusCode)
            }

            for (index in 0 until payload.length()) {
                val videoEntry = payload.optJSONObject(index) ?: continue
                if (videoEntry.optString("videoID") != targetBvid) continue

                val segments = videoEntry.optJSONArray("segments")
                    ?.toSegmentList()
                    .orEmpty()
                    .filter(::isSkippableSegment)
                    .sortedBy { it.segment[0] }

                return if (segments.isEmpty()) {
                    FetchResult(FetchStatus.EMPTY, emptyList(), statusCode)
                } else {
                    FetchResult(FetchStatus.SUCCESS, segments, statusCode)
                }
            }

            // 伺服器有該 Hash Prefix 的資料，但列表中未包含此目標 BVID
            FetchResult(FetchStatus.VIDEO_NOT_IN_DB, emptyList(), statusCode)
        } catch (_: JSONException) {
            FetchResult(FetchStatus.FAILED, emptyList(), statusCode)
        }
    }

    private fun JSONArray.toSegmentList(): List<Segment> {
        val items = ArrayList<Segment>(length())
        for (index in 0 until length()) {
            val segment = optJSONObject(index)?.toSegment() ?: continue
            items += segment
        }
        return items
    }

    private fun JSONObject.toSegment(): Segment? {
        val segmentArray = optJSONArray("segment") ?: return null
        if (segmentArray.length() < 2) return null

        val start = segmentArray.optDouble(0, Double.NaN)
        val end = segmentArray.optDouble(1, Double.NaN)
        if (!start.isFinite() || !end.isFinite() || end <= start) return null

        return Segment(
            segment = floatArrayOf(start.toFloat(), end.toFloat()),
            cid = optString("cid"),
            uuid = optString("UUID"),
            category = optString("category"),
            actionType = optString("actionType"),
            videoDuration = optInt("videoDuration"),
            locked = optInt("locked"),
            votes = optInt("votes"),
        )
    }

    private fun isSkippableSegment(segment: Segment): Boolean =
        segment.actionType.equals(ACTION_SKIP, ignoreCase = true)

    private fun FetchResult.filterByCategories(categories: Set<String>): FetchResult {
        if (segments.isEmpty()) return this
        if (categories.isEmpty()) return copy(status = FetchStatus.FILTERED_BY_CATEGORY, segments = emptyList())

        val filtered = segments.filter { it.category in categories }
        return copy(
            status = if (filtered.isEmpty() && status == FetchStatus.SUCCESS) {
                FetchStatus.FILTERED_BY_CATEGORY
            } else {
                status
            },
            segments = filtered,
        )
    }

    private fun FetchResult.filterByCid(targetCid: String): FetchResult {
        if (segments.isEmpty()) return this
        if (targetCid.isBlank()) return this

        val filtered = segments.filter { it.cid.isBlank() || it.cid == targetCid }
        return copy(
            status = if (filtered.isEmpty() && status == FetchStatus.SUCCESS) FetchStatus.FILTERED_BY_CID else status,
            segments = filtered,
        )
    }

    private fun String.sha256(): String =
        MessageDigest.getInstance("SHA-256")
            .digest(toByteArray())
            .joinToString("") { "%02x".format(it) }

    data class Segment(
        val segment: FloatArray,
        val cid: String,
        val uuid: String,
        val category: String,
        val actionType: String,
        val videoDuration: Int,
        val locked: Int,
        val votes: Int,
    ) {
        val start: Float get() = segment.getOrElse(0) { 0f }
        val end: Float get() = segment.getOrElse(1) { 0f }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false
            other as Segment
            return segment.contentEquals(other.segment) &&
                cid == other.cid &&
                uuid == other.uuid &&
                category == other.category &&
                actionType == other.actionType &&
                videoDuration == other.videoDuration &&
                locked == other.locked &&
                votes == other.votes
        }

        override fun hashCode(): Int {
            var result = segment.contentHashCode()
            result = 31 * result + cid.hashCode()
            result = 31 * result + uuid.hashCode()
            result = 31 * result + category.hashCode()
            result = 31 * result + actionType.hashCode()
            result = 31 * result + videoDuration
            result = 31 * result + locked
            result = 31 * result + votes
            return result
        }
    }

    data class FetchResult(
        val status: FetchStatus,
        val segments: List<Segment>,
        val httpStatusCode: Int? = null,
    )

    enum class FetchStatus {
        SUCCESS,
        EMPTY,
        FILTERED_BY_CATEGORY,
        FILTERED_BY_CID,
        NOT_FOUND,          // HTTP 404：伺服器無此 Hash 前綴紀錄
        VIDEO_NOT_IN_DB,    // HTTP 200：Hash 前綴命中，但 payload 中無該特定 BVID
        FAILED,             // 網路連線失敗或非預期 HTTP 錯誤碼
    }

    /** 提交結果；[message] 為伺服器回傳的錯誤說明或網路錯誤。 */
    data class SubmitResult(val success: Boolean, val httpStatusCode: Int?, val uuid: String?, val message: String)

    companion object {
        private const val ACTION_SKIP = "skip"
        private const val SKIP_SEGMENTS_PATH = "/api/skipSegments"
        private const val VIEWED_PATH = "/api/viewedVideoSponsorTime"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /** 上次有回應的伺服器，查詢與回報時優先使用。 */
        @Volatile
        private var preferredBaseUrl: String? = null

        private fun orderedBaseUrls(): List<String> {
            val preferred = preferredBaseUrl ?: return BASE_URLS
            return listOf(preferred) + (BASE_URLS - preferred)
        }

        /**
         * 回報片段被跳過一次（SponsorBlockServer `POST /api/viewedVideoSponsorTime?UUID=`），
         * 計入提交者的貢獻統計。只送往取得片段的伺服器，失敗不重試。
         */
        fun reportViewed(uuid: String) {
            if (uuid.isBlank()) return
            val baseUrl = preferredBaseUrl ?: return
            val url = "$baseUrl$VIEWED_PATH".toHttpUrlOrNull()?.newBuilder()
                ?.addQueryParameter("UUID", uuid)
                ?.build() ?: return
            val request = Request.Builder()
                .url(url)
                .post(ByteArray(0).toRequestBody(null))
                .header("origin", REQUEST_ORIGIN)
                .header("user-agent", USER_AGENT)
                .build()
            runCatching { httpClient.newCall(request).execute().close() }
        }

        /**
         * 提交片段（SponsorBlockServer `POST /api/skipSegments`）。BSB 服務端在上游格式外
         * 以 `cid` 區分分 P。依序嘗試各伺服器，第一個給出 HTTP 回應者即為結果，
         * 不重複提交到多個伺服器。
         */
        fun submit(
            bvid: String,
            cid: String,
            userId: String,
            videoDurationSec: Double,
            startSec: Double,
            endSec: Double,
            category: String,
        ): SubmitResult {
            val body = JSONObject()
                .put("videoID", bvid)
                .put("cid", cid)
                .put("userID", userId)
                .put("userAgent", "BBZQ/${BuildConfig.RELEASE_NAME}")
                .put("videoDuration", videoDurationSec)
                .put(
                    "segments",
                    JSONArray().put(
                        JSONObject()
                            .put("segment", JSONArray().put(startSec).put(endSec))
                            .put("category", category)
                            .put("actionType", ACTION_SKIP),
                    ),
                )
                .toString()
                .toRequestBody(JSON_MEDIA_TYPE)
            var lastError = "无法连接任何空降助手服务器"
            for (baseUrl in orderedBaseUrls()) {
                val request = Request.Builder()
                    .url("$baseUrl$SKIP_SEGMENTS_PATH")
                    .post(body)
                    .header("accept", "application/json")
                    .header("origin", REQUEST_ORIGIN)
                    .header("user-agent", USER_AGENT)
                    .header("x-ext-version", BuildConfig.RELEASE_NAME)
                    .build()
                try {
                    httpClient.newCall(request).execute().use { response ->
                        val text = response.body.string()
                        if (!response.isSuccessful) {
                            return SubmitResult(false, response.code, null, text.trim().take(300).ifBlank { "HTTP ${response.code}" })
                        }
                        val uuid = runCatching { JSONArray(text).optJSONObject(0)?.optString("UUID") }.getOrNull()
                        preferredBaseUrl = baseUrl
                        return SubmitResult(true, response.code, uuid?.takeIf { it.isNotBlank() }, "提交成功")
                    }
                } catch (error: Exception) {
                    lastError = error.message ?: error.javaClass.simpleName
                }
            }
            return SubmitResult(false, null, null, lastError)
        }
        private const val HASH_PREFIX_LENGTH = 4
        private const val REQUEST_ORIGIN = "BBZQ"
        private val USER_AGENT = "Mozilla/5.0 (Linux; Android; Xposed; NkBe) BBZQ/${BuildConfig.RELEASE_NAME}"

        // 原空降助手（bsbsb.top / bsbsb.xyz）已停更，改用社群接手的新服務。
        private val BASE_URLS = listOf(
            "https://bsb.prts.cc",
            "https://bsb.mugendaimewtype.com",
            "https://bbzq.nkbe.top:9876",
            "http://103.236.70.57:9876",
        )

        private val httpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .retryOnConnectionFailure(false)
                .build()
        }
    }
}
