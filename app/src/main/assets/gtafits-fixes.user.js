// ==UserScript==
// @name         GTA 6 Fits – Fixes
// @namespace    hausofstezi.gtafits
// @version      1.1.0-test-back-fix-only
// @description  Fixes the back button, marks Ultimate Edition-only stores, and shows how each store unlocks on gtafits.com
// @match        https://gtafits.com/*
// @match        https://www.gtafits.com/*
// @run-at       document-start
// @grant        none
// @inject-into  page
// ==/UserScript==

(function () {
  'use strict';

  /* ---------- 1. BACK BUTTON FIX ----------
     The site pushes the same URL into history twice when you open a page,
     so "back" lands on a copy of the page or skips past where you were.
     Pushing a URL you're already on now replaces it instead. */
  const realPush = history.pushState;
  history.pushState = function (state, title, url) {
    try {
      const next = new URL(url == null ? location.href : url, location.href);
      if (next.href === location.href) return history.replaceState(state, title, url);
    } catch (e) { /* fall through */ }
    return realPush.apply(history, arguments);
  };

  // TEST BUILD: only the back-button fix, to find what breaks the outfit filters in the app.
})();
