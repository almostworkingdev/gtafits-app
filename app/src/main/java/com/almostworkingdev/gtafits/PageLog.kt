package com.almostworkingdev.gtafits

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The last page errors (console errors, failed requests), shown in My game so bugs can be reported. */
object PageLog {
    private const val MAX = 60
    private val lines = ArrayDeque<String>()
    private val time = SimpleDateFormat("HH:mm:ss", Locale.US)

    @Synchronized fun add(line: String) {
        lines.addFirst("${time.format(Date())} ${line.take(300)}")
        while (lines.size > MAX) lines.removeLast()
    }

    @Synchronized fun all(): List<String> = lines.toList()

    @Synchronized fun clear() = lines.clear()
}
