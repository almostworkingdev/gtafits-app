package com.almostworkingdev.gtafits

import java.net.URI

enum class Tab { OUTFITS, STORES, MAP, MY_GAME }

/** What to do with a navigation: let the WebView load it, rewrite to the canonical host, hand it to another app, or drop it. */
enum class Route { ALLOW, REWRITE, EXTERNAL, BLOCK }

/** URL rules: what stays in the app, the one canonical host, and which tab a link belongs to. */
object Links {
    const val HOME = "https://gtafits.com"
    private val IN_APP_HOSTS = setOf("gtafits.com", "www.gtafits.com", "cdn.gtafits.com")
    // Google ad servers. Their full-screen ads can't render inside an app and leave a blurred, blank cover.
    private val AD_DOMAINS = listOf(
        "googlesyndication.com", "doubleclick.net", "googleadservices.com",
        "googletagservices.com", "adservice.google.com", "adtrafficquality.google",
    )
    private val SHARED_URL = Regex("""https?://(www\.)?gtafits\.com\S*""", RegexOption.IGNORE_CASE)

    private fun uri(url: String): URI? = try { URI(url) } catch (e: Exception) { null }

    fun isInApp(url: String): Boolean {
        val u = uri(url) ?: return false
        return u.scheme?.lowercase() in setOf("http", "https") && u.host?.lowercase() in IN_APP_HOSTS
    }

    /** localStorage is per origin, so www and http variants are folded into https://gtafits.com. */
    fun canonical(url: String): String {
        val u = uri(url) ?: return url
        val host = u.host?.lowercase() ?: return url
        if (host != "gtafits.com" && host != "www.gtafits.com") return url
        if (host == "gtafits.com" && u.scheme == "https") return url
        return URI("https", u.rawUserInfo, "gtafits.com", u.port, null, null, null).toString() +
            (u.rawPath ?: "") +
            (u.rawQuery?.let { "?$it" } ?: "") +
            (u.rawFragment?.let { "#$it" } ?: "")
    }

    fun needsRewrite(url: String): Boolean = canonical(url) != url

    fun isAd(url: String): Boolean {
        val host = uri(url)?.host?.lowercase() ?: return false
        return AD_DOMAINS.any { host == it || host.endsWith(".$it") }
    }

    /** True only for the origin where the userscript keeps its settings. */
    fun isSite(url: String?): Boolean = url != null && uri(url)?.host?.lowercase() == "gtafits.com"

    fun route(url: String, mainFrame: Boolean, gesture: Boolean, redirect: Boolean): Route {
        val web = uri(url)?.scheme?.lowercase() in setOf("http", "https")
        // Ad frames and scripts must not launch other apps without a tap.
        if (!web) return if (gesture) Route.EXTERNAL else Route.BLOCK
        if (!mainFrame) return Route.ALLOW
        if (!isInApp(url)) return Route.EXTERNAL
        // If the server itself redirects to www, accept it rather than loop forever.
        return if (needsRewrite(url) && !redirect) Route.REWRITE else Route.ALLOW
    }

    fun tabFor(url: String): Tab {
        val path = uri(url)?.path ?: return Tab.OUTFITS
        return when {
            path.startsWith("/stores") -> Tab.STORES
            path.startsWith("/map") -> Tab.MAP
            else -> Tab.OUTFITS
        }
    }

    fun extractGtafitsUrl(text: String?): String? =
        text?.let { SHARED_URL.find(it)?.value }
            ?.trimEnd(')', ']', '.', ',', '!', '?', ';', ':', '"', '\'')
            ?.let(::canonical)
}
