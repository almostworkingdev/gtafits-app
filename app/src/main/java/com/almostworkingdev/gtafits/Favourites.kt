package com.almostworkingdev.gtafits

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/** Pages starred from the toolbar, kept on the phone as JSON, newest first. */
object Favourites {
    data class Fav(val url: String, val title: String)

    fun contains(list: List<Fav>, url: String): Boolean = list.any { it.url == Links.canonical(url) }

    fun toggle(list: List<Fav>, url: String, title: String): List<Fav> {
        val key = Links.canonical(url)
        if (contains(list, key)) return list.filter { it.url != key }
        val name = title.trim().ifEmpty { runCatching { URI(key).path }.getOrNull().orEmpty().ifEmpty { key } }
        return listOf(Fav(key, name)) + list
    }

    fun toJson(list: List<Fav>): String =
        JSONArray(list.map { JSONObject().put("url", it.url).put("title", it.title) }).toString()

    fun parse(json: String?): List<Fav> = try {
        val arr = JSONArray(json ?: "[]")
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val url = o.optString("url").ifEmpty { return@mapNotNull null }
            Fav(url, o.optString("title", url))
        }
    } catch (e: Exception) {
        emptyList()
    }
}
