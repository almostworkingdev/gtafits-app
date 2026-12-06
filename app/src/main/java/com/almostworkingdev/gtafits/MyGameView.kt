package com.almostworkingdev.gtafits

import android.annotation.SuppressLint
import android.graphics.Typeface
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import org.json.JSONObject
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Native settings screen. The userscript's localStorage stays the source of truth (spec 5.5). */
@SuppressLint("ViewConstructor", "SetTextI18n")
class MyGameView(private val activity: MainActivity) : ScrollView(activity) {

    private val dp = resources.displayMetrics.density
    private val body = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        val p = (16 * dp).toInt()
        setPadding(p, p, p, p)
    }
    private var settings = JSONObject()
    private var found = JSONObject()
    private var filling = false

    private val offlineNote = text("Connect to the internet to load your settings.", dim = true)
    private val standard = MaterialButton(activity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        .apply { id = View.generateViewId(); text = "Standard" }
    private val ultimate = MaterialButton(activity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle)
        .apply { id = View.generateViewId(); text = "Ultimate" }
    private val edition = MaterialButtonToggleGroup(activity).apply {
        isSingleSelection = true
        isSelectionRequired = true
        addView(standard, LinearLayout.LayoutParams(0, -2, 1f))
        addView(ultimate, LinearLayout.LayoutParams(0, -2, 1f))
    }
    private val hideLocked = MaterialSwitch(activity).apply {
        text = "Hide Ultimate-only stores in the store list"
        setTextColor(ContextCompat.getColor(activity, R.color.text))
    }
    private val buyNow = MaterialSwitch(activity).apply {
        text = "Only show stores I can shop at"
        setTextColor(ContextCompat.getColor(activity, R.color.text))
    }
    private val favList = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val foundCount = text("")
    private val clearFound = MaterialButton(activity).apply { text = "Clear found stores" }
    private val scriptInfo = text("", dim = true)
    private val errors = text("", dim = true).apply {
        typeface = Typeface.MONOSPACE
        textSize = 11f
        setTextIsSelectable(true)
    }
    private val checkUpdates = MaterialButton(activity).apply {
        text = "Check for updates"
        setOnClickListener { activity.checkForUpdate(manual = true) }
    }

    init {
        setBackgroundColor(ContextCompat.getColor(activity, R.color.bg))
        addView(body)

        body.addView(offlineNote)
        body.addView(heading("Edition"))
        body.addView(edition)
        body.addView(hideLocked)
        body.addView(buyNow)
        body.addView(text("Hides stores you haven't found yet, and Ultimate stores on Standard.", dim = true))
        body.addView(heading("Favourites"))
        body.addView(favList)
        body.addView(heading("Found stores"))
        body.addView(foundCount)
        body.addView(clearFound)
        body.addView(text("Mark stores as found from each store's page.", dim = true))

        body.addView(heading("Stores with special rules"))
        for (s in KnownStores.all) body.addView(storeRow(s))

        body.addView(heading("App"))
        body.addView(text("Version 1.0.${BuildConfig.VERSION_CODE}"))
        body.addView(scriptInfo)
        body.addView(checkUpdates)
        body.addView(text("Unlock info comes from game guides and may change with updates.", dim = true))

        body.addView(heading("Page errors"))
        body.addView(text("If something on the site gets stuck, screenshot this or tap Copy and send it.", dim = true))
        body.addView(errors)
        body.addView(LinearLayout(activity).apply {
            addView(MaterialButton(activity).apply {
                text = "Copy"
                setOnClickListener {
                    val cm = activity.getSystemService(android.content.ClipboardManager::class.java)
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("GTA Fits page errors", PageLog.all().joinToString("\n")))
                }
            })
            addView(MaterialButton(activity).apply {
                text = "Clear"
                setOnClickListener { PageLog.clear(); refresh() }
            })
        })

        edition.addOnButtonCheckedListener { _, id, checked ->
            if (!filling && checked) {
                settings.put("edition", if (id == ultimate.id) "ultimate" else "standard")
                save(SettingsJs.SETTINGS, settings)
            }
        }
        hideLocked.setOnCheckedChangeListener { _, on ->
            if (!filling) {
                settings.put("hideLocked", on)
                save(SettingsJs.SETTINGS, settings)
            }
        }
        buyNow.setOnCheckedChangeListener { _, on ->
            if (!filling) {
                settings.put("buyNow", on)
                save(SettingsJs.SETTINGS, settings)
            }
        }
        clearFound.setOnClickListener {
            MaterialAlertDialogBuilder(activity)
                .setMessage("Clear all found stores?")
                .setPositiveButton("Clear") { _, _ ->
                    found = JSONObject()
                    save(SettingsJs.FOUND, found)
                    fill()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    /** The first loaded tab sitting on the gtafits.com origin, where the userscript keeps its settings. */
    private fun bridge(): WebTab? = activity.webTabs().firstOrNull { it.onSite }

    fun refresh() {
        val f = File(activity.filesDir, "fixes.js")
        scriptInfo.text = if (f.exists()) {
            "Fix script updated " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(f.lastModified()))
        } else {
            "Fix script: built-in"
        }

        showFavourites()
        errors.text = PageLog.all().joinToString("\n").ifEmpty { "No errors recorded since the app opened." }
        val web = bridge()
        setControlsEnabled(web != null)
        if (web == null) return
        web.webView.evaluateJavascript(SettingsJs.READ) { result ->
            val (s, fnd) = SettingsJs.parseRead(result)
            settings = s
            found = fnd
            fill()
        }
    }

    private fun fill() {
        filling = true
        edition.check(if (settings.optString("edition") == "ultimate") ultimate.id else standard.id)
        hideLocked.isChecked = settings.optBoolean("hideLocked", false)
        buyNow.isChecked = settings.optBoolean("buyNow", false)
        foundCount.text = "${found.length()} stores marked as found."
        filling = false
    }

    private fun save(key: String, value: JSONObject) {
        val web = bridge() ?: return setControlsEnabled(false)
        web.webView.evaluateJavascript(SettingsJs.write(key, value.toString())) {
            // The userscript reads its settings once per page load.
            activity.webTabs().filter { it.loaded }.forEach { it.webView.reload() }
        }
    }

    private fun setControlsEnabled(on: Boolean) {
        offlineNote.visibility = if (on) View.GONE else View.VISIBLE
        for (v in listOf(standard, ultimate, hideLocked, buyNow, clearFound)) v.isEnabled = on
    }

    private fun showFavourites() {
        favList.removeAllViews()
        val favs = activity.favourites()
        if (favs.isEmpty()) favList.addView(text("Tap ☆ at the top of any outfit, item or store to save it here.", dim = true))
        for (f in favs) favList.addView(row(f.title, f.url.removePrefix(Links.HOME)) { activity.openUrl(f.url) }.apply {
            setOnLongClickListener {
                MaterialAlertDialogBuilder(activity)
                    .setMessage("Remove \"${f.title}\" from favourites?")
                    .setPositiveButton("Remove") { _, _ ->
                        activity.saveFavourites(activity.favourites().filter { it.url != f.url })
                        showFavourites()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
                true
            }
        })
    }

    private fun storeRow(s: KnownStores.Store) = row(s.name, s.label) { activity.openUrl("${Links.HOME}/stores/${s.id}") }

    private fun row(title: String, sub: String, onTap: () -> Unit) = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        val p = (10 * dp).toInt()
        setPadding(0, p, 0, p)
        isClickable = true
        isFocusable = true
        setOnClickListener { onTap() }
        addView(text(title).apply { setTypeface(typeface, Typeface.BOLD) })
        addView(text(sub, dim = true))
    }

    private fun heading(t: String) = text(t).apply {
        textSize = 18f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, (20 * dp).toInt(), 0, (8 * dp).toInt())
    }

    private fun text(t: String, dim: Boolean = false) = TextView(activity).apply {
        text = t
        textSize = if (dim) 13f else 15f
        setTextColor(ContextCompat.getColor(activity, if (dim) R.color.text_dim else R.color.text))
    }
}
