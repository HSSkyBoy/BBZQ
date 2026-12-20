package io.github.bbzq.feats

import io.github.bbzq.feats.SponsorBlockServerCatalog.CatalogRole
import io.github.bbzq.feats.SponsorBlockServerCatalog.NodeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SponsorBlockServerCatalogTest {

    @Test
    fun parsesV4CatalogOrderingPrimariesFirstAndPreservingMetadata() {
        val json = """
            {
              "schemaVersion": 4,
              "updatedAt": "2026-12-15",
              "servers": [
                {
                  "url": "https://bsb.nkbe.top/",
                  "role": "mirror",
                  "mode": "upstream-first",
                  "region": "TW",
                  "ipStack": "IPv6",
                  "upstreamUrl": "https://bsb.prts.cc/",
                  "provider": { "name": "NkBe" }
                },
                {
                  "url": "https://bsb.prts.cc/",
                  "role": "primary",
                  "mode": "read-write",
                  "region": "SG",
                  "ipStack": "All",
                  "provider": { "name": "Re:BilibiliSponsorBlock" }
                },
                {
                  "url": "https://bsb.nkbe.top",
                  "role": "primary",
                  "mode": "read-write",
                  "region": "TW",
                  "ipStack": "All",
                  "provider": { "name": "NkBe Primary" }
                },
                {
                  "url": "https://ro.example.com",
                  "role": "mirror",
                  "mode": "read-only",
                  "region": "HK",
                  "ipStack": "IPv4"
                }
              ]
            }
        """.trimIndent()

        val parsed = SponsorBlockServerCatalog.parseImportText(
            json,
            sourceUrl = SponsorBlockServerCatalog.COMMUNITY_SERVER_CONFIG_URL,
        )
        assertNotNull(parsed)
        parsed!!

        assertEquals(4, parsed.schemaVersion)
        assertEquals("2026-12-15", parsed.updatedAt)
        assertEquals(SponsorBlockServerCatalog.COMMUNITY_SERVER_CONFIG_URL, parsed.sourceUrl)
        assertEquals(
            listOf("https://bsb.prts.cc", "https://bsb.nkbe.top", "https://ro.example.com"),
            parsed.addresses,
        )

        val upgraded = parsed.nodeFor("https://bsb.nkbe.top/")!!
        assertEquals(CatalogRole.PRIMARY, upgraded.role)
        assertEquals(NodeMode.READ_WRITE, upgraded.mode)
        assertEquals("NkBe Primary", upgraded.providerName)

        val readOnly = parsed.nodeFor("https://ro.example.com")!!
        assertEquals(CatalogRole.MIRROR, readOnly.role)
        assertEquals(NodeMode.READ_ONLY, readOnly.mode)

        val roundTripped = SponsorBlockServerCatalog.parseImportText(parsed.toJson())
        assertNotNull(roundTripped)
        assertEquals(parsed.addresses, roundTripped!!.addresses)
        assertEquals(parsed.updatedAt, roundTripped.updatedAt)
    }

    @Test
    fun parsesV1OtaArrayAndPlainTextFormats() {
        val v1 = SponsorBlockServerCatalog.parseImportText(
            """{"primary":"https://bsb.prts.cc/","mirrors":["https://bsb.nkbe.top","https://bsb.prts.cc"]}""",
        )!!
        assertEquals(listOf("https://bsb.prts.cc", "https://bsb.nkbe.top"), v1.addresses)
        assertEquals(CatalogRole.PRIMARY, v1.nodes[0].role)
        assertEquals(NodeMode.READ_WRITE, v1.nodes[0].mode)
        assertEquals(CatalogRole.MIRROR, v1.nodes[1].role)

        val ota = SponsorBlockServerCatalog.parseImportText(
            """{"data":{"nodes":[{"address":"https://a.example.com","kind":"primary"},{"address":"https://b.example.com","kind":"mirror"}]}}""",
        )!!
        assertEquals(listOf("https://a.example.com", "https://b.example.com"), ota.addresses)
        assertEquals(CatalogRole.PRIMARY, ota.nodes[0].role)
        assertEquals(CatalogRole.MIRROR, ota.nodes[1].role)

        val array = SponsorBlockServerCatalog.parseImportText("""["https://a.example.com/", "https://b.example.com"]""")!!
        assertEquals(listOf("https://a.example.com", "https://b.example.com"), array.addresses)

        val text = SponsorBlockServerCatalog.parseImportText("https://a.example.com, https://b.example.com\nhttps://a.example.com/")!!
        assertEquals(listOf("https://a.example.com", "https://b.example.com"), text.addresses)
    }

    @Test
    fun rejectsInvalidAddressesAndMalformedInputs() {
        assertNull(SponsorBlockServerCatalog.normalizeServerAddress("ftp://example.com"))
        assertNull(SponsorBlockServerCatalog.normalizeServerAddress("https://user:pass@example.com"))
        assertNull(SponsorBlockServerCatalog.normalizeServerAddress("https://example.com?a=1"))
        assertNull(SponsorBlockServerCatalog.normalizeServerAddress("https://example.com#frag"))
        assertNull(SponsorBlockServerCatalog.normalizeServerAddress("not a url"))
        assertEquals("https://example.com:8443/api", SponsorBlockServerCatalog.normalizeServerAddress("https://Example.COM:8443/api/"))
        assertEquals("https://example.com", SponsorBlockServerCatalog.normalizeServerAddress("https://example.com:443/"))

        assertEquals(
            "https://nkbe.top/bilisponsorblock/servers.v4.json",
            SponsorBlockServerCatalog.isServerConfigUrl("https://nkbe.top/bilisponsorblock/servers.v4.json"),
        )
        assertNull(SponsorBlockServerCatalog.isServerConfigUrl("https://bsb.prts.cc"))
        assertNull(SponsorBlockServerCatalog.parseImportText("{invalid"))
        assertNull(SponsorBlockServerCatalog.parseImportText("""{"servers":[]}"""))
        assertNull(SponsorBlockServerCatalog.parseImportText("""{"servers":[{"url":"ftp://bad.example.com"}]}"""))
    }

    @Test
    fun applyPreferredPrimaryPromotesExistingOrPrependsCustomNode() {
        val base = SponsorBlockServerCatalog.builtinFallbackCatalog()
        assertTrue(base.addresses.contains("https://bsb.nkbe.top"))

        val promoted = SponsorBlockServerCatalog.applyPreferredPrimary(base, "https://bsb.nkbe.top/")
        assertEquals("https://bsb.nkbe.top", promoted.primary)
        assertEquals("NkBe", promoted.nodes.first().providerName)
        assertEquals(base.nodes.size, promoted.nodes.size)

        val custom = SponsorBlockServerCatalog.applyPreferredPrimary(base, "https://custom.example.com/")
        assertEquals("https://custom.example.com", custom.primary)
        assertEquals(CatalogRole.PRIMARY, custom.nodes.first().role)
        assertEquals(base.nodes.size + 1, custom.nodes.size)
    }
}
