'use strict';

/**
 * Installs a minimal deny-all TCF/USP stub before page scripts run.
 *
 * The file is loaded twice in recent Gecko builds:
 * 1. Via `browser.contentScripts.register(..., world: "MAIN")` from background.js.
 * 2. Via the manifest content_script fallback.
 *
 * The implementation is idempotent and falls back to script-tag injection when it is
 * running inside Gecko's isolated extension world.
 */
(function () {
  var INSTALL_FLAG = 'data-incognitall-tcf-stub-installed';
  var root = document.documentElement;
  if (root && root.getAttribute(INSTALL_FLAG) === 'true') {
    return;
  }

  function installStub(targetWindow, targetDocument) {
    var docRoot = targetDocument && targetDocument.documentElement;
    if (docRoot && docRoot.getAttribute(INSTALL_FLAG) === 'true') {
      return;
    }

    var listenerId = 1;
    var listeners = Object.create(null);
    var tcData = {
      tcString: 'COvzTO4OvzTO4ABABBENAPCgAAAAAAAAAAAAYgAAAAAAAA',
      cmpId: 31,
      cmpVersion: 1,
      gdprApplies: true,
      eventStatus: 'tcloaded',
      cmpStatus: 'loaded',
      listenerId: 0,
      isServiceSpecific: true,
      useNonStandardStacks: false,
      publisherCC: 'DE',
      purposeOneTreatment: false,
      outOfBand: {
        allowedVendors: {},
        disclosedVendors: {}
      },
      purpose: {
        consents: {},
        legitimateInterests: {}
      },
      vendor: {
        consents: {},
        legitimateInterests: {}
      },
      specialFeatureOptins: {},
      publisher: {
        consents: {},
        legitimateInterests: {},
        customPurpose: {
          consents: {},
          legitimateInterests: {}
        },
        restrictions: {}
      }
    };

    function notifyCallback(callback, success, payload) {
      try {
        callback(payload, success);
      } catch (_) {}
    }

    function cloneTcData() {
      return JSON.parse(JSON.stringify(tcData));
    }

    function buildPing() {
      return {
        gdprApplies: true,
        cmpLoaded: true,
        cmpStatus: 'loaded',
        apiVersion: '2.2',
        tcfPolicyVersion: 2,
        cmpId: tcData.cmpId,
        cmpVersion: tcData.cmpVersion,
        displayStatus: 'hidden'
      };
    }

    targetWindow.__tcfapi = function (command, version, callback, parameter) {
      if (typeof callback !== 'function') {
        return;
      }

      if (version !== 2 && version !== '2' && version !== '2.2') {
        notifyCallback(callback, false, null);
        return;
      }

      if (command === 'ping') {
        notifyCallback(callback, true, buildPing());
        return;
      }

      if (command === 'getTCData') {
        var payload = cloneTcData();
        payload.listenerId = typeof parameter === 'number' ? parameter : 0;
        notifyCallback(callback, true, payload);
        return;
      }

      if (command === 'addEventListener') {
        var id = listenerId++;
        listeners[id] = callback;
        var eventPayload = cloneTcData();
        eventPayload.listenerId = id;
        notifyCallback(callback, true, eventPayload);
        return;
      }

      if (command === 'removeEventListener') {
        var targetId = parameter;
        var removed = !!listeners[targetId];
        delete listeners[targetId];
        notifyCallback(callback, removed, removed);
        return;
      }

      notifyCallback(callback, false, null);
    };

    targetWindow.__uspapi = function (command, version, callback) {
      if (typeof callback !== 'function') {
        return;
      }

      if (version !== 1 && version !== '1') {
        notifyCallback(callback, false, null);
        return;
      }

      if (command === 'getUSPData') {
        notifyCallback(callback, true, { version: 1, uspString: '1YYN' });
        return;
      }

      notifyCallback(callback, false, null);
    };

    if (docRoot) {
      docRoot.setAttribute(INSTALL_FLAG, 'true');
    }
  }

  var pageWindow = window;
  try {
    if (window.wrappedJSObject && window.wrappedJSObject !== window) {
      pageWindow = window.wrappedJSObject;
    }
  } catch (_) {}

  if (pageWindow === window) {
    installStub(window, document);
    return;
  }

  var script = document.createElement('script');
  script.textContent = '(' + installStub.toString() + ')(window, document);';
  (document.documentElement || document.head || document).appendChild(script);
  script.remove();
})();
