package com.almostworkingdev.gtafits

/**
 * Load state of one tab. A failed main-frame load still fires onPageFinished with the failed URL,
 * so "loaded" and "on site" must ignore it, or My game would read settings from an error page.
 */
class PageState {
    var loaded = false
        private set
    var failed = false
        private set

    fun started() {
        failed = false
    }

    fun error(mainFrame: Boolean) {
        if (mainFrame) failed = true
    }

    /** Returns true on the first successful load of a gtafits.com page. */
    fun finished(url: String): Boolean {
        if (failed || loaded || !Links.isSite(url)) return false
        loaded = true
        return true
    }

    fun onSite(currentUrl: String?): Boolean = loaded && !failed && Links.isSite(currentUrl)
}
