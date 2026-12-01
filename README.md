# GTA Fits (personal Android app)

A personal Android app for [gtafits.com](https://gtafits.com), the GTA VI outfit site. It's for one phone and isn't published anywhere.

It shows the live site inside a native shell: a bottom bar (Outfits, Stores, Map, My game), a toolbar, pull-to-refresh and an offline screen. Every page gets [`gtafits-fixes.user.js`](app/src/main/assets/gtafits-fixes.user.js) injected before the site's own code runs. The script:

- fixes Back jumping to the home page (the site pushes duplicate history entries)
- marks Ultimate Edition-only stores and warns on items and outfits you can't buy on Standard
- explains how each store unlocks, and lets you mark stores as found

The **My game** tab holds:
- your edition
- the hide-Ultimate-stores toggle
- **Only show stores I can shop at**: hides stores you haven't found yet, plus Ultimate stores on Standard, and warns on item pages that none of your stores sell
- your found-store count
- your favourites
- the stores with special unlock rules

Tap ☆ in the toolbar to save any outfit, item or store as a favourite. Long-press one in My game to remove it. Long-press the app icon for shortcuts straight to Stores or Map.

## Install on the phone

1. Open the [latest release](https://github.com/almostworkingdev/gtafits-app/releases/latest) on the phone.
2. Download `gtafits.apk`.
3. The first time only, allow "Install unknown apps" for your browser when Android asks.
4. Install it.

New versions install over the top and keep your settings. From version 3, the app updates itself:
- At launch it checks GitHub, downloads any newer APK into its private cache, and shows **Update ready**.
- **Install now** installs it straight away. GTA Fits closes; open it again.
- **Later** installs it next time you leave the app. If Android wants a confirmation then, the prompt comes back on the next open.
- The first time, Android asks you to allow GTA Fits to install apps. On Android 12+, later updates need no prompt.
- Android only accepts an update signed with the same key. Downloaded files are deleted once installed.

To open gtafits links from other apps in GTA Fits, go to Android Settings → Apps → GTA Fits → Open by default → add `gtafits.com`.

## Editing the store table or fixes (no reinstall)

Edit [`app/src/main/assets/gtafits-fixes.user.js`](app/src/main/assets/gtafits-fixes.user.js) on GitHub. The store rules are the `STORES` table near the top, keyed by the number in `gtafits.com/stores/<number>`. Commit to `main`.

The app downloads this file every time it starts. If the download is slow (more than 3 seconds) or broken, it uses the last good copy and tries again next launch. A file without `history.pushState` in it is rejected, so a bad edit can't break the app.

The "Stores with special rules" list in My game is part of the app itself. It only changes when a new APK is built.

## Builds

GitHub Actions ([`.github/workflows/build.yml`](.github/workflows/build.yml)) runs the tests and builds a signed APK on every push to `main` that changes app code. It publishes the APK as Release `v<run number>`. Edits that only touch the fix script or docs don't trigger a build.

Signing uses one fixed key, so updates install over the old app. It comes from four repository secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. The key file (`gtafits-release.jks`) is never committed; keep your offline copy safe. If the key is lost, the next APK won't install over the old one, and you'd have to uninstall, which wipes your settings.

Local build: `ANDROID_HOME=/path/to/sdk ./gradlew testDebugUnitTest assembleDebug`

Fix-script test (runs the script in Chromium against fake gtafits pages; needs Node and Playwright): `node tests/userscript.test.cjs`. Run it after editing the script.

## Phone checklist after a new build

- [ ] Item → its store → the store list: Back goes one step at a time, never to home.
- [ ] Standard edition: Stock 305 shows 🔒 Ultimate only and its page has the red box.
- [ ] Switch to Ultimate in My game: the Stores tab reloads and shows ★ Ultimate.
- [ ] Mark a store as found on its page: the My game count goes up.
- [ ] Pull down at the top of Outfits to refresh. Dragging on Map pans the map and doesn't refresh.
- [ ] Airplane mode: "Can't reach GTA Fits" shows, and Retry works once you're back online.
- [ ] Share a gtafits store link to GTA Fits: it opens in the Stores tab.
- [ ] On `/outfits/create`, the photo picker opens; cancel it, then open it again.
- [ ] An affiliate or shop link opens in the browser, not in the app.
- [ ] Open a `www.gtafits.com` link: it loads (no endless spinner).
- [ ] My game → "Only show stores I can shop at": the store list shrinks to Open-from-start stores plus the ones you've marked found.
- [ ] Star an outfit: it shows in My game, tapping it opens it, and long-pressing removes it.
- [ ] Open an outfit that uses Stock 305, go back to the feed: its card shows 🔒 Ultimate items.
- [ ] Long-press the app icon: the Stores and Map shortcuts open the right tab.
- [ ] After a newer release is out: opening the app shows "Update ready"; Install now updates it; Later updates it after you leave the app.
