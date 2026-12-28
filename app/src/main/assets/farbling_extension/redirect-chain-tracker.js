'use strict';

(function () {
  if (!browser.webNavigation) return;

  var MAX_ACTIVE_CHAINS = 50;
  var CHAIN_WINDOW_MS = 3000;
  var MIN_CHAIN_HOPS = 3;
  var activeChains = new Map();
  var cancelRequests = new Map();
  var popupAllowlistDomains = [];

  function trimChainCache() {
    while (activeChains.size > MAX_ACTIVE_CHAINS) {
      var firstKey = activeChains.keys().next().value;
      activeChains.delete(firstKey);
    }
  }

  browser.runtime.onMessage.addListener(function (message) {
    if (!message || message.type !== 'redirect-blocker/config-sync') return;
    popupAllowlistDomains = Array.isArray(message.popupAllowlistDomains) ? message.popupAllowlistDomains : [];
  });

  browser.webNavigation.onBeforeNavigate.addListener(function (details) {
    if (details.frameId !== 0) return;

    activeChains.set(details.tabId, {
      startedAt: Date.now(),
      lastStableUrl: details.url,
      hops: [{ url: details.url, domain: extractRegistrableDomain(details.url) }]
    });
    trimChainCache();
  });

  browser.webNavigation.onCommitted.addListener(function (details) {
    if (details.frameId !== 0) return;

    var chain = activeChains.get(details.tabId);
    if (!chain) {
      chain = {
        startedAt: Date.now(),
        lastStableUrl: details.url,
        hops: []
      };
      activeChains.set(details.tabId, chain);
    }

    var currentDomain = extractRegistrableDomain(details.url);
    var lastDomain = chain.hops.length ? chain.hops[chain.hops.length - 1].domain : '';
    var crossedDomain = !!currentDomain && !!lastDomain && currentDomain !== lastDomain;
    var linkQualified = Array.isArray(details.transitionQualifiers) &&
      details.transitionQualifiers.indexOf('link') !== -1;
    var allowlisted = popupAllowlistDomains.indexOf(currentDomain) !== -1;

    chain.hops.push({ url: details.url, domain: currentDomain });

    if (Date.now() - chain.startedAt <= CHAIN_WINDOW_MS && crossedDomain && !linkQualified && !allowlisted) {
      var crossDomainHops = chain.hops.filter(function (hop, index) {
        if (!index) return false;
        return hop.domain && chain.hops[index - 1].domain && hop.domain !== chain.hops[index - 1].domain;
      });

      if (crossDomainHops.length >= MIN_CHAIN_HOPS) {
        cancelRequests.set(details.tabId, {
          expiresAt: Date.now() + CHAIN_WINDOW_MS,
          sourceDomain: chain.hops[0].domain,
          lastStableUrl: chain.lastStableUrl
        });

        browser.runtime.sendMessage({
          type: 'redirect-blocker/chain-detected',
          sourceDomain: chain.hops[0].domain,
          lastStableUrl: chain.lastStableUrl,
          currentUrl: details.url
        }).catch(function () {});
      }
    } else if (!crossedDomain) {
      chain.lastStableUrl = details.url;
    }
  });

  browser.webRequest.onBeforeRequest.addListener(function (details) {
    if (details.type !== 'main_frame') return;

    var pending = cancelRequests.get(details.tabId);
    if (!pending) return;

    if (Date.now() > pending.expiresAt) {
      cancelRequests.delete(details.tabId);
      return;
    }

    cancelRequests.delete(details.tabId);
    return { cancel: true };
  }, { urls: ['<all_urls>'], types: ['main_frame'] }, ['blocking']);
})();
