# GTA Fits Android App Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A personal Android app: a native shell (bottom bar, toolbar, My game screen) around gtafits.com WebViews, with the fixes userscript injected at document start and updated remotely.

**Architecture:** One `MainActivity` (classic Views) holding three WebViews (Outfits / Stores / Map) and a native My game view, switched by a `BottomNavigationView`. Pure logic (URL rules, script validation, release-tag compare) lives in small Kotlin objects with JVM unit tests. GitHub Actions builds a signed APK and publishes a Release.

**Tech Stack:** Kotlin 2.0.21, AGP 8.7.3, Gradle 8.14.3 wrapper, JDK 17 (CI), AndroidX appcompat / material / webkit / swiperefreshlayout / core-splashscreen / activity-ktx, JUnit 4.

**Spec:** `docs/superpowers/specs/2026-11-30-gtafits-app-design.md`

## Global Constraints

- Package / applicationId: `com.almostworkingdev.gtafits`. App name: `GTA Fits`.
- minSdk 26, compileSdk 35, targetSdk 35.
- `app/src/main/assets/gtafits-fixes.user.js` is never edited by the app build; it is injected unchanged.
- Gtafits origins for injection: `https://gtafits.com`, `https://www.gtafits.com`. In-app hosts: `gtafits.com`, `www.gtafits.com`, `cdn.gtafits.com`. `www.gtafits.com` is always rewritten to `gtafits.com`.
- Fix script source: `https://raw.githubusercontent.com/almostworkingdev/gtafits-app/main/app/src/main/assets/gtafits-fixes.user.js`, 3 s timeout, saved to `filesDir/fixes.js` via temp file + rename.
- Script valid = non-empty, < 1 MB (1_048_576 bytes), contains `history.pushState`.
- Releases API: `https://api.github.com/repos/almostworkingdev/gtafits-app/releases/latest`, 5 s timeout. Tags `v<versionCode>`.
- `versionCode` = env `GITHUB_RUN_NUMBER` or 1; `versionName` = `1.0.<versionCode>`.
- Signing secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. The keystore is never committed (`*.jks` in `.gitignore`).
- No networking library: `HttpURLConnection` + `org.json`. R8 off.
- Colours: accent `#FF3D8B`, background `#0B0C10`.

## Review Focus

1. Shared or in-page link to `www.gtafits.com/...` → loads `https://gtafits.com/...`, same path and query (test in Task 2).
2. File chooser cancelled → callback gets `null`, and the next upload still opens the picker (manual checklist item, Task 5).
3. Offline at first launch → bundled script used, offline overlay shown, My game settings disabled with the connect message (test for script choice in Task 3; manual for the overlay).
4. Garbage remote script (an HTML error page with 200, or empty) → not saved, previous copy kept (test in Task 3).
5. Shared text with no gtafits URL, or a non-gtafits URL → app opens on its current tab, no crash (test in Task 2).

---

### Task 1: Project scaffold that builds

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/wrapper/*`, `gradlew`, `gradlew.bat`, `.gitignore`
- Create: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/{strings,colors,themes}.xml`, `app/src/main/res/drawable/ic_launcher_foreground.xml`, `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`, `app/src/main/java/com/almostworkingdev/gtafits/MainActivity.kt` (empty Activity)

**Interfaces:**
- Produces: `BuildConfig.VERSION_CODE`, a theme `Theme.GtaFits` (Material3 dark, NoActionBar, status/nav bar `#0B0C10`), the color `accent`, the splash theme `Theme.GtaFits.Starting` (postSplashScreenTheme `Theme.GtaFits`).

- [ ] **Step 1:** Generate the wrapper with `/opt/gradle-8.14.3/bin/gradle wrapper --gradle-version 8.14.3`. Write the Gradle files. `buildFeatures.buildConfig = true`. Release `signingConfig` reads `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` env vars and is applied only when `KEYSTORE_FILE` is set.
- [ ] **Step 2:** Manifest: `INTERNET` permission. `MainActivity` exported, `launchMode="singleTask"`, theme `Theme.GtaFits.Starting`, `configChanges="orientation|screenSize|screenLayout|keyboardHidden|uiMode"` (WebViews survive rotation without reloading). Intent filters: LAUNCHER; VIEW + BROWSABLE + DEFAULT for `https` hosts `gtafits.com` and `www.gtafits.com`; SEND `text/plain`.
- [ ] **Step 3:** Icon: an adaptive icon, background `#FF3D8B`, foreground a white coat-hanger vector path.
- [ ] **Step 4:** Run `ANDROID_HOME=/opt/android-sdk ./gradlew testDebugUnitTest assembleDebug`. Expected: BUILD SUCCESSFUL, `app/build/outputs/apk/debug/app-debug.apk` exists.
- [ ] **Step 5:** Commit `Scaffold Android project`.

### Task 2: Link rules

**Files:**
- Create: `app/src/main/java/com/almostworkingdev/gtafits/Links.kt`
- Test: `app/src/test/java/com/almostworkingdev/gtafits/LinksTest.kt`

**Interfaces:**
- Produces (`object Links`, all using `java.net.URI` so they run on the JVM):
  - `enum class Tab { OUTFITS, STORES, MAP, MY_GAME }` (in `Links.kt`)
  - `const val HOME = "https://gtafits.com"`
  - `fun isInApp(url: String): Boolean`: http(s) with host in the in-app set.
  - `fun canonical(url: String): String`: rewrites host `www.gtafits.com` to `gtafits.com` and forces `https`; returns other URLs unchanged.
  - `fun needsRewrite(url: String): Boolean` = `canonical(url) != url`.
  - `fun tabFor(url: String): Tab`: path starts `/stores` → STORES, `/map` → MAP, else OUTFITS.
  - `fun extractGtafitsUrl(text: String?): String?`: first `https?://(www\.)?gtafits\.com\S*` match, canonicalised; null if none.

- [ ] **Step 1: Failing tests**

```kotlin
@Test fun inApp() {
  assertTrue(Links.isInApp("https://gtafits.com/outfits"))
  assertTrue(Links.isInApp("https://www.gtafits.com/x"))
  assertTrue(Links.isInApp("https://cdn.gtafits.com/a.jpg"))
  assertFalse(Links.isInApp("https://go.skimresources.com/?u=x"))
  assertFalse(Links.isInApp("https://evilgtafits.com/"))
  assertFalse(Links.isInApp("mailto:a@b.c"))
}
@Test fun canonical() {
  assertEquals("https://gtafits.com/stores/1?a=b#c", Links.canonical("https://www.gtafits.com/stores/1?a=b#c"))
  assertEquals("https://gtafits.com/x", Links.canonical("http://gtafits.com/x"))
  assertEquals("https://example.com/", Links.canonical("https://example.com/"))
  assertFalse(Links.needsRewrite("https://gtafits.com/outfits"))
}
@Test fun tabs() {
  assertEquals(Tab.STORES, Links.tabFor("https://gtafits.com/stores/638874329"))
  assertEquals(Tab.STORES, Links.tabFor("https://gtafits.com/stores"))
  assertEquals(Tab.MAP, Links.tabFor("https://gtafits.com/map"))
  assertEquals(Tab.OUTFITS, Links.tabFor("https://gtafits.com/outfit/abc"))
}
@Test fun extract() {
  assertEquals("https://gtafits.com/outfit/9", Links.extractGtafitsUrl("look at this https://www.gtafits.com/outfit/9 lol"))
  assertNull(Links.extractGtafitsUrl("nothing here https://example.com"))
  assertNull(Links.extractGtafitsUrl(null))
}
```

- [ ] **Step 2:** `./gradlew testDebugUnitTest`. Expected: FAIL (unresolved `Links`).
- [ ] **Step 3:** Implement `Links`.
- [ ] **Step 4:** `./gradlew testDebugUnitTest`. Expected: PASS.
- [ ] **Step 5:** Commit `Add link rules`.

### Task 3: Fix script source

**Files:**
- Create: `app/src/main/java/com/almostworkingdev/gtafits/FixScript.kt`
- Test: `app/src/test/java/com/almostworkingdev/gtafits/FixScriptTest.kt`

**Interfaces:**
- Produces (`object FixScript`):
  - `const val URL = "<raw URL from Global Constraints>"`
  - `fun isValid(js: String?): Boolean`
  - `fun save(js: String, file: File): Boolean`: writes only if valid, via `file.resolveSibling(file.name + ".tmp")` then `renameTo`. Returns whether it saved.
  - `fun pick(cache: File, bundled: () -> String): String`: the cache text if it exists and is valid, else `bundled()`.
  - `fun fetch(url: String = URL, timeoutMs: Int = 3000): String?`: `HttpURLConnection`, connect and read timeouts = `timeoutMs`, returns the body on 200, null on any exception or other code.
- The 3 s overall bound is enforced by the caller (Task 5): run `fetch` on a background thread and wait at most 3000 ms.

- [ ] **Step 1: Failing tests**

```kotlin
val good = "(function(){ history.pushState })()"
@Test fun valid() {
  assertTrue(FixScript.isValid(good))
  assertFalse(FixScript.isValid(""))
  assertFalse(FixScript.isValid(null))
  assertFalse(FixScript.isValid("<html>404</html>"))
  assertFalse(FixScript.isValid("history.pushState" + " ".repeat(1_048_576)))
}
@Test fun saveKeepsOldOnBad(@get:Rule tmp: TemporaryFolder) // use a TemporaryFolder rule field
  // save(good) → true and file text == good; save("<html>") → false and file text still == good
@Test fun pickFallsBack()
  // missing file → bundled; file with "junk" → bundled; file with good → good
```

- [ ] **Step 2:** Run tests. Expected: FAIL.
- [ ] **Step 3:** Implement `FixScript`.
- [ ] **Step 4:** Run tests. Expected: PASS.
- [ ] **Step 5:** Commit `Add fix script fetch, validation and cache`.

### Task 4: Release check logic

**Files:**
- Create: `app/src/main/java/com/almostworkingdev/gtafits/Updates.kt`
- Test: `app/src/test/java/com/almostworkingdev/gtafits/UpdatesTest.kt`

**Interfaces:**
- Produces (`object Updates`):
  - `data class Release(val tag: String, val url: String)`
  - `fun versionOf(tag: String): Int?`: `"v12"` → 12, anything else → null.
  - `fun isNewer(tag: String, current: Int): Boolean` = `(versionOf(tag) ?: 0) > current`.
  - `fun parse(json: String): Release?`: reads `tag_name` and `html_url`, null on bad JSON.
  - `fun latest(): Release?`: GET the releases API with a 5000 ms timeout and header `Accept: application/vnd.github+json`, then `parse`. Null on any failure, including 404 when there are no releases yet.
- `org.json` is stubbed on the JVM, so add `testImplementation("org.json:json:20240303")`.

- [ ] **Step 1: Failing tests**: `versionOf("v12") == 12`, `versionOf("1.0") == null`, `isNewer("v13", 12)`, `!isNewer("v12", 12)`, `!isNewer("garbage", 12)`, `parse("""{"tag_name":"v3","html_url":"https://x"}""") == Release("v3","https://x")`, `parse("nope") == null`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Commit `Add release check logic`.

### Task 5: Main shell: tabs, WebViews, injection, back, links, upload, refresh, offline, splash, shared links

**Files:**
- Modify: `app/src/main/java/com/almostworkingdev/gtafits/MainActivity.kt`
- Create: `app/src/main/java/com/almostworkingdev/gtafits/WebTab.kt`
- Create: `app/src/main/res/layout/activity_main.xml`, `app/src/main/res/layout/web_tab.xml`, `app/src/main/res/menu/bottom_nav.xml`, `app/src/main/res/menu/toolbar.xml`, nav icons (vector drawables)

**Interfaces:**
- Consumes: `Links`, `Tab`, `FixScript`.
- Produces:
  - `class WebTab(context: Context, val tab: Tab, val startUrl: String, script: String, host: Host) : FrameLayout`. It holds a `SwipeRefreshLayout` → `WebView`, plus an offline overlay (a text and a Retry button). Members: `val webView: WebView`, `var loaded: Boolean` (true after the first main-frame `onPageFinished` on host `gtafits.com`), `fun ensureLoaded()` (loads `startUrl` once), `fun open(url: String)`.
  - `interface WebTab.Host { fun onTitle(tab: Tab, title: String); fun onProgress(tab: Tab, p: Int); fun openFileChooser(cb: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams): Boolean }`
  - `MainActivity` members used by Task 6: `fun webTabs(): List<WebTab>` (in order Outfits, Stores, Map) and `fun select(tab: Tab)`.
  - `const val PRELUDE` (in `WebTab.kt`): JS that appends `<style>#gfp-fab,.gfp-panel{display:none!important}</style>` to `document.documentElement`.

- [ ] **Step 1: Startup.** `installSplashScreen().setKeepOnScreenCondition { !ready }`. On a background thread, `FixScript.fetch()` with the 3 s bound (`Executors` + `Future.get(3000, MILLISECONDS)`, cancelled on timeout). On success, `FixScript.save` it to `filesDir/fixes.js`. Then `script = FixScript.pick(cacheFile) { assets.open("gtafits-fixes.user.js").reader().readText() }`. On the main thread, build the three `WebTab`s, select Outfits, `ensureLoaded()`, `ready = true`, then handle the launch intent (Step 6).
- [ ] **Step 2: WebTab.** Settings: JS on, DOM storage on; `CookieManager` accept + third-party on. If `WebViewFeature.isFeatureSupported(DOCUMENT_START_SCRIPT)`: `addDocumentStartJavaScript(webView, script, origins)` and the same for `PRELUDE`. Else `evaluateJavascript` both in `onPageStarted`. `shouldOverrideUrlLoading`: if `!Links.isInApp(url)` → `startActivity(ACTION_VIEW)` in try/catch `ActivityNotFoundException`, return true; if `Links.needsRewrite(url)` → `loadUrl(Links.canonical(url))`, return true; else false. `onReceivedError` with `request.isForMainFrame` → show the overlay; `onPageFinished` → hide the overlay, stop refreshing, set `loaded` if the host is `gtafits.com`. The SwipeRefresh `setOnChildScrollUpCallback { _, _ -> tab == Tab.MAP || webView.scrollY > 0 }`, and the refresh calls `webView.reload()`. `WebChromeClient`: `onReceivedTitle` → host; `onProgressChanged` → host; `onShowFileChooser` → host.
- [ ] **Step 3: Activity layout.** `MaterialToolbar` (title = current tab's title, menu item "Refresh") / `LinearProgressIndicator` (hidden at 100) / a `FrameLayout` container with the three WebTabs and the My game view (Task 6 fills it; for now an empty placeholder) / `BottomNavigationView` (Outfits, Stores, Map, My game). Selecting shows that child, hides the others, calls `ensureLoaded()`. Reselecting calls `webView.scrollTo(0,0)`. Apply system bar insets with `ViewCompat.setOnApplyWindowInsetsListener` padding.
- [ ] **Step 4: Back.** `onBackPressedDispatcher.addCallback`: current WebTab `canGoBack()` → `goBack()`; else current ≠ OUTFITS → `select(OUTFITS)`; else `finish()`.
- [ ] **Step 5: File chooser.** `registerForActivityResult(StartActivityForResult())`. Store the pending callback. `openFileChooser` completes any previous pending callback with null, then launches `params.createIntent()` (on `ActivityNotFoundException`, complete with null and return false). The result handler calls `cb.onReceiveValue(FileChooserParams.parseResult(resultCode, data))`, which gives null on cancel, then clears the pending callback.
- [ ] **Step 6: Shared links.** `handle(intent)` in `onCreate` (after ready) and `onNewIntent`: url = `intent.data` for VIEW, `Links.extractGtafitsUrl(EXTRA_TEXT)` for SEND. If url ≠ null → `select(Links.tabFor(url))` and that tab's `open(Links.canonical(url))`.
- [ ] **Step 7: State.** `onSaveInstanceState` → each `webView.saveState(bundle)` under key `tab.name` and the selected tab. In `onCreate`, if restoring, `restoreState` instead of `ensureLoaded` for tabs that have a saved bundle.
- [ ] **Step 8:** `./gradlew testDebugUnitTest assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 9:** Commit `Add main shell with web tabs`.

### Task 6: My game screen

**Files:**
- Create: `app/src/main/java/com/almostworkingdev/gtafits/MyGameView.kt`, `app/src/main/java/com/almostworkingdev/gtafits/KnownStores.kt`, `app/src/main/res/layout/my_game.xml`
- Test: `app/src/test/java/com/almostworkingdev/gtafits/SettingsJsTest.kt`
- Modify: `MainActivity.kt` (put `MyGameView` in the container, refresh it on select)

**Interfaces:**
- Consumes: `MainActivity.webTabs()`, `select(tab)`, `WebTab.loaded`, `WebTab.webView`, `WebTab.open(url)`, `Updates` (Task 7 wires the button).
- Produces:
  - `object KnownStores { data class Store(val id: String, val name: String, val label: String); val all: List<Store> }`: the 13 rows from spec 5.5, verbatim and in order.
  - `object SettingsJs`:
    - `const val READ = "JSON.stringify([localStorage.getItem('gfp:settings'), localStorage.getItem('gfp:found')])"`
    - `fun write(key: String, json: String): String`: returns `localStorage.setItem(<key quoted with JSONObject.quote>, <json quoted with JSONObject.quote>)`.
    - `fun parseRead(result: String?): Pair<JSONObject, JSONObject>`: `evaluateJavascript` returns a JSON-encoded string, so decode twice. Missing or null values become `{}`. Any garbage becomes `{}` / `{}`.
  - `class MyGameView(activity: MainActivity) : ScrollView` with `fun refresh()`.

- [ ] **Step 1: Failing tests:**
  - `parseRead("\"[\\\"{\\\\\\\"edition\\\\\\\":\\\\\\\"ultimate\\\\\\\"}\\\",null]\"")` gives settings `edition == "ultimate"` and found `length() == 0`.
  - `parseRead(null)` and `parseRead("garbage")` give two empty objects.
  - `write("gfp:found", "{\"1\":true}")` equals `localStorage.setItem("gfp:found","{\"1\":true}")`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement `SettingsJs`, `KnownStores`, `MyGameView`. The bridge WebView is the first `webTabs()` entry with `loaded && Uri.parse(webView.url).host == "gtafits.com"`. If there is none, disable the controls and show "Connect to the internet to load your settings." `refresh()` runs `READ` and fills the controls (edition default `standard`, hideLocked default false, found count = `found.length()`). On edition, toggle or clear: mutate the parsed object (keeping unknown fields), run `write`, then `reload()` every `loaded` WebTab. Clear asks first with a `MaterialAlertDialog` ("Clear all found stores?"). A known-store row tap does `select(Tab.STORES)` and `open("https://gtafits.com/stores/<id>")`. The app section shows `"Version 1.0.${BuildConfig.VERSION_CODE}"`. Fix script: "Fix script updated <date>" from `filesDir/fixes.js` `lastModified()` if it exists, else "Fix script: built-in". Footer note: "Mark stores as found from each store's page."
- [ ] **Step 4:** `./gradlew testDebugUnitTest assembleDebug`. Expected: PASS and BUILD SUCCESSFUL.
- [ ] **Step 5:** Commit `Add My game screen`.

### Task 7: Update prompt

**Files:**
- Modify: `MainActivity.kt`, `MyGameView.kt`

**Interfaces:**
- Consumes: `Updates.latest()`, `Updates.isNewer`, `BuildConfig.VERSION_CODE`.
- Produces: `fun MainActivity.checkForUpdate(manual: Boolean)`.

- [ ] **Step 1:** Implement. Run `Updates.latest()` on a background thread. Back on the main thread:
  - newer and (manual or tag ≠ prefs `muted_tag`): dialog "Update available" / "Version <n> is ready." with buttons Download (ACTION_VIEW `url`) and Later (saves `muted_tag` = tag).
  - else if manual: a toast. Release found but not newer → "You're up to date". `latest()` returned null → "Couldn't check for updates".
- [ ] **Step 2:** Call `checkForUpdate(false)` once, after the Outfits tab first finishes loading. My game's "Check for updates" button calls `checkForUpdate(true)`.
- [ ] **Step 3:** `./gradlew assembleDebug`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 4:** Commit `Add update prompt`.

### Task 8: CI, release and README

**Files:**
- Create: `.github/workflows/build.yml`, `README.md`

- [ ] **Step 1: Workflow.** Triggers: `push` to `main` with `paths-ignore: ['app/src/main/assets/gtafits-fixes.user.js', 'docs/**', '**.md']`, and `workflow_dispatch`. `permissions: contents: write`. Steps:
  1. `actions/checkout@v4`
  2. `actions/setup-java@v4` (temurin, 17)
  3. `gradle/actions/setup-gradle@v4`
  4. Decode the keystore: if `KEYSTORE_BASE64` is non-empty, `echo "$KEYSTORE_BASE64" | base64 -d > $RUNNER_TEMP/release.jks` and set `KEYSTORE_FILE` in `$GITHUB_ENV`.
  5. `./gradlew testReleaseUnitTest assembleRelease` with the env for passwords and alias.
  6. `cp app/build/outputs/apk/release/app-release*.apk gtafits.apk`
  7. `actions/upload-artifact@v4`
  8. If signed: `gh release create v${{ github.run_number }} gtafits.apk --title "GTA Fits 1.0.${{ github.run_number }}" --notes "Built from ${{ github.sha }}"` with `GH_TOKEN: ${{ github.token }}`.
- [ ] **Step 2: README.** What it is; install steps (spec 5.11); how to edit the store table (edit `app/src/main/assets/gtafits-fixes.user.js` on GitHub; phones pick it up on next launch); keystore/secrets note; the manual phone checklist:
  - back goes one step from item → store → list
  - an Ultimate store shows 🔒 on Standard
  - My game edition change reflects in Stores
  - pull-to-refresh works, but not on Map
  - offline shows the overlay and Retry works
  - share a gtafits link opens the right tab
  - `/outfits/create` photo picker opens, and cancel then reopen works
  - an external link opens the browser
- [ ] **Step 3:** Local check: `ANDROID_HOME=/opt/android-sdk ./gradlew testReleaseUnitTest assembleRelease`. Expected: BUILD SUCCESSFUL (unsigned locally).
- [ ] **Step 4:** Commit `Add CI release workflow and README`, push, watch the run with `gh run watch`. Expected: success and a Release `v<n>` with `gtafits.apk`.
