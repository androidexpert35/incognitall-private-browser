'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const EXTENSION = path.join(__dirname, '../../app/src/main/assets/farbling_extension');

/** The scripts of the background page with only the browser functions they use. */
function start() {
  const page = { styles: [], timers: [], sent: [] };
  const context = vm.createContext({
    URL,
    setTimeout: (run, delay) => page.timers.push({ run, delay }),
    document: {
      createDocumentFragment: () => ({
        querySelector: (selector) => { if (/[{]|:unknown/.test(selector)) throw new Error('invalid'); },
      }),
    },
    browser: {
      webRequest: { onBeforeRequest: { addListener: (listener) => { page.judge = listener; } } },
      runtime: { onMessage: { addListener: (listener) => { page.message = listener; } } },
      tabs: { insertCSS: (tab, style) => { page.styles.push(style.code); return Promise.resolve(); } },
    },
  });
  for (const file of ['network-filter.js', 'cosmetic-filter.js', 'content-blocker.js']) {
    vm.runInContext(fs.readFileSync(path.join(EXTENSION, file), 'utf8'), context);
  }
  page.blocker = context.ContentBlocker;
  page.blocker.connect((message) => page.sent.push(message));
  return page;
}

function ready(page, rules = {}, isCookieSiteAllowed = () => false) {
  for (const kind of ['adNetwork', 'cookieNetwork', 'adCosmetic', 'cookieCosmetic']) {
    page.blocker.setRules(kind, rules[kind] || '');
  }
  page.blocker.setAdBlockingOn(true);
  page.blocker.setCookiePolicy(isCookieSiteAllowed);
}

const request = (url, more = {}) =>
  ({ url, type: 'script', documentUrl: 'https://news.example/', frameAncestors: [], ...more });
const sender = (url) => ({ url, frameId: 0, tab: { id: 1, url } });
const isRefused = (answer) => !!(answer && answer.cancel);

test('requests made before the lists arrive wait for them', async () => {
  const page = start();
  const answer = page.judge(request('https://ads.example/a.js'));
  assert.equal(page.judge(request('https://ads.example/', { type: 'main_frame' })), undefined);

  ready(page, { adNetwork: '||ads.example^' });

  assert.equal(isRefused(await answer), true);
});

test('requests stop waiting when the lists never arrive', async () => {
  const page = start();
  const answer = page.judge(request('https://ads.example/a.js'));
  page.timers.forEach((timer) => timer.run());

  assert.equal(await answer, undefined);
  assert.equal(page.judge(request('https://ads.example/b.js')), undefined);
});

test('a page that waited asks again, so its style never reaches the next page', async () => {
  const page = start();
  const answer = page.message({ type: 'cosmetic/start' }, sender('https://old.example/'));
  ready(page, { adCosmetic: 'old.example###content' });

  assert.equal((await answer).asksAgain, true);
  assert.deepEqual(page.styles, []);
});

test('a frame without an address of its own counts as part of the page', () => {
  const page = start();
  ready(page, { adNetwork: '||t.example^$third-party' });
  const frame = { documentUrl: undefined, frameAncestors: [{ url: 'https://news.example/' }] };

  assert.equal(isRefused(page.judge(request('https://t.example/a.js', frame))), true);
});

test('exceptions of the lists apply to the common cookie notices', async () => {
  const page = start();
  ready(page, {
    cookieCosmetic: 'shop.example#@##didomi-host',
    cookieNetwork: '@@||plain.example^$generichide',
  });
  const names = { type: 'cosmetic/names', names: ['#didomi-host'] };

  assert.equal((await page.message(names, sender('https://other.example/'))).notices.length, 1);
  assert.equal((await page.message(names, sender('https://shop.example/'))).notices.length, 0);
  assert.equal((await page.message(names, sender('https://plain.example/'))).notices.length, 0);
});

test('switches, allowed cookie sites and pages with an exception', () => {
  const page = start();
  ready(page, {
    adNetwork: '||ads.example^\n@@||free.example^$document',
    cookieNetwork: '||notice.example^',
  }, (url) => url.includes('bank.example'));
  const from = (documentUrl) => ({ documentUrl });

  assert.equal(isRefused(page.judge(request('https://notice.example/a.js'))), true);
  assert.equal(isRefused(page.judge(request('https://notice.example/a.js', from('https://bank.example/')))), false);
  assert.equal(isRefused(page.judge(request('https://ads.example/a.js', from('https://bank.example/')))), true);
  assert.equal(isRefused(page.judge(request('https://ads.example/a.js', from('https://free.example/')))), false);
  page.blocker.setAdBlockingOn(false);
  assert.equal(isRefused(page.judge(request('https://ads.example/a.js'))), false);
  assert.equal(isRefused(page.judge(request('https://notice.example/a.js'))), true);
});
