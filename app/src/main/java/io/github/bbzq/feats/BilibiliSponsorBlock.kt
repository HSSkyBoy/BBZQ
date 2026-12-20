package io.github.bbzq.feats

import io.github.bbzq.ModuleSettings
import java.io.IOException
import java.security.MessageDigest
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * 空降助手片段查詢與貢獻者 API。介面與欄位對齊 `BilibiliSponsorBlock/plugin` 及
 * SponsorBlockServer fork 實作；節點選擇與 `nkbe.top` 動態匯入見 [SponsorBlockServers]。
 */
class BilibiliSponsorBlock(
    private val bvid: String,
    private val cid: String,
    private val enabledCategories: Set<String>,
) {
    /** 播放時使用：保留可跳過與高光（poi）片段，並依啟用分類（含分類組映射）與 cid 過濾。 */
    fun getSegments(ignoreCache: Boolean = false): FetchResult {
        val result = fetchVideoSegments(bvid, ignoreCache = ignoreCache)
        return result.copy(segments = result.segments.filter(::isTimelineSegment))
            .markEmptyAfterFilter()
            .filterByCategories(enabledCategories)
            .filterByCid(cid)
    }

    private fun FetchResult.markEmptyAfterFilter(): FetchResult =
        if (status == FetchStatus.SUCCESS && segments.isEmpty()) copy(status = FetchStatus.EMPTY) else this

    private fun FetchResult.filterByCategories(categories: Set<String>): FetchResult {
        if (segments.isEmpty()) return this
        if (categories.isEmpty()) return copy(status = FetchStatus.FILTERED_BY_CATEGORY, segments = emptyList())

        val filtered = segments.filter { segment ->
            val key = ModuleSettings.sponsorBlockCategoryRecordKey(segment.category)
            segment.category in categories || key in categories
        }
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

    /** 提交 / 寫入結果；[message] 為伺服器回傳的錯誤說明或網路錯誤。 */
    data class SubmitResult(val success: Boolean, val httpStatusCode: Int?, val uuid: String?, val message: String)

    /** 待提交的片段。`full` 動作送 [0,0]，`poi` 動作 start == end。 */
    data class NewSegment(val start: Double, val end: Double, val category: String, val actionType: String)

    /** `POST /api/videoLabels/batch` 回傳的整片標籤項目（不含時間區間）。 */
    data class VideoLabel(
        val cid: String,
        val category: String,
        val uuid: String,
        val locked: Int,
        val votes: Int,
        val videoDuration: Int,
    )

    /** `GET /api/userInfo` 的結果。 */
    data class UserInfo(
        val userName: String,
        val segmentCount: Int,
        val viewCount: Long,
        val minutesSaved: Double,
        val vip: Boolean,
        val warnings: Int,
        val warningReason: String,
        val banned: Boolean,
    )

    enum class VoteType(val code: Int) { UPVOTE(1), DOWNVOTE(0), UNDO(20) }

    private data class CachedHashResponse(
        val statusCode: Int,
        val body: String,
        val expiresAt: Long,
    )

    private data class CachedVideoLabels(
        val labels: List<VideoLabel>,
        val expiresAt: Long,
    )

    companion object {
        const val ACTION_SKIP = "skip"
        const val ACTION_MUTE = "mute"
        const val ACTION_FULL = "full"
        const val ACTION_POI = "poi"
        const val VIDEO_LABELS_BATCH_MAX_SIZE = 100
        private const val CATEGORY_JUMPSCARE = "jumpscare"
        private const val HASH_PREFIX_LENGTH = 4
        private const val PUBLIC_ID_HASH_TIMES = 5000
        private const val HASH_CACHE_TTL_MS = 60 * 60_000L
        private const val HASH_CACHE_MAX_ENTRIES = 256
        private const val LABEL_CACHE_MAX_ENTRIES = 1024
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val EMPTY_BODY = ByteArray(0).toRequestBody(null)

        private val cacheLock = Any()
        private val hashResponseCache = object : LinkedHashMap<String, CachedHashResponse>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedHashResponse>?): Boolean =
                size > HASH_CACHE_MAX_ENTRIES
        }
        private val videoLabelCache = object : LinkedHashMap<String, CachedVideoLabels>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedVideoLabels>?): Boolean =
                size > LABEL_CACHE_MAX_ENTRIES
        }
        private val downvotedUuids = ConcurrentHashMap.newKeySet<String>()

        /**
         * 一般區間跳過片段：`skip`，或服務端只允許 `mute` 的驚嚇片段（BBZQ 直接跳過）。
         */
        fun isSkippableSegment(segment: Segment): Boolean =
            segment.actionType.equals(ACTION_SKIP, ignoreCase = true) ||
                (segment.category == CATEGORY_JUMPSCARE && segment.actionType.equals(ACTION_MUTE, ignoreCase = true))

        /**
         * 進度條與播放跳過引擎皆會處理的片段：含區間跳過片段與 `poi` 高光時間點。
         */
        fun isTimelineSegment(segment: Segment): Boolean =
            isSkippableSegment(segment) || segment.actionType.equals(ACTION_POI, ignoreCase = true)

        fun isLocallyDownvoted(uuid: String): Boolean =
            uuid.isNotBlank() && uuid in downvotedUuids

        fun markLocallyDownvoted(uuid: String) {
            if (uuid.isNotBlank()) downvotedUuids += uuid
        }

        fun clearLocallyDownvoted(uuid: String) {
            if (uuid.isNotBlank()) downvotedUuids -= uuid
        }

        fun invalidateCacheForVideo(bvid: String) {
            val trimmed = bvid.trim()
            if (trimmed.isEmpty()) return
            val prefix = trimmed.sha256().take(HASH_PREFIX_LENGTH)
            synchronized(cacheLock) {
                hashResponseCache.remove(prefix)
                videoLabelCache.remove(trimmed)
            }
        }

        fun clearSegmentCache() {
            synchronized(cacheLock) {
                hashResponseCache.clear()
                videoLabelCache.clear()
            }
        }

        fun clearVideoLabelCache(bvid: String? = null) {
            synchronized(cacheLock) {
                if (bvid.isNullOrBlank()) {
                    videoLabelCache.clear()
                } else {
                    videoLabelCache.remove(bvid.trim())
                }
            }
        }

        /**
         * 批次查詢影片整片標籤（`POST /api/videoLabels/batch`，單次最多 100 個 BV 號）。
         *
         * 與 `/api/skipSegments/{prefix}` 不同，此介面僅回傳影片層級標籤（無 `segment: [start, end]` 與 `actionType`），
         * 適合資訊流批次查詢與標籤預載；播放時段跳過與時間軸標記仍須使用 [fetchVideoSegments]。
         */
        fun fetchVideoLabelsBatch(
            bvids: Collection<String>,
            ignoreCache: Boolean = false,
        ): Result<Map<String, List<VideoLabel>>> =
            fetchVideoLabelsBatchWith(bvids, ignoreCache) { body, skipServerCache ->
                SponsorBlockServers.fetchVideoLabelsBatch(body, ignoreServerCache = skipServerCache)
            }

        /** 查詢單一影片的整片標籤（共用 [fetchVideoLabelsBatch] 與 1 小時快取）。 */
        fun fetchVideoLabel(
            bvid: String,
            ignoreCache: Boolean = false,
        ): Result<List<VideoLabel>> {
            val trimmed = bvid.trim()
            if (trimmed.isEmpty()) return Result.success(emptyList())
            return fetchVideoLabelsBatch(listOf(trimmed), ignoreCache = ignoreCache)
                .map { it[trimmed].orEmpty() }
        }

        internal fun fetchVideoLabelsBatchWith(
            bvids: Collection<String>,
            ignoreCache: Boolean = false,
            fetcher: (requestBodyJson: String, ignoreServerCache: Boolean) -> Result<SponsorBlockServers.WriteResponse>,
        ): Result<Map<String, List<VideoLabel>>> {
            val normalizedIds = bvids.mapNotNull { it.trim().takeIf(String::isNotEmpty) }.distinct()
            if (normalizedIds.isEmpty()) return Result.success(emptyMap())

            val now = SponsorBlockServers.clock()
            val results = LinkedHashMap<String, List<VideoLabel>>(normalizedIds.size)
            val missingIds = mutableListOf<String>()

            synchronized(cacheLock) {
                for (id in normalizedIds) {
                    if (ignoreCache) {
                        videoLabelCache.remove(id)
                        missingIds += id
                    } else {
                        val cached = videoLabelCache[id]
                        if (cached != null && cached.expiresAt > now) {
                            results[id] = cached.labels
                        } else {
                            if (cached != null) videoLabelCache.remove(id)
                            missingIds += id
                        }
                    }
                }
            }

            if (missingIds.isEmpty()) return Result.success(results)

            for (chunk in missingIds.chunked(VIDEO_LABELS_BATCH_MAX_SIZE)) {
                val requestBody = JSONObject()
                    .put("videoIDs", JSONArray(chunk))
                    .toString()
                val response = fetcher(requestBody, ignoreCache).getOrElse { error ->
                    return Result.failure(error)
                }
                if (response.code != 200) {
                    return Result.failure(
                        IOException(response.body.trim().take(300).ifBlank { "HTTP ${response.code}" }),
                    )
                }
                val parsed = parseVideoLabelsBatch(response.body).getOrElse { error ->
                    return Result.failure(error)
                }
                val expiresAt = SponsorBlockServers.clock() + HASH_CACHE_TTL_MS
                synchronized(cacheLock) {
                    for (id in chunk) {
                        val labels = parsed[id].orEmpty()
                        videoLabelCache[id] = CachedVideoLabels(labels = labels, expiresAt = expiresAt)
                        results[id] = labels
                    }
                }
            }
            return Result.success(results)
        }

        internal fun parseVideoLabelsBatch(json: String): Result<Map<String, List<VideoLabel>>> = runCatching {
            val payload = JSONArray(json)
            val map = LinkedHashMap<String, List<VideoLabel>>(payload.length())
            for (index in 0 until payload.length()) {
                val entry = payload.optJSONObject(index) ?: continue
                val videoId = entry.optString("videoID").trim()
                if (videoId.isEmpty()) continue
                val segments = entry.optJSONArray("segments")
                val labels = if (segments == null) {
                    emptyList()
                } else {
                    buildList {
                        for (segIndex in 0 until segments.length()) {
                            segments.optJSONObject(segIndex)?.toVideoLabel()?.let(::add)
                        }
                    }
                }
                map[videoId] = labels
            }
            map
        }

        private fun JSONObject.toVideoLabel(): VideoLabel? {
            val category = optString("category").trim()
            if (category.isEmpty()) return null
            return VideoLabel(
                cid = optString("cid").trim(),
                category = category,
                uuid = optString("UUID").trim(),
                locked = optInt("locked"),
                votes = optInt("votes"),
                videoDuration = optInt("videoDuration"),
            )
        }

        /**
         * 參考 `BilibiliSponsorBlock/plugin` 的 `pickPreferredFullVideoCategory`：
         * 同一影片有多筆整片標籤時，群組子標籤（如 `aigc_*` / `aicg_*`）讓位給其他整片標籤。
         */
        fun preferredVideoLabel(labels: List<VideoLabel>, cid: String? = null): VideoLabel? {
            if (labels.isEmpty()) return null
            val matching = if (cid.isNullOrBlank()) {
                labels
            } else {
                labels.filter { it.cid.isBlank() || it.cid == cid }
            }
            if (matching.isEmpty()) return null
            return matching.firstOrNull { label ->
                ModuleSettings.sponsorBlockCategoryRecordKey(label.category) != "aigc"
            } ?: matching.first()
        }

        /**
         * 取得影片的全部片段（所有分類、所有動作類型），按 hash 前綴查詢並搭配 1 小時 TTL 快取。
         * 對齊 `BilibiliSponsorBlock/plugin`：HTTP 404 與合法 200 皆會快取，提交或投票後以
         * `ignoreCache = true` 搭配 `X-SKIP-CACHE: 1` 重新取得最新資料。
         */
        fun fetchVideoSegments(bvid: String, ignoreCache: Boolean = false): FetchResult {
            val targetBvid = bvid.trim()
            if (targetBvid.isEmpty()) return FetchResult(FetchStatus.FAILED, emptyList())
            val hashPrefix = targetBvid.sha256().take(HASH_PREFIX_LENGTH)
            val now = SponsorBlockServers.clock()

            if (ignoreCache) {
                synchronized(cacheLock) { hashResponseCache.remove(hashPrefix) }
            } else {
                val cached = synchronized(cacheLock) {
                    val entry = hashResponseCache[hashPrefix]
                    if (entry != null && entry.expiresAt > now) {
                        entry
                    } else {
                        if (entry != null) hashResponseCache.remove(hashPrefix)
                        null
                    }
                }
                if (cached != null) {
                    return decodeHashResponse(cached.statusCode, cached.body, targetBvid)
                }
            }

            val response = SponsorBlockServers.fetchHashSegments(hashPrefix, ignoreServerCache = ignoreCache)
                .getOrElse { return FetchResult(FetchStatus.FAILED, emptyList()) }
            val result = decodeHashResponse(response.code, response.body, targetBvid)
            if (response.code == 404 || (response.code == 200 && result.status != FetchStatus.FAILED)) {
                synchronized(cacheLock) {
                    hashResponseCache[hashPrefix] = CachedHashResponse(
                        statusCode = response.code,
                        body = response.body,
                        expiresAt = SponsorBlockServers.clock() + HASH_CACHE_TTL_MS,
                    )
                }
            }
            return result
        }

        internal fun decodeHashResponse(statusCode: Int, body: String, targetBvid: String): FetchResult = when {
            statusCode == 404 -> FetchResult(FetchStatus.NOT_FOUND, emptyList(), 404)
            statusCode !in 200..299 -> FetchResult(FetchStatus.FAILED, emptyList(), statusCode)
            body.isBlank() -> FetchResult(FetchStatus.EMPTY, emptyList(), statusCode)
            else -> parseSegments(body, targetBvid, statusCode)
        }

        internal fun parseSegments(json: String, targetBvid: String, statusCode: Int): FetchResult = try {
            val payload = JSONArray(json)
            var found: FetchResult? = null
            for (index in 0 until payload.length()) {
                val videoEntry = payload.optJSONObject(index) ?: continue
                if (videoEntry.optString("videoID") != targetBvid) continue
                val segments = videoEntry.optJSONArray("segments")?.toSegmentList().orEmpty().sortedBy { it.start }
                found = FetchResult(if (segments.isEmpty()) FetchStatus.EMPTY else FetchStatus.SUCCESS, segments, statusCode)
                break
            }
            // 伺服器有該 Hash Prefix 的資料，但列表中未包含此目標 BVID
            found ?: FetchResult(FetchStatus.VIDEO_NOT_IN_DB, emptyList(), statusCode)
        } catch (_: JSONException) {
            FetchResult(FetchStatus.FAILED, emptyList(), statusCode)
        }

        private fun JSONArray.toSegmentList(): List<Segment> = buildList {
            for (index in 0 until length()) optJSONObject(index)?.toSegment()?.let(::add)
        }

        private fun JSONObject.toSegment(): Segment? {
            val segmentArray = optJSONArray("segment") ?: return null
            if (segmentArray.length() < 2) return null
            val start = segmentArray.optDouble(0, Double.NaN)
            val end = segmentArray.optDouble(1, Double.NaN)
            if (!start.isFinite() || !end.isFinite() || end < start) return null
            return Segment(
                segment = floatArrayOf(start.toFloat(), end.toFloat()),
                cid = optString("cid"),
                uuid = optString("UUID"),
                category = optString("category"),
                actionType = optString("actionType", ACTION_SKIP),
                videoDuration = optInt("videoDuration"),
                locked = optInt("locked"),
                votes = optInt("votes"),
            )
        }

        /** 回報片段被跳過一次（`POST /api/viewedVideoSponsorTime?UUID=`），計入提交者貢獻。 */
        fun reportViewed(uuid: String) {
            if (uuid.isBlank()) return
            SponsorBlockServers.write { address ->
                val url = "$address/api/viewedVideoSponsorTime".toHttpUrl().newBuilder()
                    .addQueryParameter("UUID", uuid)
                    .build()
                SponsorBlockServers.requestBuilder(url.toString()).post(EMPTY_BODY).build()
            }
        }

        /** 提交片段（`POST /api/skipSegments`），欄位與官方擴充套件一致，含 BSB 的 `cid`。 */
        fun submit(
            bvid: String,
            cid: String,
            userId: String,
            videoDurationSec: Double,
            segments: List<NewSegment>,
        ): SubmitResult {
            val body = JSONObject()
                .put("videoID", bvid)
                .put("cid", cid)
                .put("userID", userId)
                .put("userAgent", "BBZQ/${io.github.bbzq.BuildConfig.RELEASE_NAME}")
                .put("videoDuration", videoDurationSec)
                .put("segments", JSONArray().apply {
                    segments.forEach { segment ->
                        put(
                            JSONObject()
                                .put("segment", JSONArray().put(segment.start).put(segment.end))
                                .put("category", segment.category)
                                .put("actionType", segment.actionType),
                        )
                    }
                })
                .toString()
                .toRequestBody(JSON_MEDIA_TYPE)
            return SponsorBlockServers.write { address ->
                SponsorBlockServers.requestBuilder("$address/api/skipSegments").post(body).build()
            }.fold(
                onSuccess = { response ->
                    if (response.isSuccessful) {
                        invalidateCacheForVideo(bvid)
                        val uuid = runCatching { JSONArray(response.body).optJSONObject(0)?.optString("UUID") }.getOrNull()
                        SubmitResult(true, response.code, uuid?.takeIf { it.isNotBlank() }, "提交成功")
                    } else {
                        SubmitResult(false, response.code, null, response.body.trim().take(300).ifBlank { "HTTP ${response.code}" })
                    }
                },
                onFailure = { SubmitResult(false, null, null, it.message ?: it.javaClass.simpleName) },
            )
        }

        /**
         * 對片段投票或改分類（`POST /api/voteOnSponsorTime`）。服務端對短於 minUserIDLength 的私人 ID
         * 會回 200 但不計票，呼叫端需事先提示。
         */
        fun vote(
            uuid: String,
            userId: String,
            type: VoteType? = null,
            category: String? = null,
            bvid: String? = null,
        ): SubmitResult {
            require((type == null) != (category == null)) { "vote needs either type or category" }
            val result = SponsorBlockServers.write { address ->
                val url = "$address/api/voteOnSponsorTime".toHttpUrl().newBuilder()
                    .addQueryParameter("UUID", uuid)
                    .addQueryParameter("userID", userId)
                    .apply {
                        if (type != null) addQueryParameter("type", type.code.toString())
                        if (category != null) addQueryParameter("category", category)
                    }
                    .build()
                SponsorBlockServers.requestBuilder(url.toString()).post(EMPTY_BODY).build()
            }.toSubmitResult(successMessage = "投票成功", duplicateMessage = "已经投过票了")
            if (result.success) {
                when (type) {
                    VoteType.DOWNVOTE -> markLocallyDownvoted(uuid)
                    VoteType.UPVOTE, VoteType.UNDO -> clearLocallyDownvoted(uuid)
                    null -> Unit
                }
                if (!bvid.isNullOrBlank()) {
                    invalidateCacheForVideo(bvid)
                }
            }
            return result
        }

        /** 設定使用者名（`POST /api/setUsername`）。服務端限制 64 字元、每分鐘一次、不得等於私人 ID。 */
        fun setUsername(userId: String, username: String): SubmitResult =
            SponsorBlockServers.write { address ->
                val url = "$address/api/setUsername".toHttpUrl().newBuilder()
                    .addQueryParameter("userID", userId)
                    .addQueryParameter("username", username)
                    .build()
                SponsorBlockServers.requestBuilder(url.toString()).post(EMPTY_BODY).build()
            }.toSubmitResult(successMessage = "用户名已更新")

        /** 以公開 ID 查詢貢獻者資訊（`GET /api/userInfo`），與官方擴充套件相同，不送出私人 ID。 */
        fun getUserInfo(publicUserId: String, ignoreServerCache: Boolean = false): Result<UserInfo> {
            val values = JSONArray(
                listOf("userName", "segmentCount", "viewCount", "minutesSaved", "vip", "warnings", "warningReason", "banned"),
            ).toString()
            return SponsorBlockServers.read { address ->
                val url = "$address/api/userInfo".toHttpUrl().newBuilder()
                    .addQueryParameter("publicUserID", publicUserId)
                    .addQueryParameter("values", values)
                    .build()
                SponsorBlockServers.requestBuilder(url.toString(), ignoreServerCache = ignoreServerCache).get().build()
            }.mapCatching { response ->
                if (!response.isSuccessful) throw IOException(response.body.trim().ifBlank { "HTTP ${response.code}" })
                val json = JSONObject(response.body)
                UserInfo(
                    userName = json.optString("userName"),
                    segmentCount = json.optInt("segmentCount"),
                    viewCount = json.optLong("viewCount"),
                    minutesSaved = json.optDouble("minutesSaved", 0.0),
                    vip = json.optBoolean("vip"),
                    warnings = json.optInt("warnings"),
                    warningReason = json.optString("warningReason"),
                    banned = json.optBoolean("banned"),
                )
            }
        }

        /** 公開 ID = 私人 ID 連續 5000 次 SHA-256（hex），與服務端 getHash 及官方擴充套件一致。 */
        fun publicUserId(privateUserId: String): String {
            var value = privateUserId
            repeat(PUBLIC_ID_HASH_TIMES) { value = value.sha256() }
            return value
        }

        private fun Result<SponsorBlockServers.WriteResponse>.toSubmitResult(
            successMessage: String,
            duplicateMessage: String? = null,
        ): SubmitResult = fold(
            onSuccess = { response ->
                when {
                    response.isSuccessful -> SubmitResult(true, response.code, null, successMessage)
                    response.code == 405 && duplicateMessage != null -> SubmitResult(false, 405, null, duplicateMessage)
                    else -> SubmitResult(false, response.code, null, response.body.trim().take(300).ifBlank { "HTTP ${response.code}" })
                }
            },
            onFailure = { SubmitResult(false, null, null, it.message ?: it.javaClass.simpleName) },
        )

        private val HEX_DIGITS = "0123456789abcdef".toCharArray()

        private fun String.sha256(): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(toByteArray())
            val out = CharArray(digest.size * 2)
            digest.forEachIndexed { index, byte ->
                val value = byte.toInt() and 0xFF
                out[index * 2] = HEX_DIGITS[value ushr 4]
                out[index * 2 + 1] = HEX_DIGITS[value and 0x0F]
            }
            return String(out)
        }
    }
}
