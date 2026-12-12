package com.v2camel.android.core.parser

import com.v2camel.android.data.model.ConfigType
import com.v2camel.android.data.model.NetworkType
import com.v2camel.android.util.FormatUtil
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UriParserTest {

    @Test
    fun `parses and round-trips VLESS REALITY Vision URI`() {
        val uri = "vless://11111111-2222-3333-4444-555555555555@example.com:443" +
            "?type=tcp&security=reality&sni=www.microsoft.com&fp=chrome&pbk=PUBKEY123&sid=abcd&spx=%2F&flow=xtls-rprx-vision&encryption=none#Germany-01"
        val profile = UriParser.parseSingle(uri)
        assertNotNull(profile)
        profile!!
        assertEquals(ConfigType.VLESS, profile.configType)
        assertEquals("example.com", profile.server)
        assertEquals(443, profile.serverPort)
        assertEquals("11111111-2222-3333-4444-555555555555", profile.password)
        assertEquals("reality", profile.security)
        assertEquals("xtls-rprx-vision", profile.flow)
        assertEquals("PUBKEY123", profile.publicKey)
        assertEquals("abcd", profile.shortId)
        assertEquals("Germany-01", profile.remarks)

        val exported = UriParser.toUri(profile)
        val reparsed = UriParser.parseSingle(exported)
        assertNotNull(reparsed)
        assertEquals(profile.duplicateIdentity(), reparsed!!.duplicateIdentity())
    }

    @Test
    fun `parses VMess base64 JSON v2 QR format`() {
        val rawJson = """{"v":"2","ps":"NL-WS","add":"nl.example.com","port":"443","id":"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee","aid":"0","scy":"auto","net":"ws","type":"none","host":"cdn.example.com","path":"/ws","tls":"tls","sni":"cdn.example.com"}"""
        val uri = "vmess://" + FormatUtil.encodeBase64(rawJson)
        val profile = UriParser.parseSingle(uri)
        assertNotNull(profile)
        profile!!
        assertEquals(ConfigType.VMESS, profile.configType)
        assertEquals("NL-WS", profile.remarks)
        assertEquals(NetworkType.WS.wireValue, profile.network)
        assertEquals("/ws", profile.path)
        assertEquals("tls", profile.security)
    }

    @Test
    fun `parses Hysteria2 URI with salamander and port hopping`() {
        val uri = "hy2://secretpass@hy.example.com:8443?sni=hy.example.com&obfs=salamander&obfs-password=obfspw&mport=20000-30000&pinSHA256=deadbeef#FastHy2"
        val profile = UriParser.parseSingle(uri)
        assertNotNull(profile)
        profile!!
        assertEquals(ConfigType.HYSTERIA2, profile.configType)
        assertEquals("secretpass", profile.password)
        assertEquals("salamander", profile.obfs)
        assertEquals("obfspw", profile.obfsPassword)
        assertEquals("20000-30000", profile.portHopping)
        assertEquals("deadbeef", profile.pinnedCA256)
    }

    @Test
    fun `parses WireGuard INI conf file`() {
        val conf = """
            [Interface]
            PrivateKey = PRIVKEY=
            Address = 172.16.0.2/32
            DNS = 1.1.1.1
            MTU = 1280
            [Peer]
            PublicKey = PUBKEY=
            Endpoint = 162.159.192.1:2408
            Reserved = 1,2,3
        """.trimIndent()
        val batch = UriParser.parseBatch(conf)
        assertEquals(1, batch.profiles.size)
        val wg = batch.profiles.first()
        assertEquals(ConfigType.WIREGUARD, wg.configType)
        assertEquals("162.159.192.1", wg.server)
        assertEquals(2408, wg.serverPort)
        assertEquals(1280, wg.mtu)
        assertEquals("1,2,3", wg.reserved)
    }

    @Test
    fun `parses Shadowsocks SIP002 and Trojan`() {
        val ssCreds = FormatUtil.encodeBase64("2022-blake3-aes-256-gcm:key12345", true)
        val ss = UriParser.parseSingle("ss://$ssCreds@ss.example.com:8388#SS2022")
        assertNotNull(ss)
        assertEquals(ConfigType.SHADOWSOCKS, ss!!.configType)
        assertEquals("2022-blake3-aes-256-gcm", ss.method)

        val trojan = UriParser.parseSingle("trojan://mypw@tr.example.com:443#TrojanNode")
        assertNotNull(trojan)
        assertEquals(ConfigType.TROJAN, trojan!!.configType)
        assertEquals("tls", trojan.security)
    }

    @Test
    fun `parses base64 multi-line subscription body`() {
        val body = listOf(
            "trojan://p1@a.example.com:443#NodeA",
            "vless://11111111-2222-3333-4444-555555555555@b.example.com:443?type=xhttp&security=tls#NodeB"
        ).joinToString("\n")
        val batch = UriParser.parseBatch(FormatUtil.encodeBase64(body))
        assertEquals(2, batch.profiles.size)
        assertTrue(batch.profiles.any { it.remarks == "NodeB" && it.network == "xhttp" })
    }
}
