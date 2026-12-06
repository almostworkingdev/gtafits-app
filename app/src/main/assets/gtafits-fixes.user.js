// ==UserScript==
// @name         GTA 6 Fits – Fixes
// @namespace    hausofstezi.gtafits
// @version      1.2.1-test-noback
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
  // TEST: back fix off, to see if it stops the feed filter from updating after the first use.
  const realPush = history.pushState;
  if (false) history.pushState = function (state, title, url) {
    try {
      const next = new URL(url == null ? location.href : url, location.href);
      if (next.href === location.href) return history.replaceState(state, title, url);
    } catch (e) { /* fall through */ }
    return realPush.apply(history, arguments);
  };

  /* ---------- 2. STORE UNLOCK DATA ----------
     Keyed by the store ID in gtafits.com/stores/<id>.
     Sources: Kotaku, OutputLag, GTA6Gang, Sportskeeda guides (Nov 2026). */
  const ULT = 'ult', START = 'start', NOTE = 'note';
  const STORES = {
    '638874329':  { t: ULT,   msg: 'Ultimate Edition only (Stockyard). Closed on Standard unless you buy the Ultimate upgrade.' },
    '375274452':  { t: ULT,   msg: 'Ultimate Edition only tattoo parlour. Closed on Standard.' },
    '717504222':  { t: ULT,   msg: 'Ultimate Edition only salon (Hamlet). Closed on Standard. Signature looks unlock in Chapter 2.' },
    '1991736778': { t: START, msg: 'Open from the start, in Key Lento (Chapter 1).' },
    '1736713558': { t: START, msg: 'Open from the start, in the Key Lento artist village (Chapter 1).' },
    '449669182':  { t: START, msg: 'Open from the start, in Key Lento (Chapter 1).' },
    '2000511885': { t: START, msg: 'Open from the start, in Key Lento (Chapter 1).' },
    '283577974':  { t: START, msg: 'Open from the start, in Key Lento (Chapter 1).' },
    '1657168643': { t: START, msg: 'In Key Lento, available early in the game.' },
    '565190416':  { t: NOTE,  msg: 'Chapter 1 only. This yard sale disappears after Chapter 1, so buy what you want before moving on.' },
    '1392389049': { t: NOTE,  msg: 'Yard sales open in Chapter 2.' },
    '1065288401': { t: NOTE,  msg: 'Opens once you reach Hamlet.' },
    '546385998':  { t: NOTE,  msg: 'Opens once you reach Vice-Dale County.' },
  };
  const DEFAULT_MSG = 'Has to be discovered. Drive through its area to reveal it on the map; it isn\'t unlocked automatically.';

  /* ---------- settings ---------- */
  const K = 'gfp:settings', KF = 'gfp:found', KO = 'gfp:outfits';
  const load = (k, d) => { try { return Object.assign(d, JSON.parse(localStorage.getItem(k) || '{}')); } catch (e) { return d; } };
  const save = (k, v) => { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} };
  const settings = load(K, { edition: 'standard', hideLocked: false, buyNow: false });
  const found = load(KF, {});
  const outfits = load(KO, {}); // outfit id -> number of Ultimate-only stores, learned when the outfit is opened

  const idFromHref = (href) => { const m = /\/stores\/(\d+)/.exec(href || ''); return m ? m[1] : null; };
  const info = (id) => STORES[id] || { t: 'discover', msg: DEFAULT_MSG };
  const locked = (id) => info(id).t === ULT && settings.edition === 'standard';
  // "Can shop here now": not edition-locked, and either open from the start or marked found
  const available = (id) => !locked(id) && (info(id).t === START || !!found[id]);

  function badgeFor(id) {
    const i = info(id);
    if (i.t === ULT) return settings.edition === 'standard'
      ? ['gfp-red', '🔒 Ultimate only'] : ['gfp-gold', '★ Ultimate'];
    if (i.t === START) return ['gfp-green', 'Open from start'];
    if (found[id]) return ['gfp-green', '✓ Found'];
    if (i.t === NOTE) return ['gfp-blue', 'ⓘ ' + i.msg.split('.')[0]];
    return null; // most stores need discovering, so only the exceptions get a badge
  }

  /* ---------- styles ---------- */
  const css = `
  .gfp-b{display:inline-block;margin:4px 0 0 6px;padding:2px 7px;border-radius:999px;font:600 11px/1.5 system-ui,sans-serif;
    letter-spacing:.02em;text-transform:none;vertical-align:middle;white-space:nowrap;max-width:100%;overflow:hidden;text-overflow:ellipsis}
  .gfp-red{background:#3a0d14;color:#ff6b81;border:1px solid #ff6b81}
  .gfp-gold{background:#2e2408;color:#f5c542;border:1px solid #f5c542}
  .gfp-green{background:#0c2a1a;color:#4ade80;border:1px solid #4ade80}
  .gfp-blue{background:#0c1d33;color:#7cc4ff;border:1px solid #7cc4ff}
  .gfp-grey{background:#1d1f27;color:#aab;border:1px solid #556}
  .gfp-box{margin:14px 0;padding:14px 16px;border-radius:10px;font:14px/1.5 system-ui,sans-serif;color:#eee;background:#16181f;border-left:4px solid #556}
  .gfp-box.gfp-red{border-left-color:#ff6b81;color:#ffd5dc}.gfp-box.gfp-gold{border-left-color:#f5c542}
  .gfp-box.gfp-green{border-left-color:#4ade80}.gfp-box.gfp-blue{border-left-color:#7cc4ff}
  .gfp-box button,.gfp-panel button{margin-top:8px;padding:6px 12px;border-radius:6px;border:0;background:#ff3d8b;color:#fff;font:600 13px system-ui;cursor:pointer}
  .gfp-fab{position:fixed;right:14px;bottom:14px;z-index:2147483646;width:48px;height:48px;border-radius:50%;border:0;
    background:#ff3d8b;color:#fff;font:700 20px system-ui;box-shadow:0 4px 14px rgba(0,0,0,.5);cursor:pointer}
  .gfp-panel{position:fixed;right:14px;bottom:72px;z-index:2147483647;width:min(320px,calc(100vw - 28px));padding:16px;border-radius:12px;
    background:#111318;color:#eee;font:14px/1.5 system-ui,sans-serif;box-shadow:0 8px 30px rgba(0,0,0,.6);border:1px solid #333}
  .gfp-panel h3{margin:0 0 10px;font-size:16px}.gfp-panel label{display:flex;gap:8px;align-items:center;margin:8px 0}
  .gfp-panel .gfp-seg{display:flex;gap:6px}.gfp-panel .gfp-seg button{flex:1;background:#2a2d36;margin:0}
  .gfp-panel .gfp-seg button.on{background:#ff3d8b}.gfp-small{color:#999;font-size:12px}
  .gfp-over{position:absolute;top:8px;left:8px;margin:0;z-index:5;box-shadow:0 2px 6px rgba(0,0,0,.5)}
  .gfp-hidden{display:none!important}`;

  /* ---------- page patching ---------- */
  function annotateLinks() {
    const root = document.querySelector('main') || document.body;
    root.querySelectorAll('a[href*="/stores/"]').forEach((a) => {
      const id = idFromHref(a.getAttribute('href'));
      if (!id) return;
      const badge = badgeFor(id);
      const key = badge ? badge.join('') : 'none';
      if (a.dataset.gfp === key) return;
      a.querySelectorAll(':scope > .gfp-b').forEach((b) => b.remove());
      a.dataset.gfp = key;
      if (badge) {
        const b = document.createElement('span');
        b.className = 'gfp-b ' + badge[0];
        b.textContent = badge[1];
        b.title = info(id).msg;
        a.appendChild(b);
        // the site truncates store names to one line; let badged ones wrap
        if (getComputedStyle(a).textOverflow === 'ellipsis') a.style.whiteSpace = 'normal';
      }
      // Hide Ultimate-only store cards on the store list if asked to
      const isList = /^\/stores\/?$/.test(location.pathname);
      const hide = (settings.hideLocked && locked(id)) || (settings.buyNow && !available(id));
      (a.closest('.rounded-card') || a).classList.toggle('gfp-hidden', isList && hide);
    });
  }

  function annotateOutfits() {
    // Feed cards don't list stores, so only outfits opened before can be marked
    const root = document.querySelector('main') || document.body;
    root.querySelectorAll('a[href*="/outfit/"]').forEach((a) => {
      const m = /\/outfit\/([^/?#]+)/.exec(a.getAttribute('href') || '');
      if (!m) return;
      const badge = !outfits[m[1]] ? null
        : settings.edition === 'standard' ? ['gfp-red', '🔒 Ultimate items'] : ['gfp-gold', '★ Ultimate items'];
      const key = badge ? badge.join('') : 'none';
      if (a.dataset.gfpo === key) return;
      a.querySelectorAll(':scope > .gfp-b').forEach((b) => b.remove());
      a.dataset.gfpo = key;
      if (!badge) return;
      const b = document.createElement('span');
      b.className = 'gfp-b ' + badge[0];
      b.textContent = badge[1];
      b.title = 'This outfit has pieces from Ultimate Edition-only stores';
      if (a.querySelector('img')) { // a picture card: put the badge over the picture
        b.classList.add('gfp-over');
        if (getComputedStyle(a).position === 'static') a.style.position = 'relative';
      }
      a.appendChild(b);
    });
  }

  function storePageBox() {
    const id = idFromHref(location.pathname);
    const h1 = document.querySelector('main h1');
    const old = document.getElementById('gfp-store');
    if (!id || !h1) { if (old) old.remove(); return; }
    if (old && old.dataset.id === id && old.dataset.v === settings.edition + !!found[id]) return;
    if (old) old.remove();
    const i = info(id);
    const cls = (badgeFor(id) || ['gfp-grey'])[0];
    const box = document.createElement('div');
    box.id = 'gfp-store'; box.dataset.id = id; box.dataset.v = settings.edition + !!found[id];
    box.className = 'gfp-box ' + cls;
    let html = '<b>How to get here:</b> ' + i.msg;
    if (i.t === ULT && settings.edition === 'standard') html += '<br><b>You\'re set to Standard Edition, so you can\'t shop here.</b>';
    box.innerHTML = html;
    if (i.t !== ULT && i.t !== START) {
      const btn = document.createElement('button');
      btn.textContent = found[id] ? '✓ Found — tap to undo' : 'Mark as found in my game';
      btn.onclick = () => { found[id] ? delete found[id] : (found[id] = true); save(KF, found); refresh(true); };
      box.appendChild(document.createElement('br'));
      box.appendChild(btn);
    }
    h1.insertAdjacentElement('afterend', box);
  }

  function storeListNote() {
    const old = document.getElementById('gfp-list');
    const h1 = document.querySelector('main h1');
    if (!/^\/stores\/?$/.test(location.pathname) || !h1) { if (old) old.remove(); return; }
    const v = settings.edition + settings.buyNow;
    if (old && old.dataset.v === v) return;
    if (old) old.remove();
    const box = document.createElement('div');
    box.id = 'gfp-list'; box.dataset.v = v; box.className = 'gfp-box gfp-blue';
    box.innerHTML = '<b>Stores aren\'t unlocked automatically.</b> Unless a store is marked <span class="gfp-b gfp-green">Open from start</span>, ' +
      'you have to discover it by driving through its area. ' +
      (settings.edition === 'standard'
        ? '<span class="gfp-b gfp-red">🔒 Ultimate only</span> stores are closed on your Standard Edition. '
        : 'You\'re set to Ultimate, so <span class="gfp-b gfp-gold">★ Ultimate</span> stores are open to you. ') +
      'Tap a store for its unlock details, and mark the ones you\'ve found.' +
      (settings.buyNow ? ' <b>Showing only stores you can shop at.</b>' : '');
    h1.insertAdjacentElement('afterend', box);
  }

  function lockedSummary() {
    // On outfit and item pages: warn if pieces only come from stores you can't use
    const old = document.getElementById('gfp-sum');
    const isOutfit = /^\/outfit\//.test(location.pathname);
    const isItem = /^\/items\/[^/]+$/.test(location.pathname);
    if (!isOutfit && !isItem) { if (old) old.remove(); return; }
    const ids = [...document.querySelectorAll('main a[href*="/stores/"]')].map((a) => idFromHref(a.getAttribute('href'))).filter(Boolean);
    const h1 = document.querySelector('main h1');
    const oid = (/^\/outfit\/([^/?#]+)/.exec(location.pathname) || [])[1];
    if (oid && ids.length) { // remember for the feed badge; edition-independent
      const n = new Set(ids.filter((id) => info(id).t === ULT)).size;
      if ((outfits[oid] || 0) !== n) { if (n) outfits[oid] = n; else delete outfits[oid]; save(KO, outfits); }
    }
    let msg = '';
    if (isItem && ids.length && ids.every(locked)) msg = '🔒 This item is only sold at Ultimate Edition stores, so you can\'t buy it on Standard.';
    else if (isItem && settings.buyNow && ids.length && !ids.some(available)) msg = '🛒 None of the stores you can shop at sell this yet. Find one of the stores below first.';
    if (isOutfit) { const n = new Set(ids.filter(locked)).size; if (n) msg = `🔒 ${n} store${n > 1 ? 's' : ''} in this outfit ${n > 1 ? 'are' : 'is'} Ultimate Edition only. Pieces marked "Ultimate only" can't be bought on Standard.`; }
    if (!msg || !h1) { if (old) old.remove(); return; }
    if (old && old.textContent === msg) return;
    if (old) old.remove();
    const box = document.createElement('div');
    box.id = 'gfp-sum'; box.className = 'gfp-box gfp-red'; box.textContent = msg;
    (h1.closest('header') || h1).insertAdjacentElement('afterend', box);
  }

  function panel() {
    if (document.getElementById('gfp-fab')) return;
    const fab = document.createElement('button');
    fab.id = 'gfp-fab'; fab.className = 'gfp-fab'; fab.textContent = '⚙'; fab.title = 'GTA Fits fixes';
    const p = document.createElement('div');
    p.className = 'gfp-panel gfp-hidden';
    const draw = () => {
      p.innerHTML = `<h3>My game</h3>
        <div class="gfp-seg"><button data-e="standard" class="${settings.edition === 'standard' ? 'on' : ''}">Standard</button>
        <button data-e="ultimate" class="${settings.edition === 'ultimate' ? 'on' : ''}">Ultimate</button></div>
        <label><input type="checkbox" ${settings.hideLocked ? 'checked' : ''} data-h> Hide Ultimate-only stores in the store list</label>
        <label><input type="checkbox" ${settings.buyNow ? 'checked' : ''} data-b> Only show stores I can shop at</label>
        <div class="gfp-small">${Object.keys(found).length} stores marked as found.</div>
        <button data-r>Clear found stores</button>
        <div class="gfp-small" style="margin-top:10px">Unlock info comes from game guides and may change with updates.</div>`;
      p.querySelectorAll('[data-e]').forEach((b) => b.onclick = () => { settings.edition = b.dataset.e; save(K, settings); draw(); refresh(true); });
      p.querySelector('[data-h]').onchange = (e) => { settings.hideLocked = e.target.checked; save(K, settings); refresh(true); };
      p.querySelector('[data-b]').onchange = (e) => { settings.buyNow = e.target.checked; save(K, settings); refresh(true); };
      p.querySelector('[data-r]').onclick = () => { for (const k in found) delete found[k]; save(KF, found); draw(); refresh(true); };
    };
    draw();
    fab.onclick = () => p.classList.toggle('gfp-hidden');
    document.body.append(p, fab);
  }

  let busy = false;
  function refresh(force) {
    if (busy) return;
    busy = true;
    if (force) document.querySelectorAll('[data-gfp],[data-gfpo]').forEach((a) => { delete a.dataset.gfp; delete a.dataset.gfpo; });
    try { annotateLinks(); annotateOutfits(); storeListNote(); storePageBox(); lockedSummary(); panel(); } finally { busy = false; }
  }

  function start() {
    const st = document.createElement('style'); st.textContent = css; document.head.appendChild(st);
    refresh();
    let t;
    new MutationObserver(() => { if (busy) return; clearTimeout(t); t = setTimeout(refresh, 150); })
      .observe(document.body, { childList: true, subtree: true });
    addEventListener('popstate', () => setTimeout(refresh, 200));
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();
