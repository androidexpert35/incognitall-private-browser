'use strict';

/**
 * Conservative cookie-banner suppression fallback.
 *
 * Responsibilities:
 * - Scan for banner-like consent surfaces at DOMContentLoaded and on later mutations.
 * - Prefer explicit reject actions over blind hiding.
 * - Use bounded CMP-specific settings flows for known vendors.
 * - Skip allowlisted domains and the hard exclusions called out in the spec.
 */
(function () {
  var STORAGE_KEY = '__incognitall_cookie_consent_handled__';
  var navigationUrl = window.location.href;
  // Off until the background page has told the policy of this site.
  var suppressionEnabled = false;
  var allowlisted = false;
  var scanScheduled = false;
  var mutationTimer = 0;
  var lastScanAt = -Infinity;
  var observer = null;
  var observerQuietTimer = 0;
  var inFlightStateRequest = false;
  var hostScanCache = Object.create(null);
  var cmpAttemptCounts = Object.create(null);

  var BUTTON_SELECTOR = 'button, a[href], [role="button"], input[type="button"], input[type="submit"]';
  var CONSENT_KEYWORD_REGEX = /\b(cookie|cookies|consent|privacy|gdpr|ccpa|eprivacy|we value your privacy|cookie policy|cookie settings|preferenze|consenso|biscotti|protecci[o\u00f3]n de datos|privacidad|cookies esenciales|confidentialit[e\u00e9]|datenschutz|cookies necess[a\u00e1]rios|privacidade|toestemming|polityka cookies|prywatno[s\u015b]c)\b/i;
  var REJECT_KEYWORD_REGEX = /\b(reject|reject all|decline|deny|deny all|necessary only|essential only|opt out|do not sell|refuse|rifiuta|rifiuta tutti|solo essenziali|solo necessari|rechazar|rechazar todas|solo necesarias|refuser|tout refuser|ablehnen|alle ablehnen|nur notwendige|recusar|rejeitar|apenas necess[a\u00e1]rios|weigeren|alle weigeren|tylko niezb[e\u0119]dne|odrzu[c\u0107])\b/i;
  var SETTINGS_KEYWORD_REGEX = /\b(settings|manage|preferences|options|choices|customi[sz]e|more options|learn more|advanced|cookie settings|manage cookies|preferenze|impostazioni|gestisci|opzioni|personalizza|einstellungen|mehr optionen|pr[ée]f[ée]rences|param[èe]tres|gestionar|configurar|op[cç][oõ]es)\b/i;
  var SAVE_KEYWORD_REGEX = /\b(save|confirm|apply|continue|done|submit|salva|conferma|applica|continua|speichern|best[a\u00e4]tigen|continuer|guardar|confirmar)\b/i;
  var SUBSCRIPTION_KEYWORD_REGEX = /(subscri|abbona|abonn|\babos?\b|suscr[ií]|assin(?:e|ar|ante)\b|purchase|acquista|ad[- ]?free|werbefrei|senza pubblicit)/i;
  var AUTH_PAYMENT_ACTION_REGEX = /(login|oauth|signin|sso|mfa|auth|checkout|payment|paypal|stripe|klarna|adyen|3ds)/i;
  var CROSS_ORIGIN_IFRAME_PROVIDERS = /(paypal|stripe|adyen|klarna|apple\.com|google\.com|facebook\.com|microsoft\.com|accounts\.)/i;
  var OVERLAY_MIN_RATIO = 0.5;
  var MAX_TEXT_LENGTH = 500;
  var PASS_BUDGET_MS = 5;
  var MUTATION_SCAN_INTERVAL_MS = 100;
  var CMP_SETTINGS_ATTEMPT_LIMIT = 2;
  var OBSERVER_QUIET_WINDOW_MS = 4000;

  var keywordAttributes = ['id', 'class', 'aria-label', 'data-testid', 'title'];
  var candidateSelectors = [
    'dialog',
    '[role="dialog"]',
    '[aria-modal="true"]',
    '[id*="cookie" i]',
    '[class*="cookie" i]',
    '[id*="consent" i]',
    '[class*="consent" i]',
    '[id*="privacy" i]',
    '[class*="privacy" i]',
    '[id*="onetrust" i]',
    '[class*="onetrust" i]',
    '[id*="cookiebot" i]',
    '[class*="cookiebot" i]',
    '[id*="didomi" i]',
    '[class*="didomi" i]',
    '[id*="trustarc" i]',
    '[class*="trustarc" i]'
  ].join(',');
  var CMP_HANDLERS = [
    {
      name: 'onetrust',
      matchSelectors: ['#onetrust-consent-sdk', '#onetrust-banner-sdk', '.onetrust-pc-sdk', '[id*="onetrust" i]', '[class*="onetrust" i]'],
      directRejectSelectors: ['#onetrust-reject-all-handler', '.onetrust-reject-all-handler'],
      settingsSelectors: ['#onetrust-pc-btn-handler', '.onetrust-pc-btn-handler'],
      saveSelectors: ['.save-preference-btn-handler', '#save-preference-btn-handler'],
      requiresSaveAfterReject: true,
      expandDelayMs: 180,
      saveDelayMs: 180
    },
    {
      name: 'didomi',
      matchSelectors: ['#didomi-host', '.didomi-popup-container', '[id*="didomi" i]', '[class*="didomi" i]'],
      directRejectSelectors: ['#didomi-notice-disagree-button', '.didomi-continue-without-agreeing'],
      settingsSelectors: ['#didomi-notice-learn-more-button', '.didomi-notice-learn-more-button'],
      saveSelectors: [],
      requiresSaveAfterReject: false,
      expandDelayMs: 160,
      saveDelayMs: 120
    },
    {
      name: 'cookiebot',
      matchSelectors: ['#CybotCookiebotDialog', '[id*="cookiebot" i]', '[class*="cookiebot" i]'],
      directRejectSelectors: ['#CybotCookiebotDialogBodyButtonDecline', '#CybotCookiebotDialogBodyLevelButtonLevelOptinDeclineAll'],
      settingsSelectors: ['#CybotCookiebotDialogBodyButtonDetails', '#CybotCookiebotDialogBodyLevelButtonCustomize'],
      saveSelectors: [],
      requiresSaveAfterReject: false,
      expandDelayMs: 160,
      saveDelayMs: 120
    },
    {
      name: 'trustarc',
      matchSelectors: ['.trustarc-banner', '.trustarc-backdrop', '[id*="trustarc" i]', '[class*="trustarc" i]'],
      directRejectSelectors: ['.trustarc-reject-all-handler', '.trustarc-button--secondary'],
      settingsSelectors: ['.trustarc-manage-btn', '.trustarc-settings-btn'],
      saveSelectors: ['.trustarc-save-btn'],
      requiresSaveAfterReject: false,
      expandDelayMs: 180,
      saveDelayMs: 140
    }
  ];

  function log(message) {
    console.log('[CookieConsent] ' + message);
  }

  function normalizeHost(url) {
    try {
      return new URL(url).hostname
        .toLowerCase()
        .replace(/^www\./, '')
        .replace(/\.+$/g, '');
    } catch (_) {
      return '';
    }
  }

  function currentHostKey() {
    return normalizeHost(navigationUrl);
  }

  function getHostCacheEntry() {
    var host = currentHostKey();
    return host ? hostScanCache[host] || null : null;
  }

  function setHostCacheEntry(value) {
    var host = currentHostKey();
    if (!host) return;
    hostScanCache[host] = value;
  }

  function normalizeText(value) {
    return (value || '')
      .replace(/\s+/g, ' ')
      .trim()
      .toLowerCase();
  }

  function readKeywordSignals(element) {
    var values = [];
    for (var i = 0; i < keywordAttributes.length; i += 1) {
      var value = element.getAttribute && element.getAttribute(keywordAttributes[i]);
      if (value) values.push(value);
    }
    values.push((element && element.textContent) || '');
    return normalizeText(values.join(' ').slice(0, MAX_TEXT_LENGTH));
  }

  function setHandledFlag() {
    try {
      sessionStorage.setItem(STORAGE_KEY, '1');
    } catch (_) {}
  }

  function hasHandledFlag() {
    try {
      return sessionStorage.getItem(STORAGE_KEY) === '1';
    } catch (_) {
      return false;
    }
  }

  function clearHandledFlag() {
    try {
      sessionStorage.removeItem(STORAGE_KEY);
    } catch (_) {}
  }

  function resetCmpAttemptCounts() {
    cmpAttemptCounts = Object.create(null);
  }

  function isVisible(element, view) {
    if (!element || element.nodeType !== Node.ELEMENT_NODE) return false;
    var localWindow = view || window;

    try {
      var style = localWindow.getComputedStyle(element);
      if (style.display === 'none' || style.visibility === 'hidden') return false;
      if (parseFloat(style.opacity || '1') === 0) return false;
    } catch (_) {
      return false;
    }

    try {
      var rect = element.getBoundingClientRect();
      return rect.width > 0 && rect.height > 0;
    } catch (_) {
      return false;
    }
  }

  function findInteractiveDescendants(element) {
    try {
      return element.querySelectorAll(BUTTON_SELECTOR);
    } catch (_) {
      return [];
    }
  }

  function isInsideExcludedForm(element) {
    var form = element.closest && element.closest('form');
    if (!form) return false;
    var action = form.getAttribute('action') || '';
    return AUTH_PAYMENT_ACTION_REGEX.test(action);
  }

  function isInsideExcludedIframe(element) {
    var frame = element.ownerDocument && element.ownerDocument.defaultView && element.ownerDocument.defaultView.frameElement;
    if (!frame) return false;

    var src = frame.getAttribute('src') || '';
    return CROSS_ORIGIN_IFRAME_PROVIDERS.test(src);
  }

  function getComputedInfo(element, view) {
    var localWindow = view || window;
    var rect = element.getBoundingClientRect();
    var style = localWindow.getComputedStyle(element);
    return {
      rect: rect,
      position: style.position,
      zIndex: parseInt(style.zIndex || '0', 10) || 0
    };
  }

  function matchesCandidateRequirements(element, view) {
    if (!isVisible(element, view)) return false;
    if (isInsideExcludedForm(element) || isInsideExcludedIframe(element)) return false;

    var info;
    try {
      info = getComputedInfo(element, view);
    } catch (_) {
      return false;
    }

    if (!(info.position === 'fixed' || info.position === 'sticky' || info.zIndex >= 1000)) {
      return false;
    }

    if (!CONSENT_KEYWORD_REGEX.test(readKeywordSignals(element))) {
      return false;
    }

    if (!findInteractiveDescendants(element).length) {
      return false;
    }

    return true;
  }

  /** Whether a click on [button] would leave the page, which no answer to a notice needs. */
  function leadsElsewhere(button) {
    var link = button.closest && button.closest('a[href]');
    if (!link || !/^https?:$/.test(link.protocol)) return false;
    return link.href.split('#')[0] !== button.ownerDocument.location.href.split('#')[0];
  }

  function clickButton(button) {
    if (!button || !isVisible(button, button.ownerDocument.defaultView || window)) return false;
    if (leadsElsewhere(button)) return false;

    try {
      button.dispatchEvent(new MouseEvent('mouseover', { bubbles: true, cancelable: true }));
      button.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true }));
      button.dispatchEvent(new MouseEvent('mouseup', { bubbles: true, cancelable: true }));
      button.click();
      return true;
    } catch (_) {
      return false;
    }
  }

  function queryFirst(root, selectors) {
    if (!root || !selectors || !selectors.length) return null;

    for (var i = 0; i < selectors.length; i += 1) {
      try {
        var match = root.querySelector(selectors[i]);
        if (match) return match;
      } catch (_) {}
    }
    return null;
  }

  function clickFirstMatching(root, selectors) {
    return clickButton(queryFirst(root, selectors));
  }

  function findButtonMatching(root, regex) {
    var buttons = findInteractiveDescendants(root);
    for (var i = 0; i < buttons.length; i += 1) {
      var label = readKeywordSignals(buttons[i]);
      if (regex.test(label)) {
        return buttons[i];
      }
    }
    return null;
  }

  function findRejectButton(root) {
    return findButtonMatching(root, REJECT_KEYWORD_REGEX);
  }

  function findSettingsButton(root) {
    return findButtonMatching(root, SETTINGS_KEYWORD_REGEX);
  }

  function findSaveButton(root) {
    return findButtonMatching(root, SAVE_KEYWORD_REGEX);
  }

  function restorePageInteractivity(doc) {
    if (!doc || !doc.documentElement || !doc.body) return;

    try {
      doc.body.style.removeProperty('overflow');
      doc.body.style.removeProperty('pointer-events');
      doc.documentElement.style.removeProperty('overflow');
      doc.documentElement.style.removeProperty('pointer-events');
    } catch (_) {}
  }

  function removeSiblingOverlay(root, view) {
    if (!root || !root.parentElement) return;

    var siblings = root.parentElement.children;
    for (var i = 0; i < siblings.length; i += 1) {
      var sibling = siblings[i];
      if (sibling === root || !isVisible(sibling, view)) continue;

      var interactiveChildren = findInteractiveDescendants(sibling);
      if (interactiveChildren.length) continue;

      var info = getComputedInfo(sibling, view);
      var viewportArea = Math.max((view.innerWidth || 0) * (view.innerHeight || 0), 1);
      var elementArea = info.rect.width * info.rect.height;
      if (info.position === 'fixed' && info.zIndex >= 1000 && elementArea / viewportArea >= OVERLAY_MIN_RATIO) {
        sibling.remove();
      }
    }
  }

  function hideBanner(root, view) {
    try {
      root.style.setProperty('display', 'none', 'important');
    } catch (_) {}
    removeSiblingOverlay(root, view);
    restorePageInteractivity(root.ownerDocument);
  }

  function finalizeHandled(root, view, source) {
    removeSiblingOverlay(root, view);
    restorePageInteractivity(root.ownerDocument);
    setHandledFlag();
    disconnectObserver();
    if (source) {
      setHostCacheEntry({ status: 'handled', handler: source });
      log('Handled cookie banner via ' + source + '.');
    } else {
      log('Handled cookie banner.');
    }
  }

  function resolveCmpRoot(handler, doc, fallbackRoot) {
    if (fallbackRoot && queryFirst(fallbackRoot, handler.matchSelectors)) {
      return fallbackRoot;
    }

    if (!doc) return fallbackRoot || null;
    return queryFirst(doc, handler.matchSelectors) || fallbackRoot || null;
  }

  function tryClickReject(root, handler) {
    if (!root) return false;
    if (handler && clickFirstMatching(root, handler.directRejectSelectors)) return true;
    return clickButton(findRejectButton(root));
  }

  function tryClickSave(root, handler) {
    if (!root) return false;
    if (handler && clickFirstMatching(root, handler.saveSelectors)) return true;
    return clickButton(findSaveButton(root));
  }

  function scheduleCmpFollowUp(handler, doc, view, source) {
    window.setTimeout(function () {
      if (hasHandledFlag()) return;

      var updatedRoot = resolveCmpRoot(handler, doc, null);
      if (!updatedRoot) {
        scheduleSuppressionPass();
        return;
      }

      if (!tryClickReject(updatedRoot, handler)) {
        scheduleSuppressionPass();
        return;
      }

      window.setTimeout(function () {
        if (hasHandledFlag()) return;

        var latestRoot = resolveCmpRoot(handler, doc, updatedRoot);
        if (handler.requiresSaveAfterReject) {
          tryClickSave(latestRoot, handler);
        }
        finalizeHandled(latestRoot || updatedRoot, view, source);
      }, handler.saveDelayMs || 160);
    }, handler.expandDelayMs || 160);
  }

  function attemptCmpHandler(root, view, handler) {
    if (!handler || !root) return false;

    var resolvedRoot = resolveCmpRoot(handler, root.ownerDocument, root);
    if (!resolvedRoot || !matchesCandidateRequirements(resolvedRoot, view)) {
      return false;
    }

    if (tryClickReject(resolvedRoot, handler)) {
      finalizeHandled(resolvedRoot, view, handler.name);
      return true;
    }

    var attemptCount = cmpAttemptCounts[handler.name] || 0;
    if (attemptCount >= CMP_SETTINGS_ATTEMPT_LIMIT) {
      return false;
    }

    var settingsClicked =
      clickFirstMatching(resolvedRoot, handler.settingsSelectors) ||
      clickButton(findSettingsButton(resolvedRoot));

    if (!settingsClicked) {
      return false;
    }

    cmpAttemptCounts[handler.name] = attemptCount + 1;
    setHostCacheEntry({ status: 'pending', handler: handler.name });
    scheduleCmpFollowUp(handler, root.ownerDocument, view, handler.name);
    return true;
  }

  function detectCmpHandler(root) {
    if (!root) return null;

    var cached = getHostCacheEntry();
    if (cached && cached.handler) {
      for (var cachedIndex = 0; cachedIndex < CMP_HANDLERS.length; cachedIndex += 1) {
        if (CMP_HANDLERS[cachedIndex].name === cached.handler) {
          return CMP_HANDLERS[cachedIndex];
        }
      }
    }

    for (var i = 0; i < CMP_HANDLERS.length; i += 1) {
      if (queryFirst(root, CMP_HANDLERS[i].matchSelectors)) {
        return CMP_HANDLERS[i];
      }
    }

    return null;
  }

  function handleCandidate(root, view) {
    // "Accept or subscribe": here refusing opens the subscription page, so the user must choose.
    if (findButtonMatching(root, SUBSCRIPTION_KEYWORD_REGEX)) return false;

    var handler = detectCmpHandler(root);
    if (handler && attemptCmpHandler(root, view, handler)) {
      return true;
    }

    var rejectButton = findRejectButton(root);
    if (rejectButton && clickButton(rejectButton)) {
      finalizeHandled(root, view, handler ? handler.name : 'generic-reject');
      return true;
    }

    hideBanner(root, view);
    finalizeHandled(root, view, handler ? handler.name + '-hide' : 'generic-hide');
    return true;
  }

  function walkOpenShadowRoots(root, startedAt, callback) {
    if (!root) return;

    var queue = [root];
    for (var index = 0; index < queue.length; index += 1) {
      if (performance.now() - startedAt > PASS_BUDGET_MS) return;
      var currentRoot = queue[index];
      if (callback(currentRoot) || performance.now() - startedAt > PASS_BUDGET_MS) return;

      var elements = [];
      try {
        elements = currentRoot.querySelectorAll('*');
      } catch (_) {}

      for (var i = 0; i < elements.length; i += 1) {
        // Check in batches to avoid reading the clock for every element of a long feed.
        if (i % 64 === 0 && performance.now() - startedAt > PASS_BUDGET_MS) return;
        var shadow = elements[i].shadowRoot;
        if (shadow) queue.push(shadow);
      }
    }
  }

  function collectSameOriginFrames(doc, output) {
    var frames = [];
    try {
      frames = doc.querySelectorAll('iframe');
    } catch (_) {}

    for (var i = 0; i < frames.length; i += 1) {
      var frame = frames[i];
      try {
        if (!frame.contentDocument || !frame.contentWindow) continue;
        output.push({
          document: frame.contentDocument,
          view: frame.contentWindow
        });
      } catch (_) {}
    }
  }

  function buildDocumentTargets() {
    var targets = [{
      document: document,
      view: window
    }];
    collectSameOriginFrames(document, targets);
    return targets;
  }

  function runSuppressionPass() {
    if (!suppressionEnabled || allowlisted || hasHandledFlag()) return;

    var startedAt = performance.now();
    var targets = buildDocumentTargets();

    for (var targetIndex = 0; targetIndex < targets.length; targetIndex += 1) {
      var target = targets[targetIndex];
      walkOpenShadowRoots(target.document, startedAt, function (root) {
        var candidates = [];
        try {
          candidates = root.querySelectorAll(candidateSelectors);
        } catch (_) {
          candidates = [];
        }

        for (var index = 0; index < candidates.length; index += 1) {
          if (performance.now() - startedAt > PASS_BUDGET_MS) return;
          var candidate = candidates[index];
          if (!matchesCandidateRequirements(candidate, target.view)) continue;
          if (handleCandidate(candidate, target.view)) {
            return true;
          }
        }
      });

      if (hasHandledFlag()) {
        return;
      }
    }
  }

  function scheduleSuppressionPass() {
    if (scanScheduled || !suppressionEnabled || allowlisted) return;
    if (mutationTimer) {
      window.clearTimeout(mutationTimer);
      mutationTimer = 0;
    }
    scanScheduled = true;

    requestAnimationFrame(function () {
      scanScheduled = false;
      lastScanAt = performance.now();
      runSuppressionPass();
    });
  }

  // Infinite feeds can change every frame. Keep one trailing pass without postponing it
  // on every mutation, so a late banner is checked even while the user keeps scrolling.
  function scheduleMutationPass() {
    if (scanScheduled || mutationTimer) return;
    var delay = MUTATION_SCAN_INTERVAL_MS - (performance.now() - lastScanAt);
    if (delay <= 0) {
      scheduleSuppressionPass();
      return;
    }
    mutationTimer = window.setTimeout(function () {
      mutationTimer = 0;
      scheduleSuppressionPass();
    }, delay);
  }

  function disconnectObserver() {
    if (mutationTimer) {
      window.clearTimeout(mutationTimer);
      mutationTimer = 0;
    }
    if (observerQuietTimer) {
      window.clearTimeout(observerQuietTimer);
      observerQuietTimer = 0;
    }
    if (observer) {
      observer.disconnect();
      observer = null;
    }
  }

  function scheduleObserverQuietReset() {
    if (observerQuietTimer) {
      window.clearTimeout(observerQuietTimer);
    }

    observerQuietTimer = window.setTimeout(function () {
      disconnectObserver();
    }, OBSERVER_QUIET_WINDOW_MS);
  }

  function ensureObserver() {
    if (observer || !suppressionEnabled || allowlisted) return;

    var root = document.body || document.documentElement;
    if (!root) return;

    observer = new MutationObserver(function () {
      scheduleObserverQuietReset();
      scheduleMutationPass();
    });

    observer.observe(root, {
      childList: true,
      subtree: true
    });
    scheduleObserverQuietReset();
  }

  function applyState(state) {
    if (!state || state.type !== 'cookie-consent/state') return;

    suppressionEnabled = state.enabled !== false;
    allowlisted = !!state.allowlisted;
    if (allowlisted || !suppressionEnabled) {
      setHostCacheEntry({ status: allowlisted ? 'allowlisted' : 'disabled', handler: null });
      disconnectObserver();
      clearHandledFlag();
      return;
    }

    ensureObserver();
    scheduleSuppressionPass();
  }

  function requestState(url) {
    if (inFlightStateRequest) return;
    inFlightStateRequest = true;

    var port = browser.runtime.connect({ name: 'cookie-consent-content' });
    port.onMessage.addListener(function (message) {
      inFlightStateRequest = false;
      applyState(message);
      try { port.disconnect(); } catch (_) {}
    });
    port.postMessage({
      type: 'cookie-consent/get-state',
      url: url
    });
  }

  function refreshForNavigation() {
    if (window.location.href === navigationUrl) return;
    navigationUrl = window.location.href;
    clearHandledFlag();
    resetCmpAttemptCounts();
    requestState(navigationUrl);
  }

  function wrapHistoryMethod(name) {
    var original = history[name];
    if (typeof original !== 'function') return;

    history[name] = function () {
      var result = original.apply(this, arguments);
      refreshForNavigation();
      return result;
    };
  }

  wrapHistoryMethod('pushState');
  wrapHistoryMethod('replaceState');
  window.addEventListener('popstate', refreshForNavigation, true);
  window.addEventListener('hashchange', refreshForNavigation, true);
  window.addEventListener('DOMContentLoaded', function () {
    scheduleSuppressionPass();
    ensureObserver();
  }, { once: true });

  requestState(navigationUrl);
})();
