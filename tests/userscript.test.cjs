// Runs the fixes userscript in Chromium against fake gtafits pages (no network).
// Usage: node tests/userscript.test.cjs
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');
const assert = require('assert');

const script = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/gtafits-fixes.user.js'), 'utf8');
const pages = {
  '/stores': `<main><h1>Stores</h1><div class="grid">
      <a class="rounded-card" href="/stores/638874329">Stock 305</a>
      <a class="rounded-card" href="/stores/1991736778">Billie's Gift Shop</a>
      <a class="rounded-card" href="/stores/111">Some Store</a></div></main>`,
  '/items/shirt': `<main><header><h1>Shirt</h1></header><a href="/stores/111">Some Store</a></main>`,
};

async function open(browser, url, settings, found) {
  const ctx = await browser.newContext();
  await ctx.route('https://gtafits.com/**', (r) =>
    r.fulfill({ contentType: 'text/html', body: `<!doctype html><html><head></head><body>${pages[new URL(r.request().url()).pathname] || ''}</body></html>` }));
  await ctx.addInitScript(([s, f]) => {
    localStorage.setItem('gfp:settings', s);
    localStorage.setItem('gfp:found', f);
  }, [JSON.stringify(settings), JSON.stringify(found)]);
  await ctx.addInitScript(script);
  const page = await ctx.newPage();
  await page.goto('https://gtafits.com' + url);
  await page.waitForTimeout(300);
  return page;
}

const visible = (page) => page.$$eval('a.rounded-card', (as) => as.filter((a) => !a.classList.contains('gfp-hidden')).map((a) => a.getAttribute('href')));

(async () => {
  const browser = await chromium.launch();
  let page;

  page = await open(browser, '/stores', { edition: 'standard' }, {});
  assert.deepStrictEqual(await visible(page), ['/stores/638874329', '/stores/1991736778', '/stores/111'], 'buy-now off shows all');
  assert.match(await page.textContent('a[href="/stores/638874329"]'), /Ultimate only/);
  const [before, after] = await page.evaluate(() => { const b = history.length; history.pushState({}, '', location.href); return [b, history.length]; });
  assert.strictEqual(after, before, 'pushing the current URL must not add a history entry');

  page = await open(browser, '/stores', { edition: 'standard', buyNow: true }, {});
  assert.deepStrictEqual(await visible(page), ['/stores/1991736778'], 'buy-now hides locked and undiscovered stores');
  assert.match(await page.textContent('#gfp-list'), /only stores you can shop at/);

  page = await open(browser, '/stores', { edition: 'ultimate', buyNow: true }, { 111: true });
  assert.deepStrictEqual(await visible(page), ['/stores/1991736778', '/stores/111'], 'found stores show; Ultimate still needs discovering');

  page = await open(browser, '/items/shirt', { edition: 'standard', buyNow: true }, {});
  assert.match(await page.textContent('#gfp-sum'), /None of the stores you can shop at/);

  page = await open(browser, '/items/shirt', { edition: 'standard', buyNow: true }, { 111: true });
  assert.strictEqual(await page.$('#gfp-sum'), null, 'no warning when a found store sells it');

  await browser.close();
  console.log('userscript tests passed');
})().catch((e) => { console.error(e.message); process.exit(1); });
