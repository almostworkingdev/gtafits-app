package com.almostworkingdev.gtafits

import java.net.HttpURLConnection
import java.net.URL

/**
 * Native app updates: compares the latest GitHub Release tag (v<versionCode>) with this build.
 * Uses the github.com "latest release" redirect, not api.github.com: the API allows only 60
 * unauthenticated requests an hour per IP, and phones on mobile data share IPs.
 */
object Updates {
    private const val REPO = "https://github.com/almostworkingdev/gtafits-app"
    private val TAG_URL = Regex("""^${Regex.escape(REPO)}/releases/tag/(v\d+)$""")

    data class Release(val tag: String, val url: String, val apkUrl: String?)

    fun versionOf(tag: String): Int? = Regex("""v(\d+)""").matchEntire(tag)?.groupValues?.get(1)?.toIntOrNull()

    fun isNewer(tag: String, current: Int): Boolean = (versionOf(tag) ?: 0) > current

    fun apkName(tag: String) = "update-$tag.apk"

    /** Downloaded updates at or below the running version are leftovers to delete. */
    fun isStaleApk(name: String, current: Int): Boolean =
        (versionOf(name.removePrefix("update-").removeSuffix(".apk")) ?: 0) <= current

    /** Builds the release from where /releases/latest redirects to. Every release carries gtafits.apk (see build.yml). */
    fun fromLocation(location: String?): Release? {
        val tag = location?.let { TAG_URL.matchEntire(it) }?.groupValues?.get(1) ?: return null
        return Release(tag, "$REPO/releases/tag/$tag", "$REPO/releases/download/$tag/gtafits.apk")
    }

    /** The failure message says why, so "Couldn't check for updates" can be diagnosed. */
    fun latest(): Result<Release> = runCatching {
        val c = URL("$REPO/releases/latest").openConnection() as HttpURLConnection
        c.instanceFollowRedirects = false
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        try {
            val code = c.responseCode
            fromLocation(c.getHeaderField("Location")) ?: error("GitHub answered $code")
        } finally {
            c.disconnect()
        }
    }
}
