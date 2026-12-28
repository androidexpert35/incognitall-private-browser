'use strict';

/**
 * Applies the app's filter lists: refuses requests and hides elements.
 *
 * Ads and cookie notices have their own lists and their own switch. The app sends each list once,
 * as text; nothing about the pages is kept beyond the running background page.
 */
var ContentBlocker = (function () {
  var TYPE = NetworkFilter.TYPE;
  var REPORT_DELAY_MS = 250;
  var MAX_NAMES = 20000;
  /** How long requests wait for the lists after a start, so that a page never hangs. */
  var RULES_DEADLINE_MS = 3000;

  /** Notices of the most common consent platforms, hidden also when the lists miss them. */
  var COMMON_COOKIE_NOTICES = [
    '#onetrust-consent-sdk',
    '#onetrust-banner-sdk',
    '.onetrust-pc-dark-filter',
    '.onetrust-pc-sdk',
    '#CybotCookiebotDialog',
    '#CybotCookiebotDialogBodyUnderlay',
    '.didomi-popup-container',
    '.didomi-popup-backdrop',
    '#didomi-host',
    '.qc-cmp2-container',
    '.qc-cmp2-ui',
    '.trustarc-banner',
    '.trustarc-backdrop',
    '[id*="cookiebot" i][role="dialog"]',
    '[class*="cookiebot" i][role="dialog"]'
  ];

  var isAdBlockingOn = false;
  var hasAdBlockingState = false;
  var hasCookiePolicy = false;
  var isAllowedCookieSite = function () { return true; };

  /** Rule sets by the `kind` under which the app sends them. */
  var ruleSets = { adNetwork: null, cookieNetwork: null, adCosmetic: null, cookieCosmetic: null };

  /** What waits for the lists: frames until they arrive, requests at most until the deadline. */
  var waiting = [];
  var isDeadlineOver = false;
  setTimeout(function () { isDeadlineOver = true; }, RULES_DEADLINE_MS);

  var blockedCount = 0;
  var reportTimer = 0;

  var pageExceptions = null;
  forgetPages();

  function forgetPages() {
    pageExceptions = NetworkFilter.remember(function (url) {
      return (ruleSets.adNetwork ? ruleSets.adNetwork.pageExceptions(url) : 0) |
        (ruleSets.cookieNetwork ? ruleSets.cookieNetwork.pageExceptions(url) : 0);
    });
  }

  /**
   * Whether the browser accepts [selector] by itself. One with an open bracket or quote is also
   * accepted, since the end of the text closes it, but would swallow what follows it in a style.
   */
  function isValidSelector(selector) {
    var probe = document.createDocumentFragment();
    try {
      probe.querySelector(selector);
    } catch (_) {
      return false;
    }
    try {
      probe.querySelector(selector + '{');
      return false;
    } catch (_) {
      return true;
    }
  }

  function isReady() {
    return hasAdBlockingState && hasCookiePolicy && Object.keys(ruleSets).every(function (kind) {
      return ruleSets[kind] !== null;
    });
  }

  function whenReady() {
    return new Promise(function (resolve) { waiting.push(resolve); });
  }

  function resumeWhenReady() {
    if (isReady()) waiting.splice(0).forEach(function (resume) { resume(); });
  }

  // ── Requests ───────────────────────────────────────────────────────────────

  function topUrl(details) {
    var ancestors = details.frameAncestors;
    if (ancestors && ancestors.length) return ancestors[ancestors.length - 1].url;
    return details.documentUrl || details.originUrl || '';
  }

  function activeNetworkRules(pageUrl) {
    var active = [];
    if (isAdBlockingOn && ruleSets.adNetwork) active.push(ruleSets.adNetwork);
    if (ruleSets.cookieNetwork && !isAllowedCookieSite(pageUrl)) active.push(ruleSets.cookieNetwork);
    return active;
  }

  function isBlocked(details) {
    var pageUrl = topUrl(details);
    var active = activeNetworkRules(pageUrl);
    if (!active.length) return false;

    var request = NetworkFilter.fromWebRequest(
      details.url, details.documentUrl || details.originUrl || pageUrl, details.type
    );
    if (!active.some(function (rules) { return rules.isBlocked(request) || rules.isAlwaysBlocked(request); })) {
      return false;
    }
    if (pageUrl && (pageExceptions(pageUrl) & TYPE.document)) return false;
    if (active.some(function (rules) { return rules.isAlwaysBlocked(request); })) return true;
    return !active.some(function (rules) { return rules.isExcepted(request); });
  }

  /** Tells the app only how many requests were refused, not which. */
  function countBlocked() {
    blockedCount += 1;
    if (reportTimer) return;
    reportTimer = setTimeout(function () {
      reportTimer = 0;
      sendToApp({ type: 'content-blocker/blocked', count: blockedCount });
      blockedCount = 0;
    }, REPORT_DELAY_MS);
  }

  function judge(details) {
    if (!isBlocked(details)) return undefined;
    countBlocked();
    return { cancel: true };
  }

  browser.webRequest.onBeforeRequest.addListener(
    function (details) {
      // A page the user opens is never refused here: the app judges redirects and popups itself.
      if (details.type === 'main_frame') return undefined;
      if (isReady() || isDeadlineOver) return judge(details);
      return Promise.race([
        whenReady(),
        new Promise(function (resolve) { setTimeout(resolve, RULES_DEADLINE_MS); })
      ]).then(function () { return judge(details); });
    },
    { urls: ['<all_urls>'] },
    ['blocking']
  );

  // ── Elements ───────────────────────────────────────────────────────────────

  function insertStyle(sender, selectors) {
    if (!selectors.length || !sender.tab) return;
    // A style of the browser rather than of the page: its content policy cannot refuse it, and
    // its scripts cannot find it.
    browser.tabs.insertCSS(sender.tab.id, {
      code: CosmeticFilter.toCss(selectors),
      frameId: sender.frameId,
      cssOrigin: 'user',
      runAt: 'document_start'
    }).catch(function () {});
  }

  /** What applies to the document that sent a message, or null when nothing does. */
  function describeFrame(sender) {
    if (!sender.tab || typeof sender.url !== 'string') return null;
    var pageUrl = sender.frameId === 0 ? sender.url : sender.tab.url || sender.url;
    var exceptions = pageExceptions(pageUrl) | pageExceptions(sender.url);
    if (exceptions & (TYPE.document | TYPE.elemhide)) return null;
    return {
      names: NetworkFilter.domainNames(NetworkFilter.hostOf(sender.url)),
      hasGeneric: !(exceptions & TYPE.generichide),
      hasSpecific: !(exceptions & TYPE.specifichide),
      hidesAds: isAdBlockingOn,
      hidesCookieNotices: !isAllowedCookieSite(pageUrl)
    };
  }

  function startSelectors(rules, frame) {
    return {
      site: frame.hasSpecific ? rules.siteSelectors(frame.names) : [],
      nameless: frame.hasGeneric ? rules.namelessSelectors(frame.names) : []
    };
  }

  /**
   * Hides what is known before the page has content. The answer holds the selectors of cookie
   * notices, with which the page can tell that a hidden notice still keeps it from scrolling.
   */
  function startFrame(sender) {
    var frame = describeFrame(sender);
    if (!frame) return { isActive: false };

    var selectors = [];
    var notices = [];
    if (frame.hidesAds) {
      var ads = startSelectors(ruleSets.adCosmetic, frame);
      selectors = selectors.concat(ads.site, ads.nameless);
    }
    if (frame.hidesCookieNotices) {
      var cookies = startSelectors(ruleSets.cookieCosmetic, frame);
      notices = cookies.site;
      selectors = selectors.concat(notices, cookies.nameless);
    }
    insertStyle(sender, selectors);
    return {
      isActive: frame.hasGeneric && (frame.hidesAds || frame.hidesCookieNotices),
      notices: notices
    };
  }

  /** Hides what the lists name by one of [pageNames], the classes and ids of the page. */
  function hideNamed(sender, pageNames) {
    var frame = describeFrame(sender);
    if (!frame || !frame.hasGeneric || !Array.isArray(pageNames)) return { notices: [] };

    var names = pageNames.slice(0, MAX_NAMES);
    var ads = frame.hidesAds ? ruleSets.adCosmetic.namedSelectors(frame.names, names) : [];
    var notices = frame.hidesCookieNotices
      ? ruleSets.cookieCosmetic.namedSelectors(frame.names, names)
      : [];
    insertStyle(sender, ads.concat(notices));
    return { notices: notices };
  }

  browser.runtime.onMessage.addListener(function (message, sender) {
    if (!message) return undefined;
    if (message.type === 'cosmetic/start') {
      if (isReady()) return Promise.resolve(startFrame(sender));
      // By then the tab may show another page, so the page itself has to ask again.
      return whenReady().then(function () { return { asksAgain: true }; });
    }
    if (message.type === 'cosmetic/names' && isReady()) {
      return Promise.resolve(hideNamed(sender, message.names));
    }
    return undefined;
  });

  // ── App ────────────────────────────────────────────────────────────────────

  var sendToApp = function () {};

  /** As rules like those of the lists, whose exceptions apply to them too. */
  function withCommonNotices(text) {
    return text + '\n' + COMMON_COOKIE_NOTICES.map(function (selector) { return '##' + selector; }).join('\n');
  }

  function setRules(kind, text) {
    if (!Object.prototype.hasOwnProperty.call(ruleSets, kind) || typeof text !== 'string') return;
    ruleSets[kind] = kind === 'adNetwork' || kind === 'cookieNetwork'
      ? new NetworkFilter.RuleSet(text)
      : new CosmeticFilter.RuleSet(kind === 'cookieCosmetic' ? withCommonNotices(text) : text, isValidSelector);
    forgetPages();
    resumeWhenReady();
  }

  return {
    /** [send] delivers a message to the app. */
    connect: function (send) { sendToApp = send; },

    setRules: setRules,

    setAdBlockingOn: function (isOn) {
      isAdBlockingOn = isOn;
      hasAdBlockingState = true;
      resumeWhenReady();
    },

    /** [isAllowed] tells for the address of a page whether its cookie notices stay. */
    setCookiePolicy: function (isAllowed) {
      isAllowedCookieSite = isAllowed;
      hasCookiePolicy = true;
      resumeWhenReady();
    }
  };
})();
