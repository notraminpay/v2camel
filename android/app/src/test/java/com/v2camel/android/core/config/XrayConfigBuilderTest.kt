package com.v2camel.android.core.config

import com.v2camel.android.core.parser.SubscriptionHeaderParser
import com.v2camel.android.data.model.ConfigType
import com.v2camel.android.data.model.NetworkType
import com.v2camel.android.data.model.ProfileItem
import com.v2camel.android.data.model.RoutingPreset
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class XrayConfigBuilderTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `builds valid Xray runtime config with Native TUN, REALITY, and Iran bypass rules`() {
        val profile = ProfileItem(
            configType = ConfigType.VLESS,
            remarks = "DE-Reality",
            server = "de.example.com",
            serverPort = 443,
            password = "11111111-2222-3333-4444-555555555555",
            flow = "xtls-rprx-vision",
            network = NetworkType.TCP.wireValue,
            security = "reality",
            sni = "www.microsoft.com",
            publicKey = "PUBKEY",
            shortId = "abcd",
        )
        val options = XrayConfigBuilder.BuildOptions(
            useHevTun = false,
            routingPreset = RoutingPreset.BYPASS_IRAN,
            routingRules = RoutingPresets.rulesFor(RoutingPreset.BYPASS_IRAN),
            fragmentEnabled = true,
        )
        val rendered = XrayConfigBuilder.buildRuntimeConfig(profile, options)
        val root = json.parseToJsonElement(rendered).jsonObject

        assertNotNull(root["stats"])
        val inbounds = root["inbounds"]!!.jsonArray
        assertTrue(inbounds.any { it.jsonObject["protocol"]?.jsonPrimitive?.content == "tun" })

        val primaryOutbound = root["outbounds"]!!.jsonArray.first().jsonObject
        assertEquals("vless", primaryOutbound["protocol"]?.jsonPrimitive?.content)
        val stream = primaryOutbound["streamSettings"]!!.jsonObject
        assertEquals("reality", stream["security"]?.jsonPrimitive?.content)
        assertNotNull(stream["finalmask"]) // fragment injected
    }

    @Test
    fun `parses Subscription-Userinfo headers accurately`() {
        val info = SubscriptionHeaderParser.parse(
            userInfoHeader = "upload=1073741824; download=2147483648; total=10737418240; expire=1893456000",
            profileTitleHeader = "base64:VjJDYW1lbCBQcm8=",
            supportUrlHeader = "https://t.me/v2camel_support",
            webPageUrlHeader = "https://panel.example.com",
        )
        assertNotNull(info)
        info!!
        assertEquals(3L * 1024 * 1024 * 1024, info.usedBytes)
        assertEquals("V2Camel Pro", info.title)
        assertEquals(0.3f, info.usageFraction, 0.01f)
    }
}
