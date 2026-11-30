package com.almostworkingdev.gtafits

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Native app updates: compares the latest GitHub Release tag (v<versionCode>) with this build. */
object Updates {
    private const val API = "https://api.github.com/repos/almostworkingdev/gtafits-app/releases/latest"

    data class Release(val tag: String, val url: String)

    fun versionOf(tag: String): Int? = Regex("""v(\d+)""").matchEntire(tag)?.groupValues?.get(1)?.toIntOrNull()

    fun isNewer(tag: String, current: Int): Boolean = (versionOf(tag) ?: 0) > current

    fun parse(json: String): Release? = try {
        val o = JSONObject(json)
        Release(o.getString("tag_name"), o.getString("html_url"))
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
