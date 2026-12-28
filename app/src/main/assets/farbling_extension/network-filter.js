'use strict';

/**
 * Decides whether a request is blocked by ABP-style network rules.
 *
 * Lists hold over 100,000 rules, so a request is compared only with the few that can match it:
 * rules for a host are found by the host of the request, the others by a word they require in the
 * address. A rule with an option this file does not know is dropped: applied without its option it
 * would block too much.
 *
 * Has no dependency on the browser, so `tools/extension-tests` runs it with Node.
 */
var NetworkFilter = (function () {
  var TYPE = {
    script: 1,
    image: 2,
    stylesheet: 4,
    object: 8,
    xmlhttprequest: 16,
    subdocument: 32,
    ping: 64,
    websocket: 128,
    media: 256,
    font: 512,
    other: 1024,
    // What an exception can switch off for a whole page.
    document: 2048,
    elemhide: 4096,
    generichide: 8192,
    specifichide: 16384,
    popup: 32768
  };
  var REQUEST_TYPES = 2047;
  var PAGE_TYPES = TYPE.document | TYPE.elemhide | TYPE.generichide | TYPE.specifichide;

  var TYPE_ALIASES = {
    xhr: 'xmlhttprequest',
    css: 'stylesheet',
    frame: 'subdocument',
    beacon: 'ping',
    doc: 'document',
    ehide: 'elemhide',
    ghide: 'generichide',
    shide: 'specifichide'
  };

  /** Names used by `webRequest` that differ from those of the rules. */
  var WEB_REQUEST_TYPES = {
    sub_frame: TYPE.subdocument,
    beacon: TYPE.ping,
    imageset: TYPE.image,
    object_subrequest: TYPE.object
  };

  var OPTIONS = /\$(~?[\w-]+(?:=[^,]*)?(?:,~?[\w-]+(?:=[^,]*)?)*)$/;
  var PLAIN_HOST = /^\|\|([a-z0-9_-]+(?:\.[a-z0-9_-]+)*)\^$/;
  var HOST_PREFIX = /^\|\|([a-z0-9_-]+(?:\.[a-z0-9_-]+)*)[\^/:?]/;
  var WORD = /[a-z0-9%]+/g;
  var COMMON_WORDS = { http: true, https: true, www: true, com: true };

  /** Second-level names that belong to the public suffix in domains such as `example.co.uk`. */
  var SUFFIX_LABELS = {
    ac: true, co: true, com: true, edu: true, go: true, gob: true, gov: true, gouv: true,
    ne: true, net: true, nom: true, or: true, org: true
  };
  var CACHE_LIMIT = 200;

  function hasTwoLabelSuffix(labels) {
    return labels.length > 2 && labels[labels.length - 1].length === 2 &&
      SUFFIX_LABELS[labels[labels.length - 2]] === true;
  }

  function isAddress(host) {
    return /^[\d.]+$/.test(host) || host.indexOf(':') !== -1;
  }

  /** The host of [url] in lower case, or an empty string. */
  function hostOf(url) {
    try {
      return new URL(url).hostname.toLowerCase().replace(/\.+$/, '');
    } catch (_) {
      return '';
    }
  }

  /** The part of [host] one owner registers, such as `example.co.uk`. */
  function registrableDomain(host) {
    if (!host || isAddress(host)) return host;
    var labels = host.split('.');
    return labels.slice(hasTwoLabelSuffix(labels) ? -3 : -2).join('.');
  }

  /**
   * Every name under which a rule can list [host]: the host, its parent domains, and the same
   * with any ending (`example.*`).
   */
  function domainNames(host) {
    var names = new Set();
    if (!host) return names;
    names.add(host);
    if (isAddress(host)) return names;

    var labels = host.split('.');
    var end = labels.length - (hasTwoLabelSuffix(labels) ? 2 : 1);
    for (var i = 0; i < labels.length; i += 1) {
      names.add(labels.slice(i).join('.'));
      if (i < end) names.add(labels.slice(i, end).join('.') + '.*');
    }
    return names;
  }

  /** Keeps the latest results of [compute], so that the requests of one page share them. */
  function remember(compute) {
    var results = new Map();
    return function (key) {
      if (results.has(key)) return results.get(key);
      if (results.size >= CACHE_LIMIT) results.clear();
      var result = compute(key);
      results.set(key, result);
      return result;
    };
  }

  var cachedDomainNames = remember(domainNames);

  function toRegExp(pattern, matchCase) {
    var flags = matchCase ? '' : 'i';
    try {
      if (pattern.length > 2 && pattern[0] === '/' && pattern[pattern.length - 1] === '/') {
        return new RegExp(pattern.slice(1, -1), flags);
      }

      var prefix = '';
      var suffix = '';
      var body = pattern;
      if (body.indexOf('||') === 0) {
        prefix = '^[a-z][a-z0-9+.-]*:\\/\\/(?:[^\\/?#]*\\.)?';
        body = body.slice(2);
      } else if (body[0] === '|') {
        prefix = '^';
        body = body.slice(1);
      }
      if (body[body.length - 1] === '|') {
        suffix = '$';
        body = body.slice(0, -1);
      }
      if (!prefix) body = body.replace(/^\*+/, '');
      if (!suffix) body = body.replace(/\*+$/, '');

      body = body
        .replace(/[.+?${}()|[\]\\]/g, '\\$&')
        .replace(/\*+/g, '.*')
        .replace(/\^/g, '(?:[^a-zA-Z0-9_.%-]|$)');
      return new RegExp(prefix + body + suffix, flags);
    } catch (_) {
      return null;
    }
  }

  /** Reads the domains of [value] into [rule]. Returns false when none can be used. */
  function readDomains(rule, value) {
    var included = [];
    var excluded = [];
    value.toLowerCase().split('|').forEach(function (name) {
      var domain = name.trim();
      var isExcluded = domain[0] === '~';
      if (isExcluded) domain = domain.slice(1);
      if (!domain || domain[0] === '/') return;
      (isExcluded ? excluded : included).push(domain);
    });
    if (!included.length && !excluded.length) return false;
    if (value.indexOf('/') !== -1 && !included.length) return false;
    rule.included = included.length ? included : null;
    rule.excluded = excluded.length ? excluded : null;
    return true;
  }

  /**
   * Parses one rule without its `@@`, or returns null when it must not be used.
   *
   * [text] must not be a comment, an element-hiding rule or a rule marked `badfilter`.
   */
  function parseRule(text, isException) {
    var match = OPTIONS.exec(text);
    var rule = {
      pattern: match ? text.slice(0, match.index) : text,
      types: REQUEST_TYPES,
      thirdParty: null,
      included: null,
      excluded: null,
      matchCase: false,
      isImportant: false,
      regExp: undefined
    };

    if (match) {
      var types = 0;
      var excludedTypes = 0;
      var options = match[1].split(',');
      for (var i = 0; i < options.length; i += 1) {
        var separator = options[i].indexOf('=');
        var name = (separator === -1 ? options[i] : options[i].slice(0, separator)).toLowerCase();
        var value = separator === -1 ? '' : options[i].slice(separator + 1);
        var isNegated = name[0] === '~';
        if (isNegated) name = name.slice(1);
        name = TYPE_ALIASES[name] || name;

        if (Object.prototype.hasOwnProperty.call(TYPE, name) && !value) {
          if (isNegated) excludedTypes |= TYPE[name];
          else types |= TYPE[name];
        } else if (name === 'third-party' || name === '3p') {
          rule.thirdParty = !isNegated;
        } else if (name === 'first-party' || name === '1p') {
          rule.thirdParty = isNegated;
        } else if (name === 'domain' || name === 'from') {
          if (!readDomains(rule, value)) return null;
        } else if (name === 'match-case') {
          rule.matchCase = true;
        } else if (name === 'important') {
          rule.isImportant = true;
        } else if (name === 'all') {
          types |= REQUEST_TYPES;
        } else {
          return null;
        }
      }
      rule.types = (types || REQUEST_TYPES) & ~excludedTypes;
    }

    // Whole pages and popups are refused by the app, which knows about taps and redirects.
    rule.types &= isException ? REQUEST_TYPES | PAGE_TYPES : REQUEST_TYPES;
    if (!rule.types) return null;

    if (!rule.pattern) rule.pattern = '*';
    var isWideOpen = /^[|*^]*$/.test(rule.pattern);
    if (isWideOpen && !rule.included) return null;
    return rule;
  }

  /** Words that every address matching [pattern] contains whole. */
  function requiredWords(pattern) {
    var text = pattern.toLowerCase();
    if (text[0] === '/' && text.length > 2 && text[text.length - 1] === '/') return [];

    var words = [];
    var found;
    WORD.lastIndex = 0;
    while ((found = WORD.exec(text)) !== null) {
      var before = text[found.index - 1];
      var after = text[found.index + found[0].length];
      var isWhole = before !== undefined && before !== '*' && after !== undefined && after !== '*';
      if (isWhole && found[0].length > 1 && !COMMON_WORDS[found[0]]) words.push(found[0]);
    }
    return words;
  }

  function RuleIndex() {
    this.hosts = new Set();
    this.byHost = new Map();
    this.byWord = new Map();
    this.byDomain = new Map();
    this.others = [];
  }

  function append(map, key, rule) {
    var rules = map.get(key);
    if (rules) rules.push(rule);
    else map.set(key, [rule]);
  }

  RuleIndex.prototype.add = function (rule) {
    var hostMatch = HOST_PREFIX.exec(rule.pattern.toLowerCase());
    if (hostMatch) {
      append(this.byHost, hostMatch[1], rule);
      return;
    }

    var best = null;
    var bestSize = Infinity;
    requiredWords(rule.pattern).forEach(function (word) {
      var size = (this.byWord.get(word) || []).length;
      if (size < bestSize || (size === bestSize && word.length > best.length)) {
        best = word;
        bestSize = size;
      }
    }, this);

    if (best) {
      append(this.byWord, best, rule);
    } else if (rule.included) {
      rule.included.forEach(function (domain) { append(this.byDomain, domain, rule); }, this);
    } else {
      this.others.push(rule);
    }
  };

  function listsAny(domains, names) {
    for (var i = 0; i < domains.length; i += 1) {
      if (names.has(domains[i])) return true;
    }
    return false;
  }

  function matchesRule(rule, request) {
    if (!(rule.types & request.type)) return false;
    if (rule.thirdParty !== null && rule.thirdParty !== request.isThirdParty) return false;
    if (rule.included && !listsAny(rule.included, request.pageNames)) return false;
    if (rule.excluded && listsAny(rule.excluded, request.pageNames)) return false;
    if (rule.regExp === undefined) rule.regExp = toRegExp(rule.pattern, rule.matchCase);
    return rule.regExp !== null && rule.regExp.test(request.url);
  }

  function matchesAny(rules, request) {
    if (!rules) return false;
    for (var i = 0; i < rules.length; i += 1) {
      if (matchesRule(rules[i], request)) return true;
    }
    return false;
  }

  RuleIndex.prototype.matches = function (request) {
    var host = request.host;
    while (host) {
      if ((request.type & REQUEST_TYPES) && this.hosts.has(host)) return true;
      if (matchesAny(this.byHost.get(host), request)) return true;
      var dot = host.indexOf('.');
      host = dot === -1 ? '' : host.slice(dot + 1);
    }

    if (this.byWord.size) {
      if (!request.words) request.words = new Set(request.url.toLowerCase().match(WORD) || []);
      for (var word of request.words) {
        if (matchesAny(this.byWord.get(word), request)) return true;
      }
    }
    if (this.byDomain.size) {
      for (var name of request.pageNames) {
        if (matchesAny(this.byDomain.get(name), request)) return true;
      }
    }
    return matchesAny(this.others, request);
  };

  /** Same rule, same text: the options in any order. */
  function canonicalRule(line) {
    var match = OPTIONS.exec(line);
    if (!match) return line;
    var options = match[1].split(',').filter(function (option) { return option !== 'badfilter'; });
    return line.slice(0, match.index) + '$' + options.sort().join(',');
  }

  function findCancelledRules(lines) {
    var cancelled = new Set();
    lines.forEach(function (line) {
      if (line.indexOf('badfilter') === -1) return;
      var match = OPTIONS.exec(line);
      if (match && match[1].split(',').indexOf('badfilter') !== -1) {
        cancelled.add(canonicalRule(line).replace(/\$$/, ''));
      }
    });
    return cancelled;
  }

  /** The rules of one or more lists, given as [text] with one rule on each line. */
  function RuleSet(text) {
    this.blocking = new RuleIndex();
    this.important = new RuleIndex();
    this.exceptions = new RuleIndex();

    var lines = text ? text.split('\n') : [];
    var cancelled = findCancelledRules(lines);
    for (var i = 0; i < lines.length; i += 1) {
      var line = lines[i].trim();
      if (!line || line[0] === '!' || (line[0] === '[' && line.indexOf('[Adblock') === 0)) continue;
      // Rules on elements belong to cosmetic-filter.js. A leftover would match unrelated addresses.
      if (/\s|#@?[?$]?#/.test(line)) continue;
      if (cancelled.size && cancelled.has(canonicalRule(line))) continue;

      var isException = line.indexOf('@@') === 0;
      if (isException) line = line.slice(2);
      var index = isException ? this.exceptions : this.blocking;

      var plain = PLAIN_HOST.exec(line);
      if (plain) {
        index.hosts.add(plain[1]);
        continue;
      }

      var rule = parseRule(line, isException);
      if (!rule) continue;
      (rule.isImportant && !isException ? this.important : index).add(rule);
    }
  }

  RuleSet.prototype.isBlocked = function (request) {
    return this.blocking.matches(request);
  };

  /** Whether a rule applies that no exception can undo. */
  RuleSet.prototype.isAlwaysBlocked = function (request) {
    return this.important.matches(request);
  };

  RuleSet.prototype.isExcepted = function (request) {
    return this.exceptions.matches(request);
  };

  /** What the exceptions switch off on the page at [url], as bits of [TYPE]. */
  RuleSet.prototype.pageExceptions = function (url) {
    var flags = 0;
    [TYPE.document, TYPE.elemhide, TYPE.generichide, TYPE.specifichide].forEach(function (type) {
      if (this.exceptions.matches(createRequest(url, url, type))) flags |= type;
    }, this);
    return flags;
  };

  function createRequest(url, pageUrl, type) {
    var host = hostOf(url);
    var pageHost = hostOf(pageUrl);
    return {
      url: url,
      host: host,
      type: type,
      pageNames: cachedDomainNames(pageHost),
      // Unknown without a page: then neither rules for own nor for foreign content apply.
      isThirdParty: pageHost ? registrableDomain(host) !== registrableDomain(pageHost) : null,
      words: null
    };
  }

  /** Describes a request reported by `webRequest` that the page at [pageUrl] made. */
  function fromWebRequest(url, pageUrl, webRequestType) {
    var type = WEB_REQUEST_TYPES[webRequestType] || (TYPE[webRequestType] & REQUEST_TYPES) || TYPE.other;
    return createRequest(url, pageUrl, type);
  }

  return {
    TYPE: TYPE,
    RuleSet: RuleSet,
    fromWebRequest: fromWebRequest,
    hostOf: hostOf,
    registrableDomain: registrableDomain,
    domainNames: cachedDomainNames,
    remember: remember
  };
})();

if (typeof module !== 'undefined') module.exports = NetworkFilter;
