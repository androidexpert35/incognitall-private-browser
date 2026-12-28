'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { RuleSet, TYPE, fromWebRequest, registrableDomain, domainNames } =
  require('../../app/src/main/assets/farbling_extension/network-filter.js');

const PAGE = 'https://news.example/';

function blocks(rules, url, { page = PAGE, type = 'script' } = {}) {
  const set = new RuleSet(rules.join('\n'));
  const request = fromWebRequest(url, page, type);
  return set.isAlwaysBlocked(request) || (set.isBlocked(request) && !set.isExcepted(request));
}

test('host rule covers the host and its subdomains only', () => {
  const rules = ['||ads.example^'];
  assert.equal(blocks(rules, 'https://ads.example/a.js'), true);
  assert.equal(blocks(rules, 'https://cdn.ads.example/a.js'), true);
  assert.equal(blocks(rules, 'https://ADS.example:8443/a.js'), true);
  assert.equal(blocks(rules, 'https://myads.example/a.js'), false);
  assert.equal(blocks(rules, 'https://ads.example.org/a.js'), false);
  assert.equal(blocks(rules, 'https://shop.example/?from=ads.example'), false);
});

test('host rule with a path', () => {
  const rules = ['||cdn.example/ads/*/banner^'];
  assert.equal(blocks(rules, 'https://cdn.example/ads/12/banner?x=1'), true);
  assert.equal(blocks(rules, 'https://cdn.example/ads/12/banner'), true);
  assert.equal(blocks(rules, 'https://cdn.example/ads/12/banners'), false);
  assert.equal(blocks(rules, 'https://other.example/cdn.example/ads/12/banner'), false);
});

test('start of a host name', () => {
  assert.equal(blocks(['||adserver.'], 'https://adserver.shop.example/a.js'), true);
  assert.equal(blocks(['||adserver.'], 'https://shop.example/adserver.js'), false);
});

test('address fragments, anchors and separators', () => {
  assert.equal(blocks(['/adframe.'], 'https://x.example/js/adframe.js'), true);
  assert.equal(blocks(['/adframe.'], 'https://x.example/js/loadframe.js'), false);
  assert.equal(blocks(['-ad-300x'], 'https://x.example/img-ad-300x250.png'), true);
  assert.equal(blocks(['|https://x.example/ad'], 'https://x.example/ad.js'), true);
  assert.equal(blocks(['|https://x.example/ad'], 'https://y.example/?u=https://x.example/ad'), false);
  assert.equal(blocks(['/pixel.gif|'], 'https://x.example/pixel.gif'), true);
  assert.equal(blocks(['/pixel.gif|'], 'https://x.example/pixel.gif?a'), false);
  assert.equal(blocks(['&ad_id=*&slot='], 'https://x.example/?a&ad_id=1&slot=2'), true);
});

test('regular expressions', () => {
  const rules = ['/^https?:\\/\\/[a-z]{8}\\.example\\/\\d+$/$script,domain=news.example'];
  assert.equal(blocks(rules, 'https://abcdefgh.example/12'), true);
  assert.equal(blocks(rules, 'https://abcdefgh.example/x'), false);
  assert.equal(blocks(rules, 'https://abcdefgh.example/12', { page: 'https://other.example/' }), false);
});

test('request types', () => {
  assert.equal(blocks(['||a.example^$image'], 'https://a.example/x', { type: 'imageset' }), true);
  assert.equal(blocks(['||a.example^$image'], 'https://a.example/x'), false);
  assert.equal(blocks(['||a.example^$~script'], 'https://a.example/x'), false);
  assert.equal(blocks(['||a.example^$~script'], 'https://a.example/x', { type: 'image' }), true);
  assert.equal(blocks(['||a.example^$subdocument'], 'https://a.example/x', { type: 'sub_frame' }), true);
  assert.equal(blocks(['||a.example^'], 'https://a.example/x', { type: 'csp_report' }), true);
});

test('rules for popups and whole pages leave the parts of a page alone', () => {
  assert.equal(blocks(['||a.example^$popup'], 'https://a.example/x'), false);
  assert.equal(blocks(['||a.example^$document'], 'https://a.example/x'), false);
  assert.equal(blocks(['||a.example^$popup,script'], 'https://a.example/x'), true);
});

test('own and foreign content', () => {
  const page = 'https://www.shop.co.uk/';
  const rules = ['||shop.co.uk^$third-party'];
  assert.equal(blocks(rules, 'https://static.shop.co.uk/a.js', { page }), false);
  assert.equal(blocks(rules, 'https://static.shop.co.uk/a.js', { page: 'https://other.co.uk/' }), true);
  assert.equal(blocks(['/t.js$~third-party'], 'https://static.shop.co.uk/t.js', { page }), true);
  assert.equal(blocks(rules, 'https://static.shop.co.uk/a.js', { page: '' }), false);
});

test('sites a rule is limited to', () => {
  const rules = ['/ad.js$domain=shop.example|~blog.shop.example|market.*'];
  assert.equal(blocks(rules, 'https://x.example/ad.js', { page: 'https://www.shop.example/' }), true);
  assert.equal(blocks(rules, 'https://x.example/ad.js', { page: 'https://blog.shop.example/' }), false);
  assert.equal(blocks(rules, 'https://x.example/ad.js', { page: 'https://www.market.co.uk/' }), true);
  assert.equal(blocks(rules, 'https://x.example/ad.js', { page: 'https://supermarket.it/' }), false);
  assert.equal(blocks(rules, 'https://x.example/ad.js'), false);
});

test('exceptions, important and cancelled rules', () => {
  const url = 'https://a.example/x.js';
  assert.equal(blocks(['||a.example^', '@@||a.example/x.js$script'], url), false);
  assert.equal(blocks(['||a.example^', '@@||a.example^'], url), false);
  assert.equal(blocks(['||a.example^', '@@||a.example/y.js$script'], url), true);
  assert.equal(blocks(['||a.example^$important', '@@||a.example^'], url), true);
  assert.equal(blocks(['||a.example^$script,third-party', '||a.example^$third-party,script,badfilter'], url), false);
  assert.equal(blocks(['||a.example^', '||a.example^$badfilter'], url), false);
});

test('exceptions for hiding do not allow requests', () => {
  const rules = ['||a.example^', '@@||news.example^$generichide', '@@||a.example^$elemhide'];
  assert.equal(blocks(rules, 'https://a.example/x.js'), true);
});

test('what exceptions switch off on a page', () => {
  const set = new RuleSet([
    '@@||a.example^$generichide', '@@||b.example^$document', '@@||c.example^',
    '@@||d.example^$elemhide',
  ].join('\n'));
  assert.equal(set.pageExceptions('https://www.a.example/x'), TYPE.generichide);
  assert.equal(set.pageExceptions('https://b.example/'), TYPE.document);
  assert.equal(set.pageExceptions('https://c.example/'), 0);
  assert.equal(set.pageExceptions('https://d.example/'), TYPE.elemhide);
});

test('rules that cannot be applied faithfully are dropped', () => {
  for (const rule of [
    '||a.example^$redirect=noopjs,script', '||a.example^$rewrite=abp-resource:blank-js',
    '||a.example^$csp=script-src \'none\'', '||a.example^$method=POST', '||a.example^$unknown',
    '*', '||', '^', '*$third-party', '! ||a.example^', '[Adblock Plus 2.0]', '',
    'a.example##.ad', '##script', 'a.example#$#hide', '/a.example > p',
  ]) {
    assert.equal(blocks([rule], 'https://a.example/x.js'), false, rule);
  }
});

test('an exception with an unknown option allows nothing', () => {
  assert.equal(blocks(['||a.example^', '@@||a.example^$redirect-rule'], 'https://a.example/x.js'), true);
});

test('site names', () => {
  assert.equal(registrableDomain('a.b.example.co.uk'), 'example.co.uk');
  assert.equal(registrableDomain('www.example.it'), 'example.it');
  assert.equal(registrableDomain('127.0.0.1'), '127.0.0.1');
  assert.deepEqual([...domainNames('www.shop.co.uk')],
    ['www.shop.co.uk', 'www.shop.*', 'shop.co.uk', 'shop.*', 'co.uk', 'uk']);
});
