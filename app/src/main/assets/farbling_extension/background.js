'use strict';

/**
 * Background page of the privacy extension: talks to the app and to the pages.
 *
 * Messages from the app:
 * - {"type":"content-blocker/rules","kind":"adNetwork","text":"..."}, one for each kind of list.
 * - {"type":"content-blocker/state","isAdBlockingOn":true}.
 * - {"type":"cookie-consent/update-state",...} for the cookie notices switch and its allowlists.
 * - {"type":"redirect-blocker/config",...} for popups and redirects.
 *
 * content-blocker.js applies the lists.
 */

var viewportInsetDevicePx = 0;
var viewportInsetPorts = [];

var cookieConsentState = {
  enabled: true,
  exactAllowlist: [],
  prefixAllowlist: [],
  suffixAllowlist: []
};
var hasCookieConsentState = false;
var redirectBlockerConfig = {
  popupAllowlistDomains: [],
  videoPlayerDomains: [],
  suppressionTtlMs: 60000
};

var mainWorldStubRegistration = null;

var MULTI_LABEL_SUFFIXES = {
  'ac.uk': true,
  'co.jp': true,
  'co.nz': true,
  'co.uk': true,
  'com.au': true,
  'com.br': true,
  'com.mx': true,
  'com.tr': true,
  'edu.au': true,
  'gov.au': true,
  'gov.br': true,
  'gov.it': true,
  'gov.uk': true,
  'net.au': true,
  'org.au': true,
  'org.uk': true
};

function log(message) {
  console.log('[CookieConsent] ' + message);
}

function normalizeHost(url) {
  try {
    var host = new URL(url).hostname.toLowerCase();
    return host.replace(/^www\./, '').replace(/\.+$/g, '');
  } catch (_) {
    return '';
  }
}

function extractRegistrableDomain(url) {
  var host = normalizeHost(url);
  if (!host || /^\d{1,3}(?:\.\d{1,3}){3}$/.test(host) || host.indexOf(':') !== -1) {
    return '';
  }

  if (host.slice(-4) === '.gov') {
    var govParts = host.split('.');
    return govParts.length >= 2 ? govParts.slice(-2).join('.') : host;
  }

  var parts = host.split('.');
  if (parts.length <= 2) return host;

  var suffix = parts.slice(-2).join('.');
  if (MULTI_LABEL_SUFFIXES[suffix] && parts.length >= 3) {
    return parts.slice(-3).join('.');
  }

  return parts.slice(-2).join('.');
}

function isCookieAllowlisted(url) {
  var registrableDomain = extractRegistrableDomain(url);
  if (!registrableDomain) return false;

  if (cookieConsentState.exactAllowlist.indexOf(registrableDomain) !== -1) return true;

  for (var i = 0; i < cookieConsentState.prefixAllowlist.length; i += 1) {
    if (registrableDomain.indexOf(cookieConsentState.prefixAllowlist[i]) === 0) return true;
  }

  for (var j = 0; j < cookieConsentState.suffixAllowlist.length; j += 1) {
    if (registrableDomain.slice(-cookieConsentState.suffixAllowlist[j].length) === cookieConsentState.suffixAllowlist[j]) {
      return true;
    }
  }

  return false;
}

function ensureMainWorldStub() {
  if (!browser.contentScripts || typeof browser.contentScripts.register !== 'function') {
    log('MAIN world content script registration is unavailable; using script-tag fallback.');
    return;
  }

  if (mainWorldStubRegistration) return;

  browser.contentScripts.register({
    matches: ['<all_urls>'],
    js: [{ file: '/tcf-stub.js' }],
    allFrames: true,
    matchAboutBlank: true,
    runAt: 'document_start',
    world: 'MAIN'
  }).then(function (registration) {
    mainWorldStubRegistration = registration;
  }).catch(function () {
    log('MAIN world content script registration failed; isolated-world fallback remains active.');
  });
}

var nativePort = browser.runtime.connectNative('farbling');

ContentBlocker.connect(function (message) {
  try { nativePort.postMessage(message); } catch (_) {}
});

nativePort.onMessage.addListener(function (msg) {
  if (!msg) return;

  if (msg.type === 'content-blocker/rules') {
    ContentBlocker.setRules(msg.kind, msg.text);
    return;
  }

  if (msg.type === 'content-blocker/state') {
    ContentBlocker.setAdBlockingOn(msg.isAdBlockingOn === true);
    return;
  }

  if (msg.type === 'viewport-inset' && typeof msg.topDevicePx === 'number') {
    // Keep the latest value and push it to every live viewport-inset content port. Using a
    // port (not storage.session) because session storage is background-only by default in
    // Gecko and would not be readable from content scripts.
    viewportInsetDevicePx = msg.topDevicePx;
    viewportInsetPorts.forEach(function (port) {
      try { port.postMessage(viewportInsetDevicePx); } catch (_) {}
    });
    return;
  }

  if (msg.type === 'cookie-consent/update-state') {
    cookieConsentState = {
      enabled: msg.enabled !== false,
      exactAllowlist: Array.isArray(msg.exactAllowlist) ? msg.exactAllowlist : [],
      prefixAllowlist: Array.isArray(msg.prefixAllowlist) ? msg.prefixAllowlist : [],
      suffixAllowlist: Array.isArray(msg.suffixAllowlist) ? msg.suffixAllowlist : []
    };
    hasCookieConsentState = true;
    ContentBlocker.setCookiePolicy(function (url) {
      return !cookieConsentState.enabled || isCookieAllowlisted(url);
    });
    return;
  }

  if (msg.type === 'redirect-blocker/config') {
    redirectBlockerConfig = {
      popupAllowlistDomains: Array.isArray(msg.popupAllowlistDomains) ? msg.popupAllowlistDomains : [],
      videoPlayerDomains: Array.isArray(msg.videoPlayerDomains) ? msg.videoPlayerDomains : [],
      suppressionTtlMs: typeof msg.suppressionTtlMs === 'number' ? msg.suppressionTtlMs : 60000
    };

    browser.runtime.sendMessage({
      type: 'redirect-blocker/config-sync',
      popupAllowlistDomains: redirectBlockerConfig.popupAllowlistDomains
    }).catch(function () {});
  }
});

nativePort.onDisconnect.addListener(function () {
  log('Native port disconnected.');
});

browser.runtime.onConnect.addListener(function (port) {
  if (port.name === 'viewport-inset-content') {
    // Send the current inset immediately, then keep the port to push later updates
    // (value arriving after first page load, or a height change on rotation).
    try { port.postMessage(viewportInsetDevicePx); } catch (_) {}
    viewportInsetPorts.push(port);
    port.onDisconnect.addListener(function () {
      var idx = viewportInsetPorts.indexOf(port);
      if (idx !== -1) viewportInsetPorts.splice(idx, 1);
    });
    return;
  }

  if (port.name === 'cookie-consent-content') {
    port.onMessage.addListener(function (msg) {
      if (!msg || msg.type !== 'cookie-consent/get-state' || typeof msg.url !== 'string') return;

      var pageUrl = (port.sender && port.sender.tab && port.sender.tab.url) || msg.url;
      port.postMessage({
        type: 'cookie-consent/state',
        enabled: cookieConsentState.enabled,
        // Before the app has sent its allowlist, no site may be touched.
        allowlisted: !hasCookieConsentState || !normalizeHost(msg.url) ||
          isCookieAllowlisted(msg.url) || isCookieAllowlisted(pageUrl)
      });
    });
  }
});

browser.runtime.onMessage.addListener(function (message) {
  if (!message) return;

  if (message.type === 'redirect-blocker/get-config') {
    return Promise.resolve(redirectBlockerConfig);
  }

  if (message.type === 'redirect-blocker/gesture' || message.type === 'redirect-blocker/chain-detected') {
    try {
      nativePort.postMessage(message);
    } catch (_) {}
    return Promise.resolve({ ok: true });
  }
});

ensureMainWorldStub();

try {
  nativePort.postMessage({ type: 'cookie-consent/request-state' });
} catch (_) {
  log('Unable to request initial cookie-consent state.');
}
