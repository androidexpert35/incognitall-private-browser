'use strict';

(function () {
  var configPromise = null;

  function requestConfig() {
    if (!configPromise) {
      configPromise = browser.runtime.sendMessage({ type: 'redirect-blocker/get-config' })
        .catch(function () {
          return {
            popupAllowlistDomains: [],
            videoPlayerDomains: [],
            suppressionTtlMs: 60000
          };
        });
    }
    return configPromise;
  }

  /**
   * Reads what a tap is aimed at. Also runs in the page's world, so it uses nothing from outside.
   *
   * @returns {?{href: string}} href is empty for controls that are not links and for covered or
   *   hidden ones; null when the tap is not on a control.
   */
  function readTap(event) {
    var element = event.target && event.target.nodeType === 1 ? event.target : null;
    var control = element && element.closest(
      'a[href],button,[role="button"],input[type="submit"],input[type="button"]'
    );
    if (!control) return null;

    var rect = control.getBoundingClientRect();
    var style = window.getComputedStyle(control);
    var top = document.elementFromPoint(event.clientX, event.clientY);
    var visible = rect.width && rect.height && style.visibility !== 'hidden' && style.opacity !== '0';
    var covered = top && top !== control && !control.contains(top);
    if (!visible || covered) return { href: '' };

    var anchor = element.closest('a[href]');
    var href = anchor ? anchor.getAttribute('href') || '' : '';
    if (!href || href === '#' || href.toLowerCase().indexOf('javascript:') === 0) return { href: '' };
    return { href: anchor.href || '' };
  }

  // Reported from the extension's own world: a page's security policy cannot stop it, and the page
  // cannot forge it.
  // On window, so that it runs before the listeners of the page.
  window.addEventListener('pointerdown', function (event) {
    var tap = event.isTrusted ? readTap(event) : null;
    if (!tap) return;
    browser.runtime.sendMessage({
      type: 'redirect-blocker/gesture',
      sourceUrl: window.location.href,
      href: tap.href,
      timestamp: Date.now()
    }).catch(function () {});
  }, true);

  function injectMainWorldScript() {
    requestConfig().then(function (config) {
      var script = document.createElement('script');
      script.textContent = '(' + mainWorldBootstrap.toString() + ')(' + JSON.stringify(config) + ', ' + readTap.toString() + ');';
      (document.documentElement || document.head || document).appendChild(script);
      script.remove();
    });
  }

  injectMainWorldScript();

  function mainWorldBootstrap(config, readTap) {
    var trustedGesture = null;

    function now() {
      return Date.now();
    }

    function normalizeHost(url) {
      try {
        var host = new URL(url, window.location.href).hostname.toLowerCase();
        return host.replace(/^www\./, '').replace(/\.+$/g, '');
      } catch (_) {
        return '';
      }
    }

    function registrableDomain(url) {
      var host = normalizeHost(url);
      if (!host || /^\d{1,3}(?:\.\d{1,3}){3}$/.test(host) || host.indexOf(':') !== -1) {
        return '';
      }

      var multiLabelSuffixes = {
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

      if (host.slice(-4) === '.gov') {
        var govParts = host.split('.');
        return govParts.length >= 2 ? govParts.slice(-2).join('.') : host;
      }

      var parts = host.split('.');
      if (parts.length <= 2) return host;

      var candidateSuffix = parts.slice(-2).join('.');
      if (multiLabelSuffixes[candidateSuffix] && parts.length >= 3) {
        return parts.slice(-3).join('.');
      }

      return parts.slice(-2).join('.');
    }

    function isCrossDomain(url) {
      var current = registrableDomain(window.location.href);
      var next = registrableDomain(url);
      return current && next && current !== next;
    }

    function resetGesture() {
      trustedGesture = null;
    }

    function shouldAllowByPopupAllowlist(url) {
      var destinationDomain = registrableDomain(url);
      return config.popupAllowlistDomains.indexOf(destinationDomain) !== -1;
    }

    function isVideoPlayerSource() {
      return config.videoPlayerDomains.indexOf(registrableDomain(window.location.href)) !== -1;
    }

    function consumeGestureFor(url, popupMode) {
      if (!trustedGesture) return false;

      if (now() - trustedGesture.timestamp > 1500) {
        resetGesture();
        return false;
      }

      var href = trustedGesture.href;
      resetGesture();

      if (!href) return false;
      if (href === url) return true;

      if (!popupMode) return false;
      if (!isVideoPlayerSource()) return false;

      var hrefDomain = registrableDomain(href);
      var destinationDomain = registrableDomain(url);
      return !!hrefDomain && hrefDomain === destinationDomain;
    }

    function shouldAllowLocationChange(url) {
      if (!isCrossDomain(url)) return true;
      if (shouldAllowByPopupAllowlist(url)) return true;
      return consumeGestureFor(url, false);
    }

    function shouldAllowPopup(url) {
      if (normalizeHost(url) === normalizeHost(window.location.href)) return true;
      if (shouldAllowByPopupAllowlist(url)) return true;
      return consumeGestureFor(url, true);
    }

    function neutralizeMetaRefresh(node) {
      if (!node || !node.getAttribute) return;
      var equiv = (node.getAttribute('http-equiv') || '').toLowerCase();
      if (equiv !== 'refresh') return;

      var content = node.getAttribute('content') || '';
      var match = content.match(/url\s*=\s*(.+)$/i);
      if (!match) return;

      var targetUrl = match[1].trim().replace(/^['"]|['"]$/g, '');
      if (!targetUrl) return;
      if (!isCrossDomain(targetUrl)) return;
      if (shouldAllowByPopupAllowlist(targetUrl)) return;

      node.setAttribute('content', '0');
    }

    document.addEventListener('pointerdown', function (event) {
      var tap = readTap(event);
      if (!tap) return;
      trustedGesture = { href: tap.href, timestamp: now() };
      window.setTimeout(resetGesture, 1500);
    }, true);

    var nativeOpen = window.open;
    window.open = function (url, name, features) {
      if (!url || shouldAllowPopup(String(url))) {
        return nativeOpen.call(window, url, name, features);
      }
      return null;
    };

    var locationProto = Object.getPrototypeOf(window.location);
    var assign = locationProto.assign;
    var replace = locationProto.replace;
    var hrefDescriptor = Object.getOwnPropertyDescriptor(locationProto, 'href');

    locationProto.assign = function (url) {
      if (shouldAllowLocationChange(String(url))) {
        return assign.call(this, url);
      }
    };

    locationProto.replace = function (url) {
      if (shouldAllowLocationChange(String(url))) {
        return replace.call(this, url);
      }
    };

    if (hrefDescriptor && hrefDescriptor.set) {
      Object.defineProperty(locationProto, 'href', {
        configurable: false,
        enumerable: hrefDescriptor.enumerable,
        get: hrefDescriptor.get,
        set: function (url) {
          if (shouldAllowLocationChange(String(url))) {
            return hrefDescriptor.set.call(this, url);
          }
        }
      });
    }

    Array.prototype.forEach.call(document.querySelectorAll('meta[http-equiv="refresh"]'), neutralizeMetaRefresh);

    var observer = new MutationObserver(function (mutations) {
      mutations.forEach(function (mutation) {
        Array.prototype.forEach.call(mutation.addedNodes || [], function (node) {
          if (node && node.tagName === 'META') {
            neutralizeMetaRefresh(node);
          }
        });
      });
    });

    observer.observe(document.documentElement || document, { childList: true, subtree: true });
  }
})();
