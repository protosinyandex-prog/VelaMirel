package app.velamirel.client.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.system.OsConstants
import app.velamirel.client.core.VelaAppRouteResolver
import app.velamirel.client.core.VelaNative
import java.net.InetAddress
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
            .apply()
        uidMatchCache.clear()
        cachedSettings = settings.copy(packages = cleanPkgs)
        applyToNative(context)
    }

    fun isEnabled(context: Context): Boolean {
        val s = cachedSettings ?: load(context)
        return s.enabled && s.host.isNotBlank() && s.port in 1..65535
    }

    fun applyToNative(context: Context) {
        val s = load(context)
        uidMatchCache.clear()
        VelaNative.setCustomUpstreamProxy(
            enabled = s.enabled && s.host.isNotBlank(),
            modeHttp = s.modeHttp,
            host = s.host,
            port = s.port,
            username = s.username,
            password = s.password,
        )
    }

    fun buildRouteResolver(context: Context): VelaAppRouteResolver {
        val appCtx = context.applicationContext
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val pm = appCtx.packageManager
        return VelaAppRouteResolver { srcIp, srcPort, dstIp, dstPort ->
            val s = cachedSettings ?: load(appCtx)
            if (!s.enabled || s.host.isBlank() || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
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
