package com.v2camel.android.data.storage

import com.tencent.mmkv.MMKV
import com.v2camel.android.AppConfig
import com.v2camel.android.data.model.ProfileItem
import com.v2camel.android.data.model.RoutingPreset
import com.v2camel.android.data.model.RulesetItem
import com.v2camel.android.data.model.RunMode
import com.v2camel.android.data.model.SubscriptionItem
import com.v2camel.android.data.model.ThemePreference
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Multi-process MMKV storage shared safely between UI process and :daemon process.
 */
object StorageManager {

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private val mainKv: MMKV by lazy { MMKV.mmkvWithID("v2camel_main", MMKV.MULTI_PROCESS_MODE) }
    private val settingsKv: MMKV by lazy { MMKV.mmkvWithID("v2camel_settings", MMKV.MULTI_PROCESS_MODE) }
    private val pingKv: MMKV by lazy { MMKV.mmkvWithID("v2camel_pings", MMKV.MULTI_PROCESS_MODE) }

    // Keys
    private const val KEY_PROFILES = "profiles_v1"
    private const val KEY_SUBSCRIPTIONS = "subscriptions_v1"
    private const val KEY_ROUTING_RULES = "routing_rules_v1"
    private const val KEY_SELECTED_PROFILE_ID = "selected_profile_id"
    private const val KEY_SELECTED_SUB_ID = "selected_sub_id"

    // Usual Settings keys
    private const val PREF_THEME = "pref_theme"
    private const val PREF_ROUTING_PRESET = "pref_routing_preset"
    private const val PREF_PER_APP_ENABLED = "pref_per_app_enabled"
    private const val PREF_PER_APP_BYPASS = "pref_per_app_bypass"
    private const val PREF_PER_APP_PACKAGES = "pref_per_app_packages"
    private const val PREF_AUTO_START_BOOT = "pref_auto_start_boot"
    private const val PREF_AUTO_TEST_AFTER_SUB = "pref_auto_test_after_sub"
    private const val PREF_AUTO_SORT_AFTER_PING = "pref_auto_sort_after_ping"

    // Professional Settings keys
    private const val PREF_RUN_MODE = "pref_run_mode"
    private const val PREF_USE_HEV_TUN = "pref_use_hev_tun"
    private const val PREF_VPN_MTU = "pref_vpn_mtu"
    private const val PREF_IPV6_ENABLED = "pref_ipv6_enabled"
    private const val PREF_PREFER_IPV6 = "pref_prefer_ipv6"
    private const val PREF_BYPASS_LAN = "pref_bypass_lan"
    private const val PREF_SNIFFING_ENABLED = "pref_sniffing_enabled"
    private const val PREF_ROUTE_ONLY = "pref_route_only"
    private const val PREF_LOCAL_DNS = "pref_local_dns"
    private const val PREF_FAKE_DNS = "pref_fake_dns"
    private const val PREF_REMOTE_DNS = "pref_remote_dns"
    private const val PREF_DOMESTIC_DNS = "pref_domestic_dns"
    private const val PREF_VPN_DNS = "pref_vpn_dns"
    private const val PREF_DNS_VALIDATE_REGION = "pref_dns_validate_region"
    private const val PREF_DNS_SERVE_STALE = "pref_dns_serve_stale"
    private const val PREF_DNS_PARALLEL = "pref_dns_parallel"
    private const val PREF_DNS_HOSTS = "pref_dns_hosts"
    private const val PREF_DOMAIN_STRATEGY = "pref_domain_strategy"
    private const val PREF_SOCKS_PORT = "pref_socks_port"
    private const val PREF_PROXY_SHARING = "pref_proxy_sharing"
    private const val PREF_MUX_ENABLED = "pref_mux_enabled"
    private const val PREF_MUX_CONCURRENCY = "pref_mux_concurrency"
    private const val PREF_FRAGMENT_ENABLED = "pref_fragment_enabled"
    private const val PREF_FRAGMENT_PACKETS = "pref_fragment_packets"
    private const val PREF_FRAGMENT_LENGTH = "pref_fragment_length"
    private const val PREF_FRAGMENT_INTERVAL = "pref_fragment_interval"
    private const val PREF_DELAY_TEST_URL = "pref_delay_test_url"
    private const val PREF_IP_API_URL = "pref_ip_api_url"
    private const val PREF_PING_CONCURRENCY = "pref_ping_concurrency"
    private const val PREF_LOG_LEVEL = "pref_log_level"
    private const val PREF_SPEED_STATS_ENABLED = "pref_speed_stats_enabled"

    fun ensureDefaults() {
        val subs = getSubscriptions()
        if (subs.none { it.id == AppConfig.DEFAULT_SUBSCRIPTION_ID }) {
            saveSubscriptions(
                listOf(SubscriptionItem(id = AppConfig.DEFAULT_SUBSCRIPTION_ID, remarks = "Default")) + subs
            )
        }
    }

    // ---- Profiles ----
    fun getProfiles(): List<ProfileItem> {
        val raw = mainKv.decodeString(KEY_PROFILES) ?: return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(ProfileItem.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    fun saveProfiles(profiles: List<ProfileItem>) {
        mainKv.encode(KEY_PROFILES, json.encodeToString(ListSerializer(ProfileItem.serializer()), profiles))
    }

    fun getProfile(id: String?): ProfileItem? =
        if (id.isNullOrBlank()) null else getProfiles().firstOrNull { it.id == id }

    fun upsertProfile(profile: ProfileItem) {
        val list = getProfiles().toMutableList()
        val idx = list.indexOfFirst { it.id == profile.id }
        if (idx >= 0) list[idx] = profile else list.add(0, profile)
        saveProfiles(list)
        if (getSelectedProfileId().isNullOrBlank()) {
            setSelectedProfileId(profile.id)
        }
    }

    fun addProfiles(newProfiles: List<ProfileItem>) {
        if (newProfiles.isEmpty()) return
        val current = getProfiles().toMutableList()
        current.addAll(0, newProfiles)
        saveProfiles(current)
        if (getSelectedProfileId().isNullOrBlank()) {
            setSelectedProfileId(newProfiles.first().id)
        }
    }

    fun deleteProfile(id: String) {
        val updated = getProfiles().filterNot { it.id == id }
        saveProfiles(updated)
        pingKv.removeValueForKey(id)
        if (getSelectedProfileId() == id) {
            setSelectedProfileId(updated.firstOrNull()?.id)
        }
    }

    fun getSelectedProfileId(): String? = mainKv.decodeString(KEY_SELECTED_PROFILE_ID)
    fun setSelectedProfileId(id: String?) {
        if (id == null) mainKv.removeValueForKey(KEY_SELECTED_PROFILE_ID)
        else mainKv.encode(KEY_SELECTED_PROFILE_ID, id)
    }

    fun getSelectedSubId(): String = mainKv.decodeString(KEY_SELECTED_SUB_ID) ?: ""
    fun setSelectedSubId(id: String) = mainKv.encode(KEY_SELECTED_SUB_ID, id)

    // ---- Subscriptions ----
    fun getSubscriptions(): List<SubscriptionItem> {
        val raw = mainKv.decodeString(KEY_SUBSCRIPTIONS) ?: return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(SubscriptionItem.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    fun saveSubscriptions(items: List<SubscriptionItem>) {
        mainKv.encode(KEY_SUBSCRIPTIONS, json.encodeToString(ListSerializer(SubscriptionItem.serializer()), items))
    }

    fun upsertSubscription(item: SubscriptionItem) {
        val list = getSubscriptions().toMutableList()
        val idx = list.indexOfFirst { it.id == item.id }
        if (idx >= 0) list[idx] = item else list.add(item)
        saveSubscriptions(list)
    }

    fun deleteSubscription(id: String) {
        if (id == AppConfig.DEFAULT_SUBSCRIPTION_ID) return
        saveSubscriptions(getSubscriptions().filterNot { it.id == id })
        saveProfiles(getProfiles().filterNot { it.subscriptionId == id })
    }

    // ---- Routing Rules ----
    fun getRoutingRules(): List<RulesetItem> {
        val raw = mainKv.decodeString(KEY_ROUTING_RULES) ?: return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(RulesetItem.serializer()), raw)
        }.getOrDefault(emptyList())
    }

    fun saveRoutingRules(rules: List<RulesetItem>) {
        mainKv.encode(KEY_ROUTING_RULES, json.encodeToString(ListSerializer(RulesetItem.serializer()), rules))
    }

    // ---- Ping Results Cache ----
    fun setPingResult(profileId: String, delayMs: Long) {
        pingKv.encode(profileId, delayMs)
    }

    fun getPingResult(profileId: String): Long? =
        if (pingKv.containsKey(profileId)) pingKv.decodeLong(profileId, -1L) else null

    fun getAllPingResults(): Map<String, Long> {
        val map = mutableMapOf<String, Long>()
        pingKv.allKeys()?.forEach { key ->
            map[key] = pingKv.decodeLong(key, -1L)
        }
        return map
    }

    fun clearPingResults() = pingKv.clearAll()

    // ---- Usual Settings ----
    fun getThemePreference(): ThemePreference =
        runCatching { ThemePreference.valueOf(settingsKv.decodeString(PREF_THEME) ?: ThemePreference.SYSTEM.name) }
            .getOrDefault(ThemePreference.SYSTEM)
    fun setThemePreference(pref: ThemePreference) = settingsKv.encode(PREF_THEME, pref.name)

    fun getRoutingPreset(): RoutingPreset =
        runCatching { RoutingPreset.valueOf(settingsKv.decodeString(PREF_ROUTING_PRESET) ?: RoutingPreset.GLOBAL.name) }
            .getOrDefault(RoutingPreset.GLOBAL)
    fun setRoutingPreset(preset: RoutingPreset) = settingsKv.encode(PREF_ROUTING_PRESET, preset.name)

    fun isPerAppEnabled(): Boolean = settingsKv.decodeBool(PREF_PER_APP_ENABLED, false)
    fun setPerAppEnabled(v: Boolean) = settingsKv.encode(PREF_PER_APP_ENABLED, v)

    fun isPerAppBypassMode(): Boolean = settingsKv.decodeBool(PREF_PER_APP_BYPASS, true)
    fun setPerAppBypassMode(v: Boolean) = settingsKv.encode(PREF_PER_APP_BYPASS, v)

    fun getPerAppPackages(): Set<String> {
        val raw = settingsKv.decodeString(PREF_PER_APP_PACKAGES) ?: return emptySet()
        return runCatching {
            json.decodeFromString(SetSerializer(String.serializer()), raw)
        }.getOrDefault(emptySet())
    }
    fun setPerAppPackages(pkgs: Set<String>) {
        settingsKv.encode(PREF_PER_APP_PACKAGES, json.encodeToString(SetSerializer(String.serializer()), pkgs))
    }

    fun isAutoStartOnBoot(): Boolean = settingsKv.decodeBool(PREF_AUTO_START_BOOT, false)
    fun setAutoStartOnBoot(v: Boolean) = settingsKv.encode(PREF_AUTO_START_BOOT, v)

    fun isAutoTestAfterSub(): Boolean = settingsKv.decodeBool(PREF_AUTO_TEST_AFTER_SUB, true)
    fun setAutoTestAfterSub(v: Boolean) = settingsKv.encode(PREF_AUTO_TEST_AFTER_SUB, v)

    fun isAutoSortAfterPing(): Boolean = settingsKv.decodeBool(PREF_AUTO_SORT_AFTER_PING, false)
    fun setAutoSortAfterPing(v: Boolean) = settingsKv.encode(PREF_AUTO_SORT_AFTER_PING, v)

    // ---- Professional Settings ----
    fun getRunMode(): RunMode =
        runCatching { RunMode.valueOf(settingsKv.decodeString(PREF_RUN_MODE) ?: RunMode.VPN.name) }
            .getOrDefault(RunMode.VPN)
    fun setRunMode(mode: RunMode) = settingsKv.encode(PREF_RUN_MODE, mode.name)

    // Default false so Xray Native TUN works out-of-the-box without requiring NDK-compiled libhev-socks5-tunnel.so
    fun isUseHevTun(): Boolean = settingsKv.decodeBool(PREF_USE_HEV_TUN, false)
    fun setUseHevTun(v: Boolean) = settingsKv.encode(PREF_USE_HEV_TUN, v)

    fun getVpnMtu(): Int = settingsKv.decodeInt(PREF_VPN_MTU, AppConfig.DEFAULT_VPN_MTU).coerceIn(1280, 9000)
    fun setVpnMtu(mtu: Int) = settingsKv.encode(PREF_VPN_MTU, mtu.coerceIn(1280, 9000))

    fun isIpv6Enabled(): Boolean = settingsKv.decodeBool(PREF_IPV6_ENABLED, false)
    fun setIpv6Enabled(v: Boolean) = settingsKv.encode(PREF_IPV6_ENABLED, v)

    fun isPreferIpv6(): Boolean = settingsKv.decodeBool(PREF_PREFER_IPV6, false)
    fun setPreferIpv6(v: Boolean) = settingsKv.encode(PREF_PREFER_IPV6, v)

    fun isBypassLan(): Boolean = settingsKv.decodeBool(PREF_BYPASS_LAN, true)
    fun setBypassLan(v: Boolean) = settingsKv.encode(PREF_BYPASS_LAN, v)

    fun isSniffingEnabled(): Boolean = settingsKv.decodeBool(PREF_SNIFFING_ENABLED, true)
    fun setSniffingEnabled(v: Boolean) = settingsKv.encode(PREF_SNIFFING_ENABLED, v)

    fun isRouteOnly(): Boolean = settingsKv.decodeBool(PREF_ROUTE_ONLY, false)
    fun setRouteOnly(v: Boolean) = settingsKv.encode(PREF_ROUTE_ONLY, v)

    fun isLocalDnsEnabled(): Boolean = settingsKv.decodeBool(PREF_LOCAL_DNS, true)
    fun setLocalDnsEnabled(v: Boolean) = settingsKv.encode(PREF_LOCAL_DNS, v)

    fun isFakeDnsEnabled(): Boolean = settingsKv.decodeBool(PREF_FAKE_DNS, false)
    fun setFakeDnsEnabled(v: Boolean) = settingsKv.encode(PREF_FAKE_DNS, v)

    fun getRemoteDns(): String = settingsKv.decodeString(PREF_REMOTE_DNS)?.ifBlank { null } ?: AppConfig.DEFAULT_REMOTE_DNS
    fun setRemoteDns(v: String) = settingsKv.encode(PREF_REMOTE_DNS, v.trim())

    fun getDomesticDns(): String = settingsKv.decodeString(PREF_DOMESTIC_DNS)?.ifBlank { null } ?: AppConfig.DEFAULT_DOMESTIC_DNS
    fun setDomesticDns(v: String) = settingsKv.encode(PREF_DOMESTIC_DNS, v.trim())

    fun getVpnDns(): String = settingsKv.decodeString(PREF_VPN_DNS)?.ifBlank { null } ?: AppConfig.DEFAULT_VPN_DNS
    fun setVpnDns(v: String) = settingsKv.encode(PREF_VPN_DNS, v.trim())

    fun isDnsValidateRegion(): Boolean = settingsKv.decodeBool(PREF_DNS_VALIDATE_REGION, true)
    fun setDnsValidateRegion(v: Boolean) = settingsKv.encode(PREF_DNS_VALIDATE_REGION, v)

    fun isDnsServeStale(): Boolean = settingsKv.decodeBool(PREF_DNS_SERVE_STALE, false)
    fun setDnsServeStale(v: Boolean) = settingsKv.encode(PREF_DNS_SERVE_STALE, v)

    fun isDnsParallelQuery(): Boolean = settingsKv.decodeBool(PREF_DNS_PARALLEL, false)
    fun setDnsParallelQuery(v: Boolean) = settingsKv.encode(PREF_DNS_PARALLEL, v)

    fun getCustomDnsHosts(): String = settingsKv.decodeString(PREF_DNS_HOSTS) ?: ""
    fun setCustomDnsHosts(v: String) = settingsKv.encode(PREF_DNS_HOSTS, v)

    fun getDomainStrategy(): String = settingsKv.decodeString(PREF_DOMAIN_STRATEGY)?.ifBlank { null } ?: "IPIfNonMatch"
    fun setDomainStrategy(v: String) = settingsKv.encode(PREF_DOMAIN_STRATEGY, v)

    fun getSocksPort(): Int = settingsKv.decodeInt(PREF_SOCKS_PORT, AppConfig.DEFAULT_SOCKS_PORT).coerceIn(1024, 65535)
    fun setSocksPort(port: Int) = settingsKv.encode(PREF_SOCKS_PORT, port.coerceIn(1024, 65535))

    fun isProxySharingEnabled(): Boolean = settingsKv.decodeBool(PREF_PROXY_SHARING, false)
    fun setProxySharingEnabled(v: Boolean) = settingsKv.encode(PREF_PROXY_SHARING, v)

    fun isMuxEnabled(): Boolean = settingsKv.decodeBool(PREF_MUX_ENABLED, false)
    fun setMuxEnabled(v: Boolean) = settingsKv.encode(PREF_MUX_ENABLED, v)

    fun getMuxConcurrency(): Int = settingsKv.decodeInt(PREF_MUX_CONCURRENCY, 8).coerceIn(1, 128)
    fun setMuxConcurrency(v: Int) = settingsKv.encode(PREF_MUX_CONCURRENCY, v.coerceIn(1, 128))

    fun isFragmentEnabled(): Boolean = settingsKv.decodeBool(PREF_FRAGMENT_ENABLED, false)
    fun setFragmentEnabled(v: Boolean) = settingsKv.encode(PREF_FRAGMENT_ENABLED, v)

    fun getFragmentPackets(): String = settingsKv.decodeString(PREF_FRAGMENT_PACKETS)?.ifBlank { null } ?: "tlshello"
    fun setFragmentPackets(v: String) = settingsKv.encode(PREF_FRAGMENT_PACKETS, v.trim())

    fun getFragmentLength(): String = settingsKv.decodeString(PREF_FRAGMENT_LENGTH)?.ifBlank { null } ?: "50-100"
    fun setFragmentLength(v: String) = settingsKv.encode(PREF_FRAGMENT_LENGTH, v.trim())

    fun getFragmentInterval(): String = settingsKv.decodeString(PREF_FRAGMENT_INTERVAL)?.ifBlank { null } ?: "10-20"
    fun setFragmentInterval(v: String) = settingsKv.encode(PREF_FRAGMENT_INTERVAL, v.trim())

    fun getDelayTestUrl(): String = settingsKv.decodeString(PREF_DELAY_TEST_URL)?.ifBlank { null } ?: AppConfig.DEFAULT_DELAY_TEST_URL
    fun setDelayTestUrl(v: String) = settingsKv.encode(PREF_DELAY_TEST_URL, v.trim())

    fun getIpApiUrl(): String = settingsKv.decodeString(PREF_IP_API_URL)?.ifBlank { null } ?: AppConfig.DEFAULT_IP_API_URL
    fun setIpApiUrl(v: String) = settingsKv.encode(PREF_IP_API_URL, v.trim())

    fun getRealPingConcurrency(): Int = settingsKv.decodeInt(PREF_PING_CONCURRENCY, AppConfig.DEFAULT_REAL_PING_CONCURRENCY).coerceIn(1, 64)
    fun setRealPingConcurrency(v: Int) = settingsKv.encode(PREF_PING_CONCURRENCY, v.coerceIn(1, 64))

    fun getLogLevel(): String = settingsKv.decodeString(PREF_LOG_LEVEL)?.ifBlank { null } ?: "warning"
    fun setLogLevel(v: String) = settingsKv.encode(PREF_LOG_LEVEL, v)

    fun isSpeedStatsEnabled(): Boolean = settingsKv.decodeBool(PREF_SPEED_STATS_ENABLED, true)
    fun setSpeedStatsEnabled(v: Boolean) = settingsKv.encode(PREF_SPEED_STATS_ENABLED, v)
}
