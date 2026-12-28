'use strict';

/**
 * Reports the classes and ids of the page, so that the background page hides the ads and cookie
 * notices known by those names. The style itself is inserted by the background page.
 */
(function () {
  var SCAN_DELAY_MS = 100;
  var UNLOCK_DELAY_MS = 600;
  var UNLOCK_PERIOD_MS = 15000;
  var MAX_REPORTED = 20000;

  var seen = new Set();
  var notices = [];
  var pending = [];
  var scanTimer = 0;
  var unlockTimer = 0;
  var unlocked = [];
  var isUnlockOver = false;
  var startedAt = Date.now();
  var isTopFrame = window === window.top;

  function addName(names, name) {
    if (seen.has(name) || seen.size >= MAX_REPORTED) return;
    seen.add(name);
    names.push(name);
  }

  function readElement(element, names) {
    if (typeof element.id === 'string' && element.id) addName(names, '#' + element.id);
    var classes = element.classList;
    for (var i = 0; classes && i < classes.length; i += 1) addName(names, '.' + classes[i]);
  }

  function scan(roots) {
    var names = [];
    roots.forEach(function (root) {
      if (root.nodeType !== Node.ELEMENT_NODE) return;
      readElement(root, names);
      var elements = root.querySelectorAll('[id],[class]');
      for (var i = 0; i < elements.length; i += 1) readElement(elements[i], names);
    });
    scheduleUnlock();
    if (!names.length) return;

    browser.runtime.sendMessage({ type: 'cosmetic/names', names: names }).then(function (answer) {
      addNotices(answer && answer.notices);
    }).catch(function () {});
  }

  function addNotices(selectors) {
    if (!isTopFrame || !selectors || !selectors.length) return;
    notices = notices.concat(selectors);
    scheduleUnlock();
  }

  /**
   * A notice often stops the page from scrolling, which a page with a hidden notice must not do.
   * After the first click the page may do so for a menu of its own, which is left alone.
   */
  function unlockScrolling() {
    unlockTimer = 0;
    if (Date.now() - startedAt > UNLOCK_PERIOD_MS) {
      stopUnlocking();
      return;
    }
    scheduleUnlock();
    if (!document.body) return;

    var locked = lockedElements();
    if (!locked.length || !document.querySelector(notices.join(','))) return;
    locked.forEach(function (element, index) {
      // Only one of the two may scroll, or parts that stick to the screen no longer do.
      element.style.setProperty('overflow', index ? 'visible' : 'auto', 'important');
      if (unlocked.indexOf(element) === -1) unlocked.push(element);
    });
  }

  function lockedElements() {
    return [document.documentElement, document.body].filter(function (element) {
      return element && getComputedStyle(element).overflowY === 'hidden';
    });
  }

  /** Gives the page back control over its scrolling, unless the lock of the notice is still on. */
  function stopUnlocking() {
    if (isUnlockOver) return;
    isUnlockOver = true;
    clearTimeout(unlockTimer);
    if (!unlocked.length) return;
    unlocked.forEach(function (element) { element.style.removeProperty('overflow'); });
    lockedElements().forEach(function (element, index) {
      element.style.setProperty('overflow', index ? 'visible' : 'auto', 'important');
    });
  }

  function scheduleUnlock() {
    if (notices.length && !unlockTimer && !isUnlockOver) unlockTimer = setTimeout(unlockScrolling, UNLOCK_DELAY_MS);
  }

  /** While a page is read, an element and its descendants are reported apart. */
  function outermost(nodes) {
    var all = new Set(nodes);
    return nodes.filter(function (node) {
      if (node.nodeType !== Node.ELEMENT_NODE || !node.isConnected) return false;
      for (var parent = node.parentNode; parent; parent = parent.parentNode) {
        if (all.has(parent)) return false;
      }
      return true;
    });
  }

  function observe() {
    new MutationObserver(function (mutations) {
      mutations.forEach(function (mutation) {
        for (var i = 0; i < mutation.addedNodes.length; i += 1) pending.push(mutation.addedNodes[i]);
      });
      if (!pending.length || scanTimer) return;
      scanTimer = setTimeout(function () {
        scanTimer = 0;
        scan(outermost(pending.splice(0)));
      }, SCAN_DELAY_MS);
    }).observe(document, { childList: true, subtree: true });
  }

  function start() {
    browser.runtime.sendMessage({ type: 'cosmetic/start' }).then(function (answer) {
      if (!answer) return;
      if (answer.asksAgain) {
        start();
        return;
      }
      addNotices(answer.notices);
      if (!answer.isActive) return;
      if (document.documentElement) scan([document.documentElement]);
      observe();
    }).catch(function () {});
  }

  if (isTopFrame) {
    window.addEventListener('click', function (event) {
      if (event.isTrusted) stopUnlocking();
    }, true);
  }
  start();
})();
