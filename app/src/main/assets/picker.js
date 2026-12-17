// Tracker Prezzi - modalita' "tocca il prezzo": evidenzia l'elemento toccato e
// passa all'app un selettore CSS stabile tramite AndroidPicker.onPicked(selettore, testo).
(function () {
  'use strict';
  if (window.__tpPicker) return 'already';
  window.__tpPicker = true;

  var style = document.createElement('style');
  style.id = '__tp_style';
  style.textContent = '.__tp_hl{outline:3px solid #ff5722 !important;outline-offset:2px !important;background:rgba(255,87,34,.18) !important;}';
  (document.head || document.documentElement).appendChild(style);

  function clean(s) { return String(s || '').replace(/[\s\u00a0\u202f]+/g, ' ').trim(); }
  var current = null;
  function hl(el) {
    if (current) current.classList.remove('__tp_hl');
    current = el;
    if (el) el.classList.add('__tp_hl');
  }
  function esc(s) {
    if (window.CSS && CSS.escape) return CSS.escape(s);
    return String(s).replace(/([^a-zA-Z0-9_-])/g, '\\$1');
  }
  function unique(sel) {
    try { return document.querySelectorAll(sel).length === 1; } catch (e) { return false; }
  }
  function stableClass(c) {
    return c && c !== '__tp_hl' && c.length < 40 && !/\d{3,}/.test(c) &&
      !/^(active|selected|hover|focus|show|open|visible|is-.*|js-.*)$/i.test(c);
  }
  function part(el) {
    var tag = el.tagName.toLowerCase();
    if (el.id && !/\d{3,}/.test(el.id) && el.id.length < 50) {
      var idSel = '#' + esc(el.id);
      if (unique(idSel)) return { sel: idSel, done: true };
    }
    var classes = Array.prototype.filter.call(el.classList, stableClass).slice(0, 2);
    var s = tag + classes.map(function (c) { return '.' + esc(c); }).join('');
    var parent = el.parentElement;
    if (parent) {
      var same = Array.prototype.filter.call(parent.children, function (c) { return c.tagName === el.tagName; });
      if (same.length > 1) s += ':nth-of-type(' + (same.indexOf(el) + 1) + ')';
    }
    return { sel: s, done: false };
  }
  function selectorFor(el) {
    var parts = [], node = el;
    for (var depth = 0; node && node.nodeType === 1 && depth < 10; depth++) {
      if (node === document.body || node === document.documentElement) break;
      var p = part(node);
      parts.unshift(p.sel);
      var sel = parts.join(' > ');
      if (p.done || unique(sel)) return sel;
      node = node.parentElement;
    }
    return parts.join(' > ');
  }
  // Risale dall'elemento toccato al contenitore piu' alto che contiene ancora solo il prezzo
  // (es. su Amazon "29," e "99" sono in span separati).
  var NUM = /\d+(?:[.,]\d+)*/g;
  function distinctNumbers(t) {
    var seen = {}, count = 0, m = t.match(NUM) || [];
    for (var i = 0; i < m.length; i++) {
      var k = m[i].replace(/[.,]/g, '');
      if (!seen[k]) { seen[k] = true; count++; }
    }
    return count;
  }
  function pickTarget(el) {
    var n = el, withDigit = null, withCur = null;
    for (var i = 0; i < 6 && n && n !== document.body; i++) {
      var t = clean(n.textContent);
      if (t.length > 40) break;
      // se il contenitore ha gia' due prezzi diversi, salendo ancora si sbaglierebbe prodotto
      if (withDigit && distinctNumbers(t) > 1) break;
      if (/\d/.test(t)) {
        withDigit = n;
        if (/[€$£]|EUR|CHF/i.test(t)) withCur = n;
      }
      n = n.parentElement;
    }
    return withCur || withDigit || el;
  }
  function onTouch(e) { hl(pickTarget(e.target)); }
  function onClick(e) {
    e.preventDefault();
    e.stopPropagation();
    if (e.stopImmediatePropagation) e.stopImmediatePropagation();
    var el = pickTarget(e.target);
    hl(el);
    var sel = selectorFor(el);
    var txt = clean(el.innerText || el.textContent).slice(0, 80);
    if (window.AndroidPicker) window.AndroidPicker.onPicked(sel, txt);
  }
  document.addEventListener('touchstart', onTouch, true);
  document.addEventListener('click', onClick, true);

  window.__tpPickerStop = function () {
    document.removeEventListener('touchstart', onTouch, true);
    document.removeEventListener('click', onClick, true);
    hl(null);
    var s = document.getElementById('__tp_style');
    if (s && s.parentNode) s.parentNode.removeChild(s);
    window.__tpPicker = false;
  };
  return 'ok';
})();
