package io.github.bbzq.feats

import java.net.URI
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

/**
 * 空降助手（BilibiliSponsorBlock）伺服器目錄解析與匯入，格式對齊
 * `BilibiliSponsorBlock/plugin` 的 `src/config/serverImport.ts`。
 *
 * 預設來源：`https://nkbe.top/bilisponsorblock/servers.v4.json`（v4 目錄），
 * 同時相容舊版 v1（`servers.json`）、OTA（`nodes` / `data.nodes`）、JSON 陣列與純文字 URL。
 */
object SponsorBlockServerCatalog {
    const val COMMUNITY_SERVER_CONFIG_URL = "https://nkbe.top/bilisponsorblock/servers.v4.json"
    const val LEGACY_SERVER_CONFIG_URL = "https://nkbe.top/bilisponsorblock/servers.json"
    const val MAX_IMPORT_BYTES = 64 * 1024
    private const val MAX_URL_LENGTH = 2048

    enum class CatalogRole(val wireValue: String) {
        PRIMARY("primary"),
        MIRROR("mirror");

        companion object {
            fun fromWire(value: String?): CatalogRole =
                if (value.equals("primary", ignoreCase = true)) PRIMARY else MIRROR
        }
    }

    enum class NodeMode(val wireValue: String) {
        READ_WRITE("read-write"),
        UPSTREAM_FIRST("upstream-first"),
        READ_ONLY("read-only"),
        UNKNOWN("");

        val isWritableHint: Boolean
            get() = this == READ_WRITE || this == UPSTREAM_FIRST

        companion object {
            fun fromWire(value: String?): NodeMode = when (value?.trim()?.lowercase(Locale.ROOT)) {
                "read-write" -> READ_WRITE
                "upstream-first" -> UPSTREAM_FIRST
                "read-only" -> READ_ONLY
                else -> UNKNOWN
            }
        }
    }

    data class ServerNode(
        val url: String,
        val role: CatalogRole = CatalogRole.MIRROR,
        val mode: NodeMode = NodeMode.UNKNOWN,
        val region: String = "",
        val ipStack: String = "",
        val upstreamUrl: String = "",
        val providerName: String = "",
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("url", url)
            .put("role", role.wireValue)
            .put("mode", mode.wireValue)
            .put("region", region)
            .put("ipStack", ipStack)
            .put("upstreamUrl", upstreamUrl)
            .put("provider", JSONObject().put("name", providerName))
    }

    data class ParsedCatalog(
        val nodes: List<ServerNode>,
        val updatedAt: String = "",
        val schemaVersion: Int = 0,
        val sourceUrl: String = "",
    ) {
        val primary: String get() = nodes.firstOrNull()?.url.orEmpty()
        val addresses: List<String> get() = nodes.map { it.url }

        fun nodeFor(address: String): ServerNode? {
            val normalized = normalizeServerAddress(address) ?: return null
            return nodes.firstOrNull { it.url == normalized }
        }

        fun toJson(): String = JSONObject()
            .put("schemaVersion", if (schemaVersion > 0) schemaVersion else 4)
            .put("updatedAt", updatedAt)
            .put("source", sourceUrl)
            .put("servers", JSONArray().apply { nodes.forEach { put(it.toJson()) } })
            .toString()
    }

    /** 驗證並正規化 API 伺服器位址：僅接受 http/https、不含憑證/查詢/錨點、移除結尾斜線。 */
    fun normalizeServerAddress(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.length > MAX_URL_LENGTH) return null
        if (trimmed.any(Char::isWhitespace)) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "https" && scheme != "http") return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        if (!uri.rawUserInfo.isNullOrEmpty() || uri.rawQuery != null || uri.rawFragment != null) return null
        val defaultPort = if (scheme == "https") 443 else 80
        val portPart = if (uri.port > 0 && uri.port != defaultPort) ":${uri.port}" else ""
        val path = uri.rawPath.orEmpty().trimEnd('/')
        return "$scheme://${host.lowercase(Locale.ROOT)}$portPart$path"
    }

    /** 判斷輸入字串是否為遠端 JSON 設定檔 URL（副檔名為 `.json`）。 */
    fun isServerConfigUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.length > MAX_URL_LENGTH || trimmed.any(Char::isWhitespace)) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "https" && scheme != "http") return null
        if (uri.host.isNullOrBlank() || !uri.rawUserInfo.isNullOrEmpty()) return null
        val path = uri.rawPath.orEmpty().lowercase(Locale.ROOT)
        if (!path.endsWith(".json")) return null
        return trimmed
    }

    /**
     * 解析 v4 目錄、v1 `servers.json`、OTA `nodes`、JSON 陣列或空白/逗號分隔 URL 清單。
     */
    fun parseImportText(raw: String, sourceUrl: String = ""): ParsedCatalog? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
            obj.optJSONArray("servers")?.let { return parseV4Catalog(obj, it, sourceUrl) }
            if (obj.has("primary") && obj.opt("primary") is String) {
                return parseV1Catalog(obj, sourceUrl)
            }
            val otaNodes = obj.optJSONArray("nodes") ?: obj.optJSONObject("data")?.optJSONArray("nodes")
            if (otaNodes != null) {
                return parseOtaNodes(otaNodes, sourceUrl)
            }
            return null
        }

        if (trimmed.startsWith("[")) {
            val array = runCatching { JSONArray(trimmed) }.getOrNull() ?: return null
            val addresses = mutableListOf<String>()
            for (i in 0 until array.length()) {
                val item = array.opt(i) as? String ?: return null
                addresses += item
            }
            return buildSimpleCatalog(addresses, sourceUrl)
        }

        val tokens = trimmed.split(Regex("[\\s,]+")).filter { it.isNotBlank() }
        return buildSimpleCatalog(tokens, sourceUrl)
    }

    private fun parseV4Catalog(root: JSONObject, servers: JSONArray, sourceUrl: String): ParsedCatalog? {
        if (servers.length() == 0) return null
        val primaries = LinkedHashMap<String, ServerNode>()
        val mirrors = LinkedHashMap<String, ServerNode>()

        for (i in 0 until servers.length()) {
            val item = servers.optJSONObject(i) ?: return null
            val address = normalizeServerAddress(item.optString("url")) ?: return null
            val role = CatalogRole.fromWire(item.optString("role"))
            val mode = NodeMode.fromWire(item.optString("mode"))
            val region = item.optString("region").trim().take(32)
            val ipStack = item.optString("ipStack").trim().take(16)
            val upstream = normalizeServerAddress(item.optString("upstreamUrl")).orEmpty()
            val providerName = item.optJSONObject("provider")?.optString("name")?.trim()?.take(80).orEmpty()
                .ifBlank { item.optString("owner").trim().take(80) }

            val node = ServerNode(
                url = address,
                role = role,
                mode = mode,
                region = region,
                ipStack = ipStack,
                upstreamUrl = upstream,
                providerName = providerName,
            )

            when {
                role == CatalogRole.PRIMARY -> {
                    mirrors.remove(address)
                    if (address !in primaries) primaries[address] = node
                }
                address !in primaries && address !in mirrors -> {
                    mirrors[address] = node
                }
            }
        }

        val ordered = primaries.values.toList() + mirrors.values.toList()
        if (ordered.isEmpty()) return null
        return ParsedCatalog(
            nodes = ordered,
            updatedAt = root.optString("updatedAt").trim().take(32),
            schemaVersion = root.optInt("schemaVersion", 4),
            sourceUrl = sourceUrl.ifBlank { root.optString("source").trim() },
        )
    }

    private fun parseV1Catalog(root: JSONObject, sourceUrl: String): ParsedCatalog? {
        val primary = normalizeServerAddress(root.optString("primary")) ?: return null
        val nodes = LinkedHashMap<String, ServerNode>()
        nodes[primary] = ServerNode(url = primary, role = CatalogRole.PRIMARY, mode = NodeMode.READ_WRITE)
        if (root.has("mirrors")) {
            val mirrors = root.optJSONArray("mirrors") ?: return null
            for (i in 0 until mirrors.length()) {
                val raw = mirrors.opt(i) as? String ?: return null
                val addr = normalizeServerAddress(raw) ?: return null
                if (addr !in nodes) {
                    nodes[addr] = ServerNode(url = addr, role = CatalogRole.MIRROR, mode = NodeMode.UNKNOWN)
                }
            }
        }
        return ParsedCatalog(
            nodes = nodes.values.toList(),
            updatedAt = root.optString("updatedAt").trim().take(32),
            schemaVersion = root.optInt("schemaVersion", 1),
            sourceUrl = sourceUrl,
        )
    }

    private fun parseOtaNodes(otaNodes: JSONArray, sourceUrl: String): ParsedCatalog? {
        if (otaNodes.length() == 0) return null
        val nodes = LinkedHashMap<String, ServerNode>()
        for (i in 0 until otaNodes.length()) {
            val entry = otaNodes.optJSONObject(i) ?: return null
            val addr = normalizeServerAddress(entry.optString("address")) ?: return null
            val kind = entry.optString("kind")
            val role = if (kind.equals("primary", ignoreCase = true) || kind.equals("alias", ignoreCase = true)) {
                CatalogRole.PRIMARY
            } else {
                CatalogRole.MIRROR
            }
            if (addr !in nodes) {
                nodes[addr] = ServerNode(
                    url = addr,
                    role = role,
                    mode = if (role == CatalogRole.PRIMARY) NodeMode.READ_WRITE else NodeMode.UNKNOWN,
                )
            }
        }
        if (nodes.isEmpty()) return null
        return ParsedCatalog(nodes = nodes.values.toList(), sourceUrl = sourceUrl)
    }

    private fun buildSimpleCatalog(addresses: List<String>, sourceUrl: String): ParsedCatalog? {
        if (addresses.isEmpty()) return null
        val nodes = LinkedHashMap<String, ServerNode>()
        addresses.forEachIndexed { index, raw ->
            val addr = normalizeServerAddress(raw) ?: return null
            if (addr !in nodes) {
                nodes[addr] = ServerNode(
                    url = addr,
                    role = if (index == 0) CatalogRole.PRIMARY else CatalogRole.MIRROR,
                    mode = NodeMode.UNKNOWN,
                )
            }
        }
        if (nodes.isEmpty()) return null
        return ParsedCatalog(nodes = nodes.values.toList(), sourceUrl = sourceUrl)
    }

    /** 若使用者指定了優先節點，將其置於最前並保留既有中繼資料。 */
    fun applyPreferredPrimary(catalog: ParsedCatalog, preferredPrimary: String?): ParsedCatalog {
        val preferred = normalizeServerAddress(preferredPrimary) ?: return catalog
        val existing = catalog.nodes.firstOrNull { it.url == preferred }
        val head = existing ?: ServerNode(url = preferred, role = CatalogRole.PRIMARY, mode = NodeMode.UNKNOWN)
        val rest = catalog.nodes.filterNot { it.url == preferred }
        return catalog.copy(nodes = listOf(head) + rest)
    }

    /**
     * 內建離線兜底清單（同步自 https://nkbe.top/bilisponsorblock/servers.v4.json 2026-12-15 快照）。
     * 實際運作時會自動由 nkbe.top 背景更新並快取。
     */
    fun builtinFallbackCatalog(): ParsedCatalog = ParsedCatalog(
        schemaVersion = 4,
        updatedAt = "2026-12-15",
        sourceUrl = COMMUNITY_SERVER_CONFIG_URL,
        nodes = listOf(
            ServerNode("https://bsb.prts.cc", CatalogRole.PRIMARY, NodeMode.READ_WRITE, "SG", "All", "", "Re:BilibiliSponsorBlock"),
            ServerNode("https://bsb.mugendaimewtype.com", CatalogRole.PRIMARY, NodeMode.READ_WRITE, "Cloudflare", "All", "", "Re:BilibiliSponsorBlock"),
            ServerNode("https://120-25-171-215.sslip.io", CatalogRole.MIRROR, NodeMode.UPSTREAM_FIRST, "CN-GZ", "IPv4", "https://bsb.prts.cc", "RAINighty"),
            ServerNode("https://bsb.958008.xyz", CatalogRole.MIRROR, NodeMode.READ_WRITE, "Cloudflare", "All", "https://bsb.prts.cc", "nord-mirror-node"),
            ServerNode("https://bsb.nekoha149.dpdns.org", CatalogRole.MIRROR, NodeMode.READ_WRITE, "HK", "IPv4", "https://bsb.prts.cc", "Nekoha149"),
            ServerNode("https://bsb.yqu.moe", CatalogRole.MIRROR, NodeMode.READ_WRITE, "TW", "IPv4", "https://bsb.prts.cc", "Pzufhegfe"),
            ServerNode("https://bsb.9612306.xyz", CatalogRole.MIRROR, NodeMode.UPSTREAM_FIRST, "Cloudflare", "All", "https://bsb.prts.cc", "lanyi233"),
            ServerNode("https://eo.bsb.9612306.xyz", CatalogRole.MIRROR, NodeMode.UPSTREAM_FIRST, "EdgeOne", "All", "https://bsb.prts.cc", "lanyi233"),
            ServerNode("https://bsb.nkbe.top", CatalogRole.MIRROR, NodeMode.UPSTREAM_FIRST, "TW", "IPv6", "https://bsb.prts.cc", "NkBe"),
            ServerNode("https://bili.vps-hz2-ali.wzjer.com", CatalogRole.MIRROR, NodeMode.UPSTREAM_FIRST, "CN", "IPv4", "https://bsb.prts.cc", "JCdomt"),
            ServerNode("https://bsb.0doo.dev", CatalogRole.MIRROR, NodeMode.UPSTREAM_FIRST, "HK", "IPv4", "https://bsb.prts.cc", "ekishion"),
            ServerNode("https://bsbvc.nekoha149.dpdns.org", CatalogRole.MIRROR, NodeMode.READ_WRITE, "Vercel", "IPv4", "https://bsb.prts.cc", "Nekoha149"),
            ServerNode("https://bsb.konfan.cn", CatalogRole.MIRROR, NodeMode.UPSTREAM_FIRST, "CN", "All", "https://bsb.prts.cc", "Summer-Tail"),
            ServerNode("https://bsb.zengjt.com", CatalogRole.MIRROR, NodeMode.UPSTREAM_FIRST, "CN", "All", "https://bsb.prts.cc", "zengjt"),
            ServerNode("https://bsb.rhinelab.top", CatalogRole.MIRROR, NodeMode.UNKNOWN, "Aliyun-ESA-Global", "All", "https://bsb.prts.cc", "hsin"),
            ServerNode("https://bsb.wufeng.site", CatalogRole.MIRROR, NodeMode.UPSTREAM_FIRST, "Cloudflare", "All", "https://bsb.prts.cc", "wufeng5702"),
            ServerNode("https://bsb.cerha.cc.cd", CatalogRole.MIRROR, NodeMode.UPSTREAM_FIRST, "Cloudflare", "All", "https://bsb.prts.cc", "magicdan3688"),
        ),
    )
}
