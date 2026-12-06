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
    private var myGame: MyGameView? = null
    private val prefs by lazy { getSharedPreferences("app", MODE_PRIVATE) }

    // Only a fresh launch or a new intent opens a link; a restored activity keeps its place.
    private var pendingIntent: Intent? = null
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

        toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_star -> toggleFavourite()
                else -> tabs[current]?.webView?.reload()
            }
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
        if (saved == null) pendingIntent = intent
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
        myGame = MyGameView(this).also {
            it.visibility = View.GONE
            container.addView(it, FrameLayout.LayoutParams(-1, -1))
        }
        val first = saved?.getString("current")?.let { runCatching { Tab.valueOf(it) }.getOrNull() } ?: Tab.OUTFITS
        tabs.getValue(Tab.OUTFITS).ensureLoaded()
        select(first)
        ready = true
        pendingIntent?.let(::handle)
        pendingIntent = null
    }

    fun webTabs(): List<WebTab> = tabs.values.toList()

    /** Switches tab and keeps the bottom bar in sync. */
    fun select(tab: Tab) {
        if (nav.selectedItemId != navIds.getValue(tab)) nav.selectedItemId = navIds.getValue(tab) else show(tab)
    }

    private fun show(tab: Tab) {
        current = tab
        for ((t, w) in tabs) w.visibility = if (t == tab) View.VISIBLE else View.GONE
        myGame?.visibility = if (tab == Tab.MY_GAME) View.VISIBLE else View.GONE
        if (tab == Tab.MY_GAME) myGame?.refresh()
        val web = tabs[tab]
        web?.ensureLoaded()
        toolbar.title = web?.title?.ifEmpty { null } ?: if (tab == Tab.MY_GAME) "My game" else getString(R.string.app_name)
        toolbar.menu.findItem(R.id.action_refresh)?.isVisible = web != null
        onProgress(tab, web?.webView?.progress ?: 100)
        updateStar()
    }

    fun favourites(): List<Favourites.Fav> = Favourites.parse(prefs.getString("favourites", null))

    fun saveFavourites(list: List<Favourites.Fav>) {
        prefs.edit().putString("favourites", Favourites.toJson(list)).apply()
        updateStar()
    }

    /** Opens a gtafits page in the tab it belongs to. */
    fun openUrl(url: String) {
        val tab = Links.tabFor(url)
        select(tab)
        tabs.getValue(tab).open(url)
    }

    private fun toggleFavourite() {
        val web = tabs[current]?.webView ?: return
        val url = web.url ?: return
        val list = Favourites.toggle(favourites(), url, web.title.orEmpty())
        saveFavourites(list)
        toast(if (Favourites.contains(list, url)) "Added to favourites" else "Removed from favourites")
    }

    private fun updateStar() {
        val item = toolbar.menu.findItem(R.id.action_star) ?: return
        val url = tabs[current]?.webView?.url
        item.isVisible = Links.isSite(url)
        val starred = url != null && Favourites.contains(favourites(), url)
        item.setIcon(if (starred) R.drawable.ic_star else R.drawable.ic_star_border)
        item.title = if (starred) "Remove favourite" else "Add favourite"
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (ready) handle(intent) else pendingIntent = intent
    }

    /** Opens a gtafits link shared or tapped in another app, in the tab it belongs to. */
    private fun handle(intent: Intent?) {
        val url = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> Links.extractGtafitsUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
            else -> null
        } ?: return
        if (Links.isInApp(url)) openUrl(url)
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

    override fun onUrl(tab: Tab) {
        if (tab == current) updateStar()
    }

    override fun onFirstLoad(tab: Tab) {
        // After the first page, so the check never delays startup.
        if (tab == Tab.OUTFITS) checkForUpdate(manual = false)
    }

    // A downloaded update waiting to install: on "Install now", or when the user leaves the app.
    @Volatile private var readyApk: File? = null
    private var installing = false

    /**
     * Downloads a newer GitHub Release in the background, then offers to install it.
     * Falls back to opening the release page if the download fails.
     */
    fun checkForUpdate(manual: Boolean) {
        readyApk?.let { if (manual) offerInstall(it) ; return }
        thread {
            SelfUpdate.cleanUp(this)
            val result = Updates.latest()
            val release = result.getOrNull()
            val newer = release != null && Updates.isNewer(release.tag, BuildConfig.VERSION_CODE)
            val apk = if (newer) SelfUpdate.download(this, release!!) else null
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                when {
                    release == null -> if (manual) {
                        val why = result.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
                        toast("Couldn't check for updates: $why")
                    }
                    !newer -> if (manual) toast("You're up to date")
                    apk != null -> {
                        readyApk = apk
                        offerInstall(apk)
                    }
                    else -> MaterialAlertDialogBuilder(this)
                        .setTitle("Update available")
                        .setMessage("Version 1.0.${Updates.versionOf(release.tag)} couldn't be downloaded in the app.")
                        .setPositiveButton("Open download page") { _, _ ->
                            try {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.url)))
                            } catch (e: ActivityNotFoundException) {
                                toast("No browser found")
                            }
                        }
                        .setNegativeButton("Later", null)
                        .show()
                }
            }
        }
    }

    private fun offerInstall(apk: File) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Update ready")
            .setMessage("GTA Fits closes while it updates. Open it again after.\n\nChoose Later and it updates next time you leave the app.")
            .setPositiveButton("Install now") { _, _ ->
                // Not again from onStop while Android's own install screen is showing; next open re-offers it.
                readyApk = null
                install(apk, background = false)
            }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun install(apk: File, background: Boolean) {
        if (installing) return
        installing = true
        thread {
            val ok = SelfUpdate.install(this, apk, background)
            runOnUiThread {
                installing = false
                if (!ok && !background) toast("Couldn't start the update")
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Leaving the app: install quietly. If Android wants a prompt, it is offered again next open.
        val apk = readyApk
        if (apk != null && apk.exists() && !isChangingConfigurations) install(apk, background = true)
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
