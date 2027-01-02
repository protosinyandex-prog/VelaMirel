package app.velamirel.client.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.system.OsConstants
import app.velamirel.client.core.VelaAppRouteResolver
import app.velamirel.client.core.VelaNative
import java.net.InetAddress
import java.util.Calendar
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

data class CustomProxySettings(
    val enabled: Boolean = false,
    val modeHttp: Boolean = true,
    val host: String = "",
    val port: Int = 8000,
    val username: String = "",
    val password: String = "",
    val packages: Set<String> = CustomProxyConfig.DEFAULT_GOOGLE_PACKAGES,
    val protocol: String = "proxy6_http",
    val xrayUri: String = "",
    val quotaEnabled: Boolean = true,
    val quotaLimitGb: Int = 50,
    val ruDirectOnly: Boolean = true,
)

object CustomProxyConfig {
    private const val PREFS = "vela_custom_proxy"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_MODE_HTTP = "mode_http"
    private const val KEY_HOST = "host"
    private const val KEY_PORT = "port"
    private const val KEY_USER = "username"
    private const val KEY_PASS = "password"
    private const val KEY_PACKAGES = "packages"
    private const val KEY_PROTOCOL = "protocol"
    private const val KEY_XRAY_URI = "xray_uri"
    private const val KEY_QUOTA_ENABLED = "quota_enabled"
    private const val KEY_QUOTA_LIMIT_GB = "quota_limit_gb"
    private const val KEY_RU_DIRECT_ONLY = "ru_direct_only"
    private const val KEY_MOBILE_BYTES = "mobile_bytes"
    private const val KEY_MOBILE_MONTH = "mobile_month"
    val PROTOCOL_OPTIONS = listOf(
        "proxy6_http" to "Proxy6 HTTP",
        "proxy6_socks5" to "Proxy6 SOCKS5",
        "vless" to "VLESS (Xray)",
        "vmess" to "VMess (Xray)",
        "trojan" to "Trojan (Xray)",
        "ss" to "Shadowsocks (Xray)",
        "hy2" to "Hysteria 2 (Xray)",
    )
    fun isXrayProtocol(p: String) = p != "proxy6_http" && p != "proxy6_socks5"

    val EXCLUDED_YOUTUBE = setOf(
        "com.google.android.youtube",
        "com.google.android.apps.youtube.music",
        "com.google.android.youtube.tv",
    )

    val DEFAULT_GOOGLE_PACKAGES = linkedSetOf(
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.vending",
        "com.google.android.googlequicksearchbox",
        "com.google.android.gm",
        "com.google.android.apps.maps",
        "com.google.android.apps.photos",
        "com.google.android.apps.docs",
        "com.google.android.apps.bard",
        "com.google.android.apps.translate",
        "com.google.android.keep",
        "com.google.android.calendar",
        "com.google.android.apps.messaging",
        "com.google.android.dialer",
        "com.google.android.inputmethod.latin",
        "com.android.chrome",
    )

    @Volatile
    private var cachedSettings: CustomProxySettings? = null
    private val uidMatchCache = ConcurrentHashMap<Int, Boolean>()

    fun load(context: Context): CustomProxySettings {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val rawPkgs = prefs.getString(KEY_PACKAGES, null)
        val pkgs = if (rawPkgs.isNullOrBlank()) {
            DEFAULT_GOOGLE_PACKAGES
        } else {
            rawPkgs.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && it !in EXCLUDED_YOUTUBE }
                .toCollection(linkedSetOf())
        }
        return CustomProxySettings(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            modeHttp = prefs.getBoolean(KEY_MODE_HTTP, true),
            host = prefs.getString(KEY_HOST, "").orEmpty().trim(),
            port = prefs.getInt(KEY_PORT, 8000).coerceIn(1, 65535),
            username = prefs.getString(KEY_USER, "").orEmpty(),
            password = prefs.getString(KEY_PASS, "").orEmpty(),
            packages = pkgs,
            protocol = prefs.getString(KEY_PROTOCOL, null) ?: if (prefs.getBoolean(KEY_MODE_HTTP, true)) "proxy6_http" else "proxy6_socks5",
            xrayUri = prefs.getString(KEY_XRAY_URI, "").orEmpty().trim(),
            quotaEnabled = prefs.getBoolean(KEY_QUOTA_ENABLED, true),
            quotaLimitGb = prefs.getInt(KEY_QUOTA_LIMIT_GB, 50).coerceIn(1, 999),
            ruDirectOnly = prefs.getBoolean(KEY_RU_DIRECT_ONLY, true),
        ).also { cachedSettings = it }
    }

    fun save(context: Context, settings: CustomProxySettings) {
        val cleanPkgs = settings.packages
            .map { it.trim() }
            .filter { it.isNotEmpty() && it !in EXCLUDED_YOUTUBE }
            .toSet()
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, settings.enabled)
            .putBoolean(KEY_MODE_HTTP, settings.modeHttp)
            .putString(KEY_HOST, settings.host.trim())
            .putInt(KEY_PORT, settings.port.coerceIn(1, 65535))
            .putString(KEY_USER, settings.username)
            .putString(KEY_PASS, settings.password)
            .putString(KEY_PACKAGES, cleanPkgs.joinToString("\n"))
            .putString(KEY_PROTOCOL, settings.protocol)
            .putString(KEY_XRAY_URI, settings.xrayUri.trim())
            .putBoolean(KEY_QUOTA_ENABLED, settings.quotaEnabled)
            .putInt(KEY_QUOTA_LIMIT_GB, settings.quotaLimitGb.coerceIn(1, 999))
            .putBoolean(KEY_RU_DIRECT_ONLY, settings.ruDirectOnly)
            .apply()
        uidMatchCache.clear()
        cachedSettings = settings.copy(packages = cleanPkgs)
        applyToNative(context)
    }

    fun isEnabled(context: Context): Boolean {
        val s = cachedSettings ?: load(context)
        return s.enabled && (if (isXrayProtocol(s.protocol)) s.xrayUri.isNotBlank() else s.host.isNotBlank() && s.port in 1..65535)
    }

    fun applyToNative(context: Context) {
        val s = load(context)
        uidMatchCache.clear()
        VelaNative.setCustomUpstreamProxy(
            enabled = s.enabled && !isXrayProtocol(s.protocol) && s.host.isNotBlank(),
            modeHttp = s.modeHttp,
            host = s.host,
            port = s.port,
            username = s.username,
            password = s.password,
        )
    }

    private fun currentMonthKey(): String { val c = Calendar.getInstance(); return "%04d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1) }
    fun getMobileUsedBytes(ctx: Context): Long { val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE); val m = currentMonthKey(); if (p.getString(KEY_MOBILE_MONTH, null) != m) { p.edit().putString(KEY_MOBILE_MONTH, m).putLong(KEY_MOBILE_BYTES, 0L).apply(); return 0L }; return p.getLong(KEY_MOBILE_BYTES, 0L) }
    fun recordMobileBytes(ctx: Context, delta: Long) { if (delta <= 0L) return; val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE); val cur = getMobileUsedBytes(ctx); p.edit().putString(KEY_MOBILE_MONTH, currentMonthKey()).putLong(KEY_MOBILE_BYTES, cur + delta).apply() }
    fun resetMobileUsedBytes(ctx: Context) { ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MOBILE_MONTH, currentMonthKey()).putLong(KEY_MOBILE_BYTES, 0L).apply() }
    fun formatQuotaStatus(ctx: Context): String { val s = cachedSettings ?: load(ctx); val usedGb = getMobileUsedBytes(ctx) / (1024.0 * 1024.0 * 1024.0); val lim = s.quotaLimitGb.coerceAtLeast(1); val pct = (usedGb / lim * 100.0).toInt(); val warn = if (pct >= 100) " (ЛИМИТ!)" else if (pct >= 95) " (≥95%)" else if (pct >= 80) " (≥80%)" else ""; return "Зарубежный LTE за ${currentMonthKey()}: %.2f / %d ГБ (%d%%)%s".format(usedGb, lim, pct, warn) }

    fun buildRouteResolver(context: Context): VelaAppRouteResolver {
        val appCtx = context.applicationContext
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val pm = appCtx.packageManager
        return VelaAppRouteResolver { srcIp, srcPort, dstIp, dstPort ->
            val s = cachedSettings ?: load(appCtx)
            if (!s.enabled || isXrayProtocol(s.protocol) || s.host.isBlank() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                return@VelaAppRouteResolver 0
            }
            val srcAddr = InetSocketAddress(intToInet4(srcIp), srcPort and 0xFFFF)
            val dstAddr = InetSocketAddress(intToInet4(dstIp), dstPort and 0xFFFF)
            val uid = runCatching {
                cm.getConnectionOwnerUid(OsConstants.IPPROTO_TCP, srcAddr, dstAddr)
            }.getOrDefault(-1)
            if (uid <= 0) return@VelaAppRouteResolver 0

            val hit = uidMatchCache.getOrPut(uid) {
                val pkgs = runCatching { pm.getPackagesForUid(uid) }.getOrNull() ?: return@getOrPut false
                if (pkgs.any { it in EXCLUDED_YOUTUBE }) return@getOrPut false
                pkgs.any { it in s.packages }
            }
            if (hit) 1 else 0
        }
    }

    private fun intToInet4(ip: Int): InetAddress {
        val b = byteArrayOf(
            ((ip ushr 24) and 0xFF).toByte(),
            ((ip ushr 16) and 0xFF).toByte(),
            ((ip ushr 8) and 0xFF).toByte(),
            (ip and 0xFF).toByte(),
        )
        return InetAddress.getByAddress(b)
    }
}
