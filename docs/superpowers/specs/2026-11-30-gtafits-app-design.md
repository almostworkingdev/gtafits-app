# GTA Fits — personal Android app: design

Date: 2026-11-30
Owner: Scott (GitHub: `almostworkingdev`)
Repo: `almostworkingdev/gtafits-app` (public)

## 1. Intent

Scott browses gtafits.com (a community site for GTA VI outfits, the pieces in
them and the in-game stores that sell them) on an Android phone. The site has
bugs that matter to him as a player:

1. Back sometimes jumps to the home page (the site pushes duplicate history
   entries).
2. It never says which stores are Ultimate Edition only.
3. It implies every store is open, when most have to be discovered in-game.

A tested userscript, `app/src/main/assets/gtafits-fixes.user.js`, already fixes
all three in the page. Scott wants this as **an app that feels like a real
Android app**, not a website in a frame, for his phone only. It is installed
from an APK and never published.

Success: Scott opens "GTA Fits" from his home screen, moves between Outfits,
Stores and Map with a native bottom bar, back always goes one step back, store
pages tell him whether he can shop there in his edition and how to unlock them,
and fixes to the store data reach his phone without reinstalling.

## 2. Goals, non-goals, anti-goals

Goals
- A native shell with a bottom bar, toolbar, splash screen, offline screen,
  pull-to-refresh and a native "My game" settings screen. Gtafits content is
  shown in WebViews inside that shell.
- Inject the userscript unchanged, at document start, into every gtafits page.
- Fix-script updates from GitHub without a reinstall.
- An in-app "new version available" prompt for native updates.
- Open gtafits links shared from other apps.
- Photo upload works on `/outfits/create`.

Non-goals
- Login handling. Scott has no account. Cookies are kept, so signing up later
  works with email login. No Google sign-in or Custom Tab work.
- Ad or tracker blocking. Not asked for.
- Bug 4 ("a link goes to a locked/glitched outfit"). Parked until Scott has an
  example URL.
- Syncing found stores to a gtafits account. They stay on the phone.
- Play Store publishing, iOS, tablets or landscape-specific layouts.

Anti-goals (failure even if it "works")
- Scraping or copying gtafits data into native screens. robots.txt disallows
  automated fetching, and native screens built from scraped HTML break whenever
  the site changes. All site content stays as live web pages.
- Rewriting the userscript's logic in Kotlin. The script is the single source
  of truth for page fixes.
- A bad remote script bricking the app. A broken download must never replace a
  working copy.
- Updates that won't install over the old version (signing-key changes), which
  would wipe Scott's saved settings.

## 3. Constraints

- Android only. Scott has an Android phone. Assume Android 8.0+ (minSdk 26).
  Target the current SDK required by Gradle/AGP defaults (compileSdk/targetSdk
  35).
- No Android Studio. All builds run on GitHub Actions. The dev container cannot
  reach gtafits.com, so on-device testing is done by Scott.
- The userscript keeps its settings in page localStorage: `gfp:settings`
  (`{edition: 'standard'|'ultimate', hideLocked: bool}`) and `gfp:found`
  (`{storeId: true}`). The WebView needs DOM storage enabled.
- The site uses both `https://gtafits.com` and `https://www.gtafits.com`, with
  images on `cdn.gtafits.com`.

## 4. Approaches considered

- **A. Kotlin, classic Views, one Activity, bottom bar, one WebView per web tab
  (Outfits / Stores / Map), plus a native "My game" screen.** Each tab keeps its
  own page and back history, like a real app. It's the least native code, built
  from stock platform parts. Costs three live pages of memory. **Chosen by
  Scott.**
- B. One shared WebView, where tabs just load a URL. Less code, but switching
  tabs loses your place, and back jumps across tabs, which feels like a website.
  Rejected.
- C. Jetpack Compose. More modern, but WebView inside Compose needs wrapper
  code exactly where the tricky parts are (injection, file chooser, back), and
  it adds build weight for no visible gain. Rejected.
- Flutter / React Native: cross-platform buys nothing for one Android phone.
  Dropped.

## 5. The design

### 5.1 Screens and navigation

One Activity, `MainActivity`, with:
- a `MaterialToolbar` at the top showing the current page title (the WebView's
  `title`) and a refresh action
- a content area holding the tab views
- a `BottomNavigationView` with four items:

| Tab     | Content                        | Start URL                     |
|---------|--------------------------------|-------------------------------|
| Outfits | WebView                        | `https://gtafits.com/outfits` |
| Stores  | WebView                        | `https://gtafits.com/stores`  |
| Map     | WebView                        | `https://gtafits.com/map`     |
| My game | native view (see 5.5)          | —                             |

- The app opens on Outfits.
- All three WebViews are created at startup. Only the selected one is visible.
  Stores and Map load lazily, the first time their tab is selected.
- Re-selecting the current tab scrolls that WebView to the top.
- A gtafits link followed inside a tab stays in that tab. For example, tapping
  a store link from an outfit in the Outfits tab opens the store in Outfits.
- Back, in order:
  1. The current tab's WebView `canGoBack()` → `goBack()`.
  2. Not on Outfits → switch to Outfits.
  3. Otherwise → `finish()`.

  Use `onBackPressedDispatcher`. Back is correct only because the userscript's
  pushState dedupe runs at document start (5.2).

Look: dark theme, background `#0b0c10`-ish to match the site, hot-pink accent
`#ff3d8b`, matching status and navigation bar colours, edge-to-edge handled with
insets. App name "GTA Fits". Launcher icon: an adaptive icon, a white
coat-hanger glyph on hot pink (a vector drawable, no image assets needed).

### 5.2 Script injection

- Each WebView gets two document-start scripts, registered with
  `WebViewCompat.addDocumentStartJavaScript(webView, js, setOf("https://gtafits.com", "https://www.gtafits.com"))`
  **before** its first `loadUrl`:
  1. **The fix script**, from the active copy (5.3).
  2. **A small app prelude** (a Kotlin string constant). It adds a style
     element to `document.documentElement` hiding the userscript's own
     settings UI, `#gfp-fab` and `.gfp-panel`, because the native "My game"
     screen replaces it. (The store-list note still mentions the ⚙ button;
     see 7.)
- If `WebViewFeature.DOCUMENT_START_SCRIPT` isn't supported (very old WebView),
  inject both via `evaluateJavascript` in `onPageStarted`. Back may then be
  less reliable. On a 2026 phone with an updated WebView this path is not
  expected to run.
- The userscript is injected **unchanged**. Remote updates replace it whole.

### 5.3 Remote fix-script updates

Source URL:
`https://raw.githubusercontent.com/almostworkingdev/gtafits-app/main/app/src/main/assets/gtafits-fixes.user.js`

At launch, while the splash screen is showing:
1. Start a background fetch of the source URL with a 3 s total timeout.
2. If it returns HTTP 200 and the body is **valid**, write it to
   `filesDir/fixes.js` (write to a temp file, then rename, so a crash can't
   leave half a file) and use it now.
3. Otherwise (timeout, offline, bad body), use `filesDir/fixes.js` if it exists
   and is valid, else the bundled asset.
4. Then hide the splash, register scripts and load Outfits.

A late response after the 3 s timeout is not saved. The next launch tries again.

Valid means: non-empty, under 1 MB, and contains `history.pushState`. This is a
pure function and gets a unit test.

### 5.4 WebView setup (shared by all three)

- `javaScriptEnabled = true`, `domStorageEnabled = true`.
- `CookieManager`: accept cookies, and `setAcceptThirdPartyCookies(webView, true)`
  (the consent and ad scripts need it).
- **One origin for settings.** localStorage is per origin, so
  `www.gtafits.com` and `gtafits.com` would keep separate settings. Every load
  the app starts (start URLs, shared links) and every in-page navigation to
  `www.gtafits.com` is rewritten to `https://gtafits.com` (same path and query).
  *Builder's call.*
- `shouldOverrideUrlLoading`: hosts `gtafits.com`, `www.gtafits.com` (rewritten
  as above) and `cdn.gtafits.com` load in the WebView. Any other http(s) URL opens externally
  with `ACTION_VIEW`. Non-http schemes (`intent:`, `mailto:`, etc.) go to
  `ACTION_VIEW` and are ignored if nothing handles them. The host check is a
  pure function with a unit test.
- File upload: `WebChromeClient.onShowFileChooser` launches
  `fileChooserParams.createIntent()` through an `ActivityResultLauncher` and
  returns `FileChooserParams.parseResult(...)` to the callback. The callback
  must always be completed, with null on cancel, or later uploads stop working.
- Title changes update the toolbar when that tab is visible.
- State survives rotation and process death via `saveState`/`restoreState` per
  WebView.

### 5.5 "My game" screen (native)

A plain native view (a `ScrollView` of standard widgets) with:
- **Edition**: Standard / Ultimate (`MaterialButtonToggleGroup`).
- **Hide Ultimate-only stores in the store list** (switch).
- **Found stores**: "N stores marked as found" and a "Clear found stores"
  button with a confirmation dialog.
- **Known stores**: the 13 stores with special rules from the handoff (name and
  a short label: "Ultimate only", "Open from start" or the rule). Tapping one
  opens `https://gtafits.com/stores/<id>` in the Stores tab. Names and labels
  are a small hard-coded Kotlin list (below). The page-side messages stay in the
  script. *Builder's call, accepted drift:* if the script's table is edited
  remotely, this list only changes with the next APK. The store page itself
  always shows the script's current message, so it stays authoritative.

  | ID         | Name                     | Label                          |
  |------------|--------------------------|--------------------------------|
  | 638874329  | Stock 305                | Ultimate only                  |
  | 375274452  | Electric Fang Tattoo     | Ultimate only                  |
  | 717504222  | Sara's Unisex Salon      | Ultimate only                  |
  | 1991736778 | Billie's Gift Shop       | Open from start                |
  | 1736713558 | Wonder Whale             | Open from start                |
  | 449669182  | Chuck's Tackle & Shot    | Open from start                |
  | 2000511885 | Barnacle Beauties        | Open from start                |
  | 283577974  | The Inked Mermaid        | Open from start                |
  | 1657168643 | Flip Flop House          | Available early (Key Lento)    |
  | 565190416  | Key Lento Yard Sale      | Chapter 1 only                 |
  | 1392389049 | Port Gellhorn Yard Sale  | Opens in Chapter 2             |
  | 1065288401 | Hamlet Thrift            | Opens when you reach Hamlet    |
  | 546385998  | Dr Froogal               | Opens in Vice-Dale County      |
- **App**: version, a "Check for updates" button, and when the fix script was
  last updated (from `filesDir/fixes.js`'s modified time, or "built-in").
- A note: "Mark stores as found from each store's page."

**Where settings live:** the userscript's localStorage stays the single source
of truth, so the in-page "Mark as found" button and this screen never disagree.
The screen reads and writes it through the first loaded WebView whose current
URL's host is exactly `gtafits.com` (Outfits first, then Stores, then Map):
- On open: `evaluateJavascript("JSON.stringify([localStorage.getItem('gfp:settings'), localStorage.getItem('gfp:found')])")`
  and fill the controls.
- On change: `evaluateJavascript` to write the new JSON (keeping fields this
  screen doesn't know about), then `reload()` all loaded WebViews so the script
  re-reads it.
- If no WebView is on `gtafits.com` (offline at launch, or all on a cdn image),
  the settings controls are disabled with the text "Connect to the internet to
  load your settings." The known-stores list and the app section still work.

### 5.6 Pull-to-refresh, offline and loading

- Each WebView sits in a `SwipeRefreshLayout`. Refresh is allowed only when the
  WebView is scrolled to the top (`canChildScrollUp` returns
  `webView.scrollY > 0`) and **never on the Map tab**, where dragging pans the
  map.
- A thin `LinearProgressIndicator` under the toolbar shows page load progress.
- Offline: when a **main-frame** load fails (`onReceivedError` with
  `request.isForMainFrame`), show a native overlay over that tab: "Can't reach
  GTA Fits. Check your connection." with a Retry button that reloads. It hides
  on the next successful page finish. Sub-resource errors (ads, trackers) are
  ignored.

### 5.7 Splash

`androidx.core:core-splashscreen`: dark background, the app icon, kept on
screen until the fix-script step (5.3) finishes, which takes at most about 3 s.

### 5.8 Opening shared gtafits links

- An `ACTION_VIEW` intent filter for `https` hosts `gtafits.com` and
  `www.gtafits.com` (not autoVerify, since we can't put a Digital Asset Links
  file on their site). Android will offer "Open with GTA Fits". Scott can make
  it the default in system settings.
- An `ACTION_SEND` `text/plain` filter: take the first gtafits URL in the text.
  Ignore and just open the app if there is none.
- Routing: a path starting `/stores` goes to the Stores tab, `/map` to Map,
  everything else to Outfits. That tab is selected and loads the URL. Handled in
  both `onCreate` and `onNewIntent` (`launchMode="singleTask"`). Extracting the
  URL and choosing the tab is a pure function with a unit test.

### 5.9 Native update check

- At launch (after the page loads, so it never delays startup), and from
  "Check for updates", GET
  `https://api.github.com/repos/almostworkingdev/gtafits-app/releases/latest`
  with a 5 s timeout. Read `tag_name` and `html_url`.
- Tags are `v<versionCode>` (for example `v12`). If the tag's number is greater
  than `BuildConfig.VERSION_CODE`, show a dialog: "Update available — Download /
  Later". Download opens `html_url` in the browser, where Scott taps the APK.
- "Later" mutes the automatic prompt for that tag (stored in
  `SharedPreferences`). The manual button always shows the result, including
  "You're up to date" and errors.
- Unauthenticated GitHub API (60 requests an hour) is plenty for one phone.
- Parsing the tag and comparing it is a pure function with a unit test.

### 5.10 Build, signing and release (GitHub Actions)

- Gradle wrapper (Kotlin DSL), AGP 8.x, Kotlin, JDK 17, version catalog not
  required. Dependencies, all AndroidX/Material:
  `appcompat`, `material`, `webkit`, `swiperefreshlayout`, `core-splashscreen`,
  `activity-ktx`, and `junit` for tests. No networking library: use
  `HttpURLConnection` with `org.json`.
- `versionCode` = `GITHUB_RUN_NUMBER` (1 locally), `versionName` = `1.0.<run>`.
- Release build, R8 off (`isMinifyEnabled = false`), signed with **one fixed
  keystore** from repo secrets:
  `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. The
  workflow decodes it to a temp file. If the secrets are missing (for example
  on a fork), it builds an unsigned/debug APK and skips the release.
- Workflow `.github/workflows/build.yml` on push to `main` and on manual run:
  checkout → setup-java (Temurin 17) → setup-gradle → `./gradlew testReleaseUnitTest assembleRelease`
  → upload the APK as an artifact → create a GitHub Release tagged
  `v<run number>` with the APK attached as `gtafits.apk`.
- A push that only changes the fix script (`app/src/main/assets/gtafits-fixes.user.js`)
  or docs does not need a new APK. The workflow skips those via `paths-ignore`.
  Phones get the script through 5.3.
- Keystore: generated once on 2026-11-30 with `keytool` (RSA 2048, 10000-day
  validity, alias `gtafits`). Scott chose to have Claude generate it. Scott holds
  the offline copy (`gtafits-release.jks` plus the passwords). It is **never
  committed**. The base64 and passwords go into the four repo secrets. Losing it
  means the next APK won't install over the old one.
- Repo: Scott creates the empty public repo `almostworkingdev/gtafits-app` (this
  cloud session cannot create repos). The session then attaches it with push
  access, pushes the code and sets the secrets with `gh secret set`. If the
  session can't set secrets, Scott pastes them in Settings → Secrets.

### 5.11 Install

Scott opens the latest Release page on his phone, downloads `gtafits.apk`,
allows "Install unknown apps" for his browser once, and installs. Later updates
install over the top and keep settings.

## 6. Tests

JVM unit tests (no emulator in CI) for the pure logic:
- fix-script validation (5.3)
- internal vs external URL (5.4)
- shared-text URL extraction and tab routing (5.8)
- release tag vs version code comparison (5.9)

Everything else (injection, back, upload, offline overlay) is checked by Scott
on his phone against a short manual checklist in the README.

## 7. Left to the builder

- Package name (suggestion: `com.almostworkingdev.gtafits`), file and class
  layout, and exact colours beyond the accent.
- Exact icon glyph and splash artwork, within "white hanger on hot pink".
- The store-list note still says "Change your edition with the ⚙ button."
  Leaving it is accepted: a one-line change to the script, made later on GitHub,
  can reword it, and it then ships via 5.3.
- Whether the prelude style is injected as a separate script or concatenated
  with the fix script, as long as the fix script's text is unchanged.
- README content: install steps, keystore and secrets setup, the manual test
  checklist, and how to edit the store table on GitHub.
