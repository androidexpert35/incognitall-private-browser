'use strict';

/**
 * Finds the selectors of ABP-style element-hiding rules that a page needs.
 *
 * Lists hold over 30,000 selectors for every site. Giving them all to each page would slow it, so
 * those that need a class or an id wait until the page reports that name. Selectors for the site
 * and those without such a name are given at once.
 *
 * Has no dependency on the browser, so `tools/extension-tests` runs it with Node.
 */
var CosmeticFilter = (function () {
  // The first one of a line: a selector can contain `##` itself.
  var SEPARATOR = /#(@?)([?$]?)#/;
  var NAME = /^(?:[a-zA-Z][\w-]*)?([.#][A-Za-z_-][\w-]*)(?![\w\\-])/;
  var SELECTORS_PER_RULE = 500;

  function append(map, key, selector) {
    var selectors = map.get(key);
    if (!selectors) map.set(key, [selector]);
    else if (selectors[selectors.length - 1] !== selector) selectors.push(selector);
  }

  /** Splits [line] into its parts, or returns null when the rule cannot become a style. */
  function parseRule(line) {
    if (!line || line[0] === '!') return null;
    var match = SEPARATOR.exec(line);
    if (!match || match[2] === '$') return null;

    var selector = line.slice(match.index + match[0].length).trim();
    if (!selector || selector[0] === '^' || selector.indexOf('+js') === 0) return null;
    return {
      domains: line.slice(0, match.index).trim(),
      selector: selector.replace(/:-abp-has\(/g, ':has('),
      isException: match[1] === '@'
    };
  }

  /**
   * The rules of one or more lists, given as [text] with one rule on each line.
   *
   * [isValidSelector] tells whether the browser accepts a selector. One it refuses would make it
   * ignore all the selectors of the same style rule.
   */
  function RuleSet(text, isValidSelector) {
    this.isValidSelector = isValidSelector;
    this.byName = new Map();
    this.nameless = new Set();
    this.byDomain = new Map();
    this.exceptionsByDomain = new Map();
    /** Where a rule for all other sites does not apply. */
    this.generalExclusions = new Map();
    this.exceptions = new Set();
    this.namelessChecked = null;

    var lines = text ? text.split('\n') : [];
    for (var i = 0; i < lines.length; i += 1) {
      var rule = parseRule(lines[i].trim());
      if (rule) this.add(rule);
    }
  }

  RuleSet.prototype.add = function (rule) {
    var included = [];
    var excluded = [];
    rule.domains.toLowerCase().split(',').forEach(function (name) {
      var domain = name.trim();
      if (domain[0] === '~') excluded.push(domain.slice(1));
      else if (domain) included.push(domain);
    });

    var target = rule.isException ? this.exceptionsByDomain : this.byDomain;
    included.forEach(function (domain) { append(target, domain, rule.selector); });
    if (!rule.isException) {
      // `~a.example##.ad` leaves alone a rule written for `a.example` itself.
      var exclusions = included.length ? this.exceptionsByDomain : this.generalExclusions;
      excluded.forEach(function (domain) { append(exclusions, domain, rule.selector); });
    }
    if (included.length) return;

    if (rule.isException) {
      this.exceptions.add(rule.selector);
      return;
    }
    var name = rule.selector.indexOf(',') === -1 ? NAME.exec(rule.selector) : null;
    if (name) append(this.byName, name[1], rule.selector);
    else this.nameless.add(rule.selector);
  };

  function collect(map, names, target) {
    names.forEach(function (name) {
      (map.get(name) || []).forEach(function (selector) { target.add(selector); });
    });
    return target;
  }

  RuleSet.prototype.exceptionsFor = function (names) {
    return collect(this.exceptionsByDomain, names, new Set());
  };

  RuleSet.prototype.generalExceptionsFor = function (names) {
    return collect(this.generalExclusions, names, this.exceptionsFor(names));
  };

  RuleSet.prototype.keep = function (selectors, exceptions) {
    var kept = [];
    selectors.forEach(function (selector) {
      if (exceptions.has(selector) || this.exceptions.has(selector)) return;
      if (this.isValidSelector(selector)) kept.push(selector);
    }, this);
    return kept;
  };

  /** Selectors written for the site known under [names], see `NetworkFilter.domainNames`. */
  RuleSet.prototype.siteSelectors = function (names) {
    return this.keep(collect(this.byDomain, names, new Set()), this.exceptionsFor(names));
  };

  /** Selectors for every site that name no class or id. */
  RuleSet.prototype.namelessSelectors = function (names) {
    if (!this.namelessChecked) this.namelessChecked = this.keep(this.nameless, new Set());
    var exceptions = this.generalExceptionsFor(names);
    if (!exceptions.size) return this.namelessChecked;
    return this.namelessChecked.filter(function (selector) { return !exceptions.has(selector); });
  };

  /** Selectors for every site that need one of [pageNames], such as `.banner` or `#ad`. */
  RuleSet.prototype.namedSelectors = function (names, pageNames) {
    var found = new Set();
    pageNames.forEach(function (pageName) {
      (this.byName.get(pageName) || []).forEach(function (selector) { found.add(selector); });
    }, this);
    return found.size ? this.keep(found, this.generalExceptionsFor(names)) : [];
  };

  /** A style that hides everything matching [selectors]. */
  function toCss(selectors) {
    var rules = [];
    for (var i = 0; i < selectors.length; i += SELECTORS_PER_RULE) {
      rules.push(selectors.slice(i, i + SELECTORS_PER_RULE).join(',\n') + '{display:none!important}');
    }
    return rules.join('\n');
  }

  return { RuleSet: RuleSet, toCss: toCss };
})();

if (typeof module !== 'undefined') module.exports = CosmeticFilter;
