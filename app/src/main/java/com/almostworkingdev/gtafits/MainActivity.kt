package com.almostworkingdev.gtafits

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity(), WebTab.Host {

    @Volatile private var ready = false
    private val tabs = LinkedHashMap<Tab, WebTab>()
    private var myGame: View? = null
    private var current = Tab.OUTFITS
    private var pendingUpload: ValueCallback<Array<Uri>>? = null

    private lateinit var toolbar: MaterialToolbar
    private lateinit var progress: LinearProgressIndicator
    private lateinit var container: FrameLayout
    private lateinit var nav: BottomNavigationView

    private val navIds = mapOf(
        Tab.OUTFITS to R.id.nav_outfits,
        Tab.STORES to R.id.nav_stores,
        Tab.MAP to R.id.nav_map,
        Tab.MY_GAME to R.id.nav_my_game,
    )

    private val chooser = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        // Always complete the callback (null on cancel), or the page never offers upload again.
        pendingUpload?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data))
        pendingUpload = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { !ready }
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        toolbar = findViewById(R.id.toolbar)
        progress = findViewById(R.id.progress)
        container = findViewById(R.id.container)
        nav = findViewById(R.id.nav)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, ime.bottom)
            insets
        }

        toolbar.setOnMenuItemClickListener {
            tabs[current]?.webView?.reload()
            true
        }
        nav.setOnItemSelectedListener { item ->
            navIds.entries.firstOrNull { it.value == item.itemId }?.let { show(it.key) }
            true
        }
        nav.setOnItemReselectedListener { tabs[current]?.webView?.scrollTo(0, 0) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val web = tabs[current]?.webView
                when {
                    web != null && web.canGoBack() -> web.goBack()
                    current != Tab.OUTFITS -> select(Tab.OUTFITS)
                    else -> finish()
                }
            }
        })

        val saved = savedInstanceState
        thread {
            val script = loadFixScript()
            runOnUiThread { if (!isDestroyed) setup(script, saved) }
        }
    }

    /** Fresh copy from GitHub if it arrives within 3 s, else the last good copy, else the bundled one. */
    private fun loadFixScript(): String {
        val cache = File(filesDir, "fixes.js")
        val pool = Executors.newSingleThreadExecutor()
        val download = pool.submit<String?> { FixScript.fetch() }
        try {
            download.get(3000, TimeUnit.MILLISECONDS)?.let { FixScript.save(it, cache) }
        } catch (e: Exception) {
            download.cancel(true)
        } finally {
            pool.shutdownNow()
        }
        return FixScript.pick(cache) { assets.open("gtafits-fixes.user.js").bufferedReader().use { it.readText() } }
    }

    private fun setup(script: String, saved: Bundle?) {
        val starts = mapOf(
            Tab.OUTFITS to "${Links.HOME}/outfits",
            Tab.STORES to "${Links.HOME}/stores",
            Tab.MAP to "${Links.HOME}/map",
        )
        for ((tab, url) in starts) {
            val web = WebTab(this, tab, url, script, this)
            web.restore(saved?.getBundle(tab.name))
            web.visibility = View.GONE
            container.addView(web, FrameLayout.LayoutParams(-1, -1))
            tabs[tab] = web
        }
        myGame = createMyGame().also {
            it.visibility = View.GONE
            container.addView(it, FrameLayout.LayoutParams(-1, -1))
        }
        val first = saved?.getString("current")?.let { runCatching { Tab.valueOf(it) }.getOrNull() } ?: Tab.OUTFITS
        tabs.getValue(Tab.OUTFITS).ensureLoaded()
        select(first)
        ready = true
        handle(intent)
    }

    private fun createMyGame(): View = MyGameView(this)

    fun webTabs(): List<WebTab> = tabs.values.toList()

    /** Switches tab and keeps the bottom bar in sync. */
    fun select(tab: Tab) {
        if (nav.selectedItemId != navIds.getValue(tab)) nav.selectedItemId = navIds.getValue(tab) else show(tab)
    }

    private fun show(tab: Tab) {
        current = tab
        for ((t, w) in tabs) w.visibility = if (t == tab) View.VISIBLE else View.GONE
        myGame?.visibility = if (tab == Tab.MY_GAME) View.VISIBLE else View.GONE
        if (tab == Tab.MY_GAME) (myGame as? MyGameView)?.refresh()
        val web = tabs[tab]
        web?.ensureLoaded()
        toolbar.title = web?.title?.ifEmpty { null } ?: if (tab == Tab.MY_GAME) "My game" else getString(R.string.app_name)
        toolbar.menu.findItem(R.id.action_refresh)?.isVisible = web != null
        progress.visibility = View.INVISIBLE
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (ready) handle(intent)
    }

    /** Opens a gtafits link shared or tapped in another app, in the tab it belongs to. */
    private fun handle(intent: Intent?) {
        val url = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> Links.extractGtafitsUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
            else -> null
        } ?: return
        if (!Links.isInApp(url)) return
        val tab = Links.tabFor(url)
        select(tab)
        tabs.getValue(tab).open(url)
        intent?.action = null // don't reopen it on recreation
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("current", current.name)
        for ((tab, web) in tabs) outState.putBundle(tab.name, Bundle().also { web.webView.saveState(it) })
    }

    override fun onTitle(tab: Tab, title: String) {
        if (tab == current && title.isNotEmpty()) toolbar.title = title
    }

    override fun onProgress(tab: Tab, p: Int) {
        if (tab != current) return
        progress.visibility = if (p < 100) View.VISIBLE else View.INVISIBLE
        progress.setProgressCompat(p, true)
    }

    override fun onFirstLoad(tab: Tab) {
        // After the first page, so the check never delays startup.
        if (tab == Tab.OUTFITS) checkForUpdate(manual = false)
    }

    /** Offers a newer GitHub Release. "Later" mutes the automatic prompt for that version only. */
    fun checkForUpdate(manual: Boolean) {
        val prefs = getSharedPreferences("app", MODE_PRIVATE)
        thread {
            val release = Updates.latest()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                when {
                    release == null -> if (manual) toast("Couldn't check for updates")
                    Updates.isNewer(release.tag, BuildConfig.VERSION_CODE) &&
                        (manual || prefs.getString("muted_tag", null) != release.tag) ->
                        MaterialAlertDialogBuilder(this)
                            .setTitle("Update available")
                            .setMessage("Version 1.0.${Updates.versionOf(release.tag)} is ready.")
                            .setPositiveButton("Download") { _, _ ->
                                try {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.url)))
                                } catch (e: ActivityNotFoundException) {
                                    toast("No browser found")
                                }
                            }
                            .setNegativeButton("Later") { _, _ -> prefs.edit().putString("muted_tag", release.tag).apply() }
                            .show()
                    manual -> toast("You're up to date")
                }
            }
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    override fun openFileChooser(
        cb: ValueCallback<Array<Uri>>,
        params: WebChromeClient.FileChooserParams,
    ): Boolean {
        pendingUpload?.onReceiveValue(null)
        pendingUpload = cb
        return try {
            chooser.launch(params.createIntent())
            true
        } catch (e: ActivityNotFoundException) {
            pendingUpload = null
            cb.onReceiveValue(null)
            true
        }
    }
}
