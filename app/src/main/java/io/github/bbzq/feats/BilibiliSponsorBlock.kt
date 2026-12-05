package io.github.bbzq.feats

import java.io.IOException
import java.security.MessageDigest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * 空降助手片段查詢與貢獻者 API。介面與欄位依 BilibiliSponsorBlock 服務端
 * （SponsorBlockServer fork）原始碼實作；節點選擇見 [SponsorBlockServers]。
 */
class BilibiliSponsorBlock(
    private val bvid: String,
    private val cid: String,
    private val enabledCategories: Set<String>,
) {
    /** 播放時使用：只保留可跳過的片段，並依啟用分類與 cid 過濾。 */
    fun getSegments(): FetchResult {
        val result = fetchVideoSegments(bvid)
        return result.copy(segments = result.segments.filter(::isSkippableSegment))
            .markEmptyAfterFilter()
            .filterByCategories(enabledCategories)
            .filterByCid(cid)
    }

    private fun FetchResult.markEmptyAfterFilter(): FetchResult =
        if (status == FetchStatus.SUCCESS && segments.isEmpty()) copy(status = FetchStatus.EMPTY) else this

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

    companion object {
        const val ACTION_SKIP = "skip"
        const val ACTION_MUTE = "mute"
        const val ACTION_FULL = "full"
        const val ACTION_POI = "poi"
        private const val CATEGORY_JUMPSCARE = "jumpscare"
        private const val HASH_PREFIX_LENGTH = 4
        private const val PUBLIC_ID_HASH_TIMES = 5000
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val EMPTY_BODY = ByteArray(0).toRequestBody(null)

        /**
         * BBZQ 只做跳過：一般片段只處理 skip；驚嚇片段在服務端只允許 mute，
         * 不做靜音，改為直接跳過（使用者可在分類設定中關閉）。
         */
        fun isSkippableSegment(segment: Segment): Boolean =
            segment.actionType.equals(ACTION_SKIP, ignoreCase = true) ||
                (segment.category == CATEGORY_JUMPSCARE && segment.actionType.equals(ACTION_MUTE, ignoreCase = true))

        /**
         * 取得影片的全部片段（所有分類、所有動作類型），按 hash 前綴查詢以保護隱私。
         * 404 表示該節點沒有此前綴的資料，會再問下一個節點（不同主站資料可能不同）。
         */
        fun fetchVideoSegments(bvid: String): FetchResult {
            val targetBvid = bvid.trim()
            if (targetBvid.isEmpty()) return FetchResult(FetchStatus.FAILED, emptyList())
            val hashPrefix = targetBvid.sha256().take(HASH_PREFIX_LENGTH)
            var lastResult: FetchResult? = null
            for (address in SponsorBlockServers.readOrder()) {
                val result = try {
                    val request = SponsorBlockServers.requestBuilder("$address/api/skipSegments/$hashPrefix").get().build()
                    SponsorBlockServers.httpClient.newCall(request).execute().use { response ->
                        when {
                            response.code == 404 -> FetchResult(FetchStatus.NOT_FOUND, emptyList(), 404)
                            !response.isSuccessful -> FetchResult(FetchStatus.FAILED, emptyList(), response.code)
                            else -> {
                                val body = response.body.string()
                                if (body.isBlank()) FetchResult(FetchStatus.EMPTY, emptyList(), response.code)
                                else parseSegments(body, targetBvid, response.code)
                            }
                        }
                    }
                } catch (_: IOException) {
                    FetchResult(FetchStatus.FAILED, emptyList())
                }
                if (result.status == FetchStatus.FAILED) SponsorBlockServers.markFailure(address)
                else SponsorBlockServers.markSuccess(address)
                lastResult = result
                if (result.status != FetchStatus.FAILED && result.status != FetchStatus.NOT_FOUND) return result
            }
            return lastResult ?: FetchResult(FetchStatus.FAILED, emptyList())
        }

        private fun parseSegments(json: String, targetBvid: String, statusCode: Int): FetchResult = try {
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

        /** 回報片段被跳過一次（`POST /api/viewedVideoSponsorTime?UUID=`），計入提交者貢獻；鏡像不接受，只送主站。 */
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
        fun vote(uuid: String, userId: String, type: VoteType? = null, category: String? = null): SubmitResult {
            require((type == null) != (category == null)) { "vote needs either type or category" }
            return SponsorBlockServers.write { address ->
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
        fun getUserInfo(publicUserId: String): Result<UserInfo> {
            val values = JSONArray(
                listOf("userName", "segmentCount", "viewCount", "minutesSaved", "vip", "warnings", "warningReason", "banned"),
            ).toString()
            return SponsorBlockServers.read { address ->
                val url = "$address/api/userInfo".toHttpUrl().newBuilder()
                    .addQueryParameter("publicUserID", publicUserId)
                    .addQueryParameter("values", values)
                    .build()
                SponsorBlockServers.requestBuilder(url.toString()).get().build()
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
