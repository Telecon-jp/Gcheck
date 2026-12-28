package com.telecon.gcheck

import com.telecon.gcheck.core.Parsers
import com.telecon.gcheck.core.StunWebRtcProbe
import com.telecon.gcheck.model.ProbeStatus
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class ParsersTest {

    @Test
    fun parseProxyUri_handlesHttpSocksAndInvalid() {
        val p1 = Parsers.parseProxyUri("127.0.0.1:7890")
        assertNotNull(p1)
        assertEquals("http://127.0.0.1:7890", p1!!.normalizedUrl)

        val p2 = Parsers.parseProxyUri("socks5h://192.168.1.50:10808")
        assertNotNull(p2)
        assertEquals("socks5://192.168.1.50:10808", p2!!.normalizedUrl)

        assertNull(Parsers.parseProxyUri("ftp://127.0.0.1:21"))
        assertNull(Parsers.parseProxyUri("not-a-proxy"))
        assertNull(Parsers.parseProxyUri(""))
    }

    @Test
    fun parseCfTrace_parsesFields() {
        val raw = "fl=123f\nh=claude.ai\nip=203.0.113.5\nloc=US\ncolo=SJC\nwarp=off\ntls=TLSv1.3\n"
        val trace = Parsers.parseCfTrace(raw)
        assertNotNull(trace)
        assertEquals("203.0.113.5", trace!!.ip)
        assertEquals("US", trace.loc)
        assertEquals("SJC", trace.colo)
        assertEquals("off", trace.warp)
    }

    @Test
    fun googleRegionFromLocation_mapsKnownDomains() {
        assertEquals("香港", Parsers.googleRegionFromLocation("https://www.google.com.hk/?hl=zh-CN")?.region)
        assertEquals("日本", Parsers.googleRegionFromLocation("https://www.google.co.jp/")?.region)
        assertEquals("全球（未被重定向）", Parsers.googleRegionFromLocation("https://www.google.com/")?.region)
        assertNull(Parsers.googleRegionFromLocation(""))
    }

    @Test
    fun parseYoutubePremiumHtml_detectsCnAndUs() {
        val cn = Parsers.parseYoutubePremiumHtml("""{"INNERTUBE_CONTEXT_GL":"CN"}""", "200")
        assertEquals(ProbeStatus.WARN, cn.status)
        assertEquals("CN", cn.gl)

        val us = Parsers.parseYoutubePremiumHtml("""{"INNERTUBE_CONTEXT_GL":"US"}""", "200")
        assertEquals(ProbeStatus.PASS, us.status)
        assertEquals("US", us.gl)

        val err = Parsers.parseYoutubePremiumHtml("error", "502")
        assertEquals(ProbeStatus.FAIL, err.status)
    }

    @Test
    fun analyzeRouteSplit_detectsConsistentDivergedAndMultiIp() {
        val same = Parsers.analyzeRouteSplit("1.1.1.1", "US", "1.1.1.1", "US", "1.1.1.1", "US")
        assertFalse(same.diverged)
        assertFalse(same.multiIp)
        assertEquals(ProbeStatus.PASS, same.status)

        val split = Parsers.analyzeRouteSplit("1.1.1.1", "US", "2.2.2.2", "HK", "3.3.3.3", "JP")
        assertTrue(split.diverged)
        assertEquals(ProbeStatus.WARN, split.status)

        val lb = Parsers.analyzeRouteSplit("1.1.1.1", "US", "1.1.1.2", "US", "1.1.1.1", "US")
        assertFalse(lb.diverged)
        assertTrue(lb.multiIp)
        assertEquals(ProbeStatus.WARN, lb.status)
    }

    @Test
    fun compareTimezoneAndLocale_detectsMatchAndMismatch() {
        val shanghai = TimeZone.getTimeZone("Asia/Shanghai")
        val same = Parsers.compareTimezoneAndLocale("Asia/Shanghai", "CN", shanghai, Locale.CHINA)
        assertEquals(ProbeStatus.PASS, same.status)

        val diff = Parsers.compareTimezoneAndLocale("America/Los_Angeles", "US", shanghai, Locale.CHINA)
        assertEquals(ProbeStatus.WARN, diff.status)
        assertTrue(diff.title.contains("跨时区差异"))
    }

    @Test
    fun parseSurgePolicyGroups_handlesStringsAndObjects() {
        val json = JSONObject(
            """{"AI":[{"name":"US-01"},{"name":"JP-02"}],"Final":["DIRECT","Proxy"]}"""
        )
        val groups = Parsers.parseSurgePolicyGroups(json)
        assertEquals(2, groups.size)
        val ai = groups.first { it.name == "AI" }
        assertEquals(listOf("US-01", "JP-02"), ai.all)
    }

    @Test
    fun stunParseMappedIp_decodesXorMappedIpv4() {
        val txId = ByteArray(12) { (it + 1).toByte() }
        // 目标 IP: 203.0.113.5 -> XOR magic cookie (0x21, 0x12, 0xA4, 0x42)
        val x0 = (203 xor 0x21).toByte()
        val x1 = (0 xor 0x12).toByte()
        val x2 = (113 xor 0xA4).toByte()
        val x3 = (5 xor 0x42).toByte()

        val resp = byteArrayOf(
            0x01, 0x01, // Binding Success Response
            0x00, 0x0C, // Message Length = 12 bytes (1 attribute)
            0x21, 0x12, 0xA4.toByte(), 0x42, // Magic Cookie
            *txId,
            0x00, 0x20, // XOR-MAPPED-ADDRESS
            0x00, 0x08, // Attribute Length = 8
            0x00, 0x01, // Reserved + IPv4 family
            0x00, 0x00, // XOR Port
            x0, x1, x2, x3
        )
        val ip = StunWebRtcProbe.parseMappedIp(resp, resp.size, txId)
        assertEquals("203.0.113.5", ip)
    }
}
