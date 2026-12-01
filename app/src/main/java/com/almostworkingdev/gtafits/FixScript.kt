package com.almostworkingdev.gtafits

import java.io.File
import java.net.HttpURLConnection
import java.net.URL as JUrl

/** The fixes userscript: fetched from GitHub, checked, cached, with the bundled copy as fallback. */
object FixScript {
    const val URL =
        "https://raw.githubusercontent.com/almostworkingdev/gtafits-app/main/app/src/main/assets/gtafits-fixes.user.js"
    private const val MAX_BYTES = 1_048_576

    /** A broken download (error page, empty body) must never replace a working copy. */
    fun isValid(js: String?): Boolean =
        !js.isNullOrEmpty() && js.toByteArray().size < MAX_BYTES && js.contains("history.pushState")

    fun save(js: String, file: File): Boolean {
        if (!isValid(js)) return false
        // Unchanged: keep the file's date, so My game shows when the rules last changed.
        if (try { file.exists() && file.readText() == js } catch (e: Exception) { false }) return true
        val tmp = file.resolveSibling(file.name + ".tmp")
        return try {
            tmp.writeText(js)
            tmp.renameTo(file)
        } catch (e: Exception) {
            false
        } finally {
            tmp.delete()
        }
    }

    fun pick(cache: File, bundled: () -> String): String {
        val cached = try { if (cache.exists()) cache.readText() else null } catch (e: Exception) { null }
        return if (isValid(cached)) cached!! else bundled()
    }

    fun fetch(url: String = URL, timeoutMs: Int = 3000): String? = try {
        val c = JUrl(url).openConnection() as HttpURLConnection
        c.connectTimeout = timeoutMs
        c.readTimeout = timeoutMs
        try {
            if (c.responseCode == 200) c.inputStream.bufferedReader().readText() else null
        } finally {
            c.disconnect()
        }
    } catch (e: Exception) {
        null
    }
}
