package com.almostworkingdev.gtafits

import org.json.JSONArray
import org.json.JSONObject

/** Reads and writes the userscript's own localStorage keys, so the page and My game never disagree. */
object SettingsJs {
    const val SETTINGS = "gfp:settings"
    const val FOUND = "gfp:found"
    const val READ = "JSON.stringify([localStorage.getItem('gfp:settings'), localStorage.getItem('gfp:found')])"

    fun write(key: String, json: String): String =
        "localStorage.setItem(${JSONObject.quote(key)},${JSONObject.quote(json)})"

    /** evaluateJavascript returns a JSON-encoded string, so it is decoded twice. Anything odd gives empty objects. */
    fun parseRead(result: String?): Pair<JSONObject, JSONObject> = try {
        val arr = JSONArray(JSONArray("[$result]").getString(0))
        obj(arr.opt(0)) to obj(arr.opt(1))
    } catch (e: Exception) {
        JSONObject() to JSONObject()
    }

    private fun obj(v: Any?): JSONObject =
        (v as? String)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
}
