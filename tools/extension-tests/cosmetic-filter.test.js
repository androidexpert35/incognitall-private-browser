'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { RuleSet, toCss } =
  require('../../app/src/main/assets/farbling_extension/cosmetic-filter.js');
const { domainNames } =
  require('../../app/src/main/assets/farbling_extension/network-filter.js');

const isValid = (selector) => !selector.includes(':has-text(');

function hidden(rules, host, pageNames = []) {
  const set = new RuleSet(rules.join('\n'), isValid);
  const names = domainNames(host);
  return {
    site: set.siteSelectors(names),
    nameless: set.namelessSelectors(names),
    named: set.namedSelectors(names, pageNames),
  };
}

test('selectors for one site keep their spaces', () => {
  const rules = ['shop.example##div > p.note', 'other.example##.x', 'market.*##.y'];
  assert.deepEqual(hidden(rules, 'www.shop.example').site, ['div > p.note']);
  assert.deepEqual(hidden(rules, 'market.co.uk').site, ['.y']);
  assert.deepEqual(hidden(rules, 'myshop.example').site, []);
});

test('named selectors wait for the page', () => {
  const rules = ['##.ad-box', '###banner > a', '##div.ad-box[data-x]', '##a[href^="https://ads."]', '##.a, .b'];
  const none = hidden(rules, 'x.example');
  assert.deepEqual(none.nameless, ['a[href^="https://ads."]', '.a, .b']);
  assert.deepEqual(none.named, []);
  assert.deepEqual(hidden(rules, 'x.example', ['.ad-box', '#banner', '.ad']).named,
    ['.ad-box', 'div.ad-box[data-x]', '#banner > a']);
});

test('escaped names are not cut short', () => {
  assert.deepEqual(hidden(['##.md\\:ad'], 'x.example').nameless, ['.md\\:ad']);
});

test('exceptions', () => {
  const rules = [
    '##.ad', '##.box', '##[ad]', 'x.example##.own', '~y.example##.far',
    'x.example#@#.ad', '#@#.box', 'x.example#@#[ad]', 'x.example#@?#.own',
  ];
  const names = ['.ad', '.box', '.far'];
  assert.deepEqual(hidden(rules, 'x.example', names), { site: [], nameless: [], named: ['.far'] });
  assert.deepEqual(hidden(rules, 'y.example', names), { site: [], nameless: ['[ad]'], named: ['.ad'] });
});

test('a site left out of a general rule can have the same rule of its own', () => {
  const rules = ['~shop.example##.promo', 'shop.example##.promo'];
  assert.deepEqual(hidden(rules, 'shop.example', ['.promo']), { site: ['.promo'], nameless: [], named: [] });
});

test('rules that are not plain styles are dropped', () => {
  const rules = [
    'x.example#$#abort-on-property-read a', 'x.example##+js(set, a, b)', 'x.example##^script',
    'x.example#?#.a:has-text(Ad)', 'x.example#@$#.b', '! comment ##.c', '||ads.example^',
  ];
  assert.deepEqual(hidden(rules, 'x.example').site, []);
  assert.deepEqual(hidden(['x.example#?#div:-abp-has(.ad)'], 'x.example').site, ['div:has(.ad)']);
});

test('style', () => {
  assert.equal(toCss(['.a', '.b']), '.a,\n.b{display:none!important}');
  assert.equal(toCss([]), '');
});
