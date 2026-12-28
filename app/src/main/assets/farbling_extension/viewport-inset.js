'use strict';

/**
 * Insets page content below the app's collapsing top chrome (address-bar row) so the
 * toolbar does not overlap web content at the top of the page.
 *
 * The inset height is supplied by native code in DEVICE pixels (the measured top-chrome
 * height) and delivered over a `viewport-inset-content` port from the background script.
 * It is converted to CSS pixels here using the live `devicePixelRatio`, then applied as
 * `padding-top` on the document element. Because the padding is part of the normal document
 * flow, it scrolls away with the page exactly like any other content — which keeps the
 * existing touch-driven toolbar collapse perfectly smooth (no surface translation, no engine
 * resize).
 *
 * The background script sends the current value on connect and pushes updates afterwards, so
 * a value that arrives after the first page load (or changes on rotation) is reflected.
 *
 * Limitation: elements with `position: fixed; top: 0` are positioned relative to the visual
 * viewport and are not affected by document padding, so sticky site headers can still appear
 * under the bar. Fixing those would require the engine's dynamic-toolbar inset.
 *
 * Top frame only (`all_frames: false`): the inset belongs to the outermost document.
 */
(function () {
  var STYLE_ID = 'incognitall-viewport-inset';

  function apply(devicePx) {
    var px = Number(devicePx) || 0;
    var dpr = window.devicePixelRatio || 1;
    var cssPx = px > 0 ? Math.round(px / dpr) : 0;

    var root = document.documentElement;
    if (!root) return;

    var style = document.getElementById(STYLE_ID);
    if (!style) {
      style = document.createElement('style');
      style.id = STYLE_ID;
      (document.head || root).appendChild(style);
    }
    style.textContent = cssPx > 0
      ? 'html{padding-top:' + cssPx + 'px !important;}'
      : '';
  }

  try {
    var port = browser.runtime.connect({ name: 'viewport-inset-content' });
    port.onMessage.addListener(function (devicePx) {
      apply(devicePx);
    });
  } catch (_) {}
})();
