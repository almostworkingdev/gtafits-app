package com.almostworkingdev.gtafits

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Native app updates: compares the latest GitHub Release tag (v<versionCode>) with this build. */
object Updates {
    private const val API = "https://api.github.com/repos/almostworkingdev/gtafits-app/releases/latest"

    /** [apkUrl] is the release's .apk asset, null if it has none (then the release page is opened instead). */
    data class Release(val tag: String, val url: String, val apkUrl: String?)

    fun versionOf(tag: String): Int? = Regex("""v(\d+)""").matchEntire(tag)?.groupValues?.get(1)?.toIntOrNull()

    fun isNewer(tag: String, current: Int): Boolean = (versionOf(tag) ?: 0) > current

    fun apkName(tag: String) = "update-$tag.apk"

    /** Downloaded updates at or below the running version are leftovers to delete. */
    fun isStaleApk(name: String, current: Int): Boolean =
        (versionOf(name.removePrefix("update-").removeSuffix(".apk")) ?: 0) <= current

    fun parse(json: String): Release? = try {
        val o = JSONObject(json)
        val assets = o.optJSONArray("assets")
        val apk = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }
            .firstOrNull { it.optString("name").endsWith(".apk") }?.optString("browser_download_url")
        Release(o.getString("tag_name"), o.getString("html_url"), apk)
    } catch (e: Exception) {
        null
    }

    fun latest(): Release? = try {
        val c = URL(API).openConnection() as HttpURLConnection
        c.connectTimeout = 5000
        c.readTimeout = 5000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (c.responseCode == 200) parse(c.inputStream.bufferedReader().readText()) else null
        } finally {
            c.disconnect()
        }
    } catch (e: Exception) {
        null
    }
}
