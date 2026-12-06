# GTA Fits app: improvements round 1

Date: 2026-12-01. Builds on `2026-11-30-gtafits-app-design.md`. Scott asked for all four suggested improvements, then had the signing key deleted from the dev container.

## What changed and why

1. **Leftover review minors fixed:**
   - A shared or launch link only opens on a fresh launch or a new intent, never when Android restores the app.
   - Trailing punctuation is stripped from shared links.
   - An unchanged fix-script download no longer rewrites the cache, so "Fix script updated" shows when the rules actually changed.
   - Only `main` publishes Releases.
   - Small cleanups: tab progress on switch, no dead return value.
2. **"Only show stores I can shop at"** (`settings.buyNow` in `gfp:settings`). A store is available when it isn't edition-locked and is either open from the start or marked found.
   - On the store list, unavailable stores are hidden.
   - On item pages, a note shows when no available store sells the item.
   - The logic lives in the userscript (version 1.1.0), so later tweaks ship without a reinstall.
   - Toggles: My game, and the script's own ⚙ panel when it's used as a desktop userscript.
3. **Favourites.** A toolbar star on gtafits.com pages saves `{url, title}` (canonical URL, newest first) in SharedPreferences key `favourites`. My game lists them: tap opens, long-press removes. Phone only, no account.
4. **Launcher shortcuts:** static shortcuts for Stores and Map, sent as VIEW intents for `https://gtafits.com/stores` and `/map` into the existing link routing.

## Tests

- JVM: `FavouritesTest`, plus new cases in `LinksTest` (trailing punctuation) and `FixScriptTest` (unchanged copy keeps its date).
- Browser: `tests/userscript.test.cjs` runs the userscript in Chromium against fake gtafits pages. It covers the pushState dedupe, the buy-now filter on the store list and the item-page note.

## Round 2: self-update (Scott chose options A and C)

Scott didn't want to download an APK by hand for each update. The app now:
- downloads a newer release's `.apk` asset into `cacheDir/updates/update-v<n>.apk` (a temp file, then rename; an earlier finished download is reused)
- installs it with a `PackageInstaller` session using `USER_ACTION_NOT_REQUIRED` on API 31+
- **A:** offers "Update ready — Install now / Later"
- **C:** installs in `onStop` when the user leaves the app

Rules:
- A background install that needs user action is ignored and offered again on the next open. Starting activities from the background is blocked anyway.
- Android's same-signature check is the integrity guarantee.
- If the download fails, the app falls back to opening the release page.
- Stale downloads are deleted on each check.
- Needs `REQUEST_INSTALL_PACKAGES`. The first update asks the user to allow installs from GTA Fits.
- v2 has the old updater, so v3 is installed through the browser once.

## Round 3: Ultimate badge on outfit cards

Scott wants to see from the feed which outfits contain pieces from Ultimate-only stores, without hiding them.
- Feed cards don't list stores. Fetching every outfit page in the background would be the automated fetching the site's robots.txt forbids, so the script learns as Scott browses instead.
- Opening `/outfit/<id>` records how many Ultimate-only stores it uses, in localStorage `gfp:outfits`. An outfit that no longer has any is removed.
- Any link to a remembered outfit then gets a badge:
  - `🔒 Ultimate items` on Standard
  - `★ Ultimate items` on Ultimate
  - laid over the picture when the link is an image card
- Outfits never opened stay unmarked.
- Userscript 1.2.0. It ships through the remote fix-script update, with no APK.

## Round 4: update check without the GitHub API

On the phone, "Check for updates" said it couldn't check, and "Update ready" never appeared. The likely cause is the unauthenticated GitHub API limit: 60 requests an hour per IP, and mobile networks share IPs (CGNAT).
- `Updates.latest()` now reads the `Location` of `https://github.com/almostworkingdev/gtafits-app/releases/latest`, which redirects to `/releases/tag/vN`, and builds the APK URL as `/releases/download/vN/gtafits.apk`.
- No API calls remain.
- A failed manual check shows the reason.
- Phones on v4 or older still use the API check, so this version is installed through the browser once.
