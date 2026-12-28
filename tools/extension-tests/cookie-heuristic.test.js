'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { runInNewContext } = require('node:vm');
const source = readFileSync(require.resolve(
  '../../app/src/main/assets/farbling_extension/cookie-heuristic.js'
), 'utf8');

// Run the content script with a deterministic clock and a document without banners.
function page() {
  let now = 0, id = 0, mutate, reply;
  const timers = new Map(), frames = [], scans = [];
  const document = { body: {}, querySelectorAll(selector) {
    if (selector !== '*' && selector !== 'iframe') scans.push(now);
    return [];
  } };
  const window = {
    location: { href: 'https://example.test/' }, addEventListener() {},
    setTimeout(fn, delay) {
      timers.set(++id, { fn, at: now + delay });
      return id;
    },
    clearTimeout(key) { timers.delete(key); }
  };
  const port = {
    onMessage: { addListener(fn) { reply = fn; } }, postMessage() {}, disconnect() {}
  };
  runInNewContext(source, {
    window, document, history: {}, URL, performance: { now: () => now },
    Node: { ELEMENT_NODE: 1 }, MouseEvent: class {},
    browser: { runtime: { connect: () => port } },
    requestAnimationFrame(fn) { frames.push(fn); },
    MutationObserver: class {
      constructor(fn) { mutate = fn; }
      observe() {}
      disconnect() { mutate = null; }
    }
  });
  const state = allowlisted => reply({ type: 'cookie-consent/state', enabled: true, allowlisted });
  state(false);
  return {
    document, scans, state, mutate: () => mutate(), spend(ms) { now += ms; },
    window, observing: () => !!mutate,
    frame(time) {
      now = time;
      for (const [key, timer] of timers) {
        if (timer.at <= now && timers.delete(key)) timer.fn();
      }
      frames.splice(0).forEach(fn => fn());
    }
  };
}

test('continuous changes get periodic scans and a final pass without polling', () => {
  const p = page();
  p.frame(0);
  for (let t = 10; t <= 250; t += 10) {
    p.mutate();
    p.frame(t);
  }
  p.frame(300);
  p.frame(500);
  assert.deepEqual(p.scans, [0, 100, 200, 300]);
  p.mutate();
  p.frame(510);
  assert.equal(p.scans.at(-1), 510);
});

test('a late shadow banner is rejected once and observation stops', () => {
  const p = page();
  p.frame(0);
  let clicks = 0;
  p.window.getComputedStyle = () => ({ position: 'fixed' });
  const element = {
    nodeType: 1, ownerDocument: p.document,
    getBoundingClientRect: () => ({ width: 100, height: 50 })
  };
  const button = {
    ...element, textContent: 'Reject all', dispatchEvent() {}, click() { clicks++; }
  };
  const banner = {
    ...element, textContent: 'Cookie consent', querySelector: () => null,
    querySelectorAll: () => [button]
  };
  const shadowRoot = { querySelectorAll: selector => selector === '*' ? [] : [banner] };
  p.document.querySelectorAll = selector => selector === '*' ? [{ shadowRoot }] : [];
  p.mutate();
  p.frame(50);
  assert.equal(clicks, 0);
  p.frame(100);
  p.frame(200);
  assert.equal(clicks, 1);
  assert.equal(p.observing(), false);
});

test('a site exclusion cancels pending work', () => {
  const p = page();
  p.frame(0);
  p.mutate();
  p.state(true);
  p.frame(150);
  assert.deepEqual(p.scans, [0]);
});

test('an expensive selector skips shadow discovery in the same pass', () => {
  const p = page();
  let walks = 0;
  p.document.querySelectorAll = selector => {
    if (selector === '*') walks++;
    else if (selector !== 'iframe') p.spend(6);
    return [];
  };
  p.frame(0);
  assert.equal(walks, 0);
});

test('the shadow walk stops between batches when the budget expires', () => {
  const p = page();
  let reads = 0;
  const element = { get shadowRoot() { reads++; p.spend(0.1); return null; } };
  p.document.querySelectorAll = selector => selector === '*' ? Array(1000).fill(element) : [];
  p.frame(0);
  assert.equal(reads, 64);
});
