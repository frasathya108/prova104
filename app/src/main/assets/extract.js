// Tracker Prezzi - estrazione di titolo, prezzo, immagine e disponibilita' dalla pagina corrente.
// L'app sostituisce il segnaposto in fondo al file con un selettore CSS (stringa JSON) scelto dall'utente, oppure null.
// Ritorna una stringa JSON.
(function (customSelector) {
  'use strict';
  var host = (location.hostname || '').toLowerCase();

  function clean(s) { return String(s == null ? '' : s).replace(/[\s\u00a0\u202f\u2009]+/g, ' ').trim(); }
  function q(sel, root) { try { return (root || document).querySelector(sel); } catch (e) { return null; } }
  function qa(sel, root) { try { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); } catch (e) { return []; } }
  function text(el) {
    if (!el) return '';
    var t = el.innerText;
    if (!t) t = el.textContent;
    return clean(t);
  }
  function textWithoutStrike(el) {
    if (!el) return '';
    var c = el.cloneNode(true);
    qa('del, s, strike, .a-text-price', c).forEach(function (n) { n.parentNode && n.parentNode.removeChild(n); });
    return clean(c.textContent);
  }
  function metaContent(keys) {
    for (var i = 0; i < keys.length; i++) {
      var k = keys[i];
      var el = q('meta[property="' + k + '"]') || q('meta[name="' + k + '"]') || q('meta[itemprop="' + k + '"]');
      if (el && el.getAttribute('content')) return clean(el.getAttribute('content'));
    }
    return '';
  }
  function absUrl(u) {
    if (!u) return '';
    try { return new URL(u, location.href).href; } catch (e) { return u; }
  }
  function asArray(x) { return x == null ? [] : (Array.isArray(x) ? x : [x]); }

  var DIGIT = /\d/;
  var CURRENCY = /(€|EUR|\$|£|CHF)/i;
  var TOKEN = /(?:€|EUR|\$|£|CHF)\s?\d{1,3}(?:[., ]?\d{3})*(?:[.,]\d{1,2})?|\d{1,3}(?:[., ]?\d{3})*(?:[.,]\d{1,2})?\s?(?:€|EUR|\$|£|CHF)|\d+(?:[.,]\d{1,2})?/i;

  function firstPriceToken(s) {
    s = clean(s);
    if (!s || !DIGIT.test(s)) return '';
    var m = s.match(TOKEN);
    return m ? m[0].trim() : '';
  }

  var res = {
    url: location.href, title: '', price: '', machine: false, currency: '',
    image: '', available: null, source: '', blocked: false, selectorMissing: false
  };
  function setPrice(p, source, machine) {
    if (res.price || !p || subitoGone) return false;
    p = clean(p);
    if (!DIGIT.test(p)) return false;
    res.price = p; res.source = source; res.machine = !!machine;
    return true;
  }

  // ---------- 1. selettore scelto dall'utente ----------
  if (customSelector) {
    var cel = q(customSelector);
    if (cel) setPrice(firstPriceToken(textWithoutStrike(cel)), 'selector', false);
    else res.selectorMissing = true;
  }

  // ---------- 2. siti specifici ----------
  function amazonPriceText(el) {
    var t = '';
    if (el.classList && el.classList.contains('a-offscreen')) t = clean(el.textContent);
    var box = el.closest ? el.closest('.a-price') : null;
    if (!t && box) { var off = q('.a-offscreen', box); if (off) t = clean(off.textContent); }
    if (!t && box) {
      var w = q('.a-price-whole', box), f = q('.a-price-fraction', box), sy = q('.a-price-symbol', box);
      if (w) t = clean(w.textContent).replace(/[.,]$/, '') + ',' + (f ? clean(f.textContent) : '00') + ' ' + (sy ? clean(sy.textContent) : '');
    }
    if (!t) t = clean(el.textContent);
    return firstPriceToken(t);
  }
  function amazon() {
    if (!/(^|\.)amazon\./.test(host)) return;
    if (q('form[action*="validateCaptcha"]') || q('input#captchacharacters')) res.blocked = true;
    var sels = [
      '#corePriceDisplay_desktop_feature_div .priceToPay .a-offscreen',
      '#corePriceDisplay_mobile_feature_div .priceToPay .a-offscreen',
      '#corePrice_feature_div .a-price:not(.a-text-price) .a-offscreen',
      '#corePrice_mobile_feature_div .a-price:not(.a-text-price) .a-offscreen',
      '#apex_offerDisplay_mobile .priceToPay .a-offscreen',
      '#apex_offerDisplay_desktop .priceToPay .a-offscreen',
      '#apex_desktop .priceToPay .a-offscreen',
      '.priceToPay .a-offscreen',
      '.priceToPay',
      '#apex_offerDisplay_mobile .a-price:not(.a-text-price) .a-offscreen',
      '#tp_price_block_total_price_ww .a-offscreen',
      '#priceblock_dealprice', '#priceblock_ourprice', '#priceblock_saleprice',
      '#kindle-price', '#price_inside_buybox', '#newBuyBoxPrice',
      '#buybox .a-price:not(.a-text-price) .a-offscreen'
    ];
    outer:
    for (var i = 0; i < sels.length; i++) {
      var els = qa(sels[i]);
      for (var j = 0; j < els.length; j++) {
        if (setPrice(amazonPriceText(els[j]), 'amazon', false)) break outer;
      }
    }
    if (!res.title) res.title = text(q('#productTitle')) || text(q('#title'));
    var img = q('#landingImage') || q('#imgBlkFront') || q('#ebooksImgBlkFront') || q('#main-image') || q('#imgTagWrapperId img');
    if (img && !res.image) res.image = absUrl(img.getAttribute('data-old-hires') || img.getAttribute('src') || '');
    var av = text(q('#availability'));
    if (av) {
      res.available = !/non disponibile|attualmente non|currently unavailable|nicht verf|no disponible|indisponible/i.test(av);
    } else if (q('#add-to-cart-button') || q('#buy-now-button') || q('input[name="submit.add-to-cart"]')) {
      res.available = true;
    } else if (q('#outOfStock') || q('#outOfStockBuyBox_feature_div .a-color-price')) {
      res.available = false;
    }
  }

  function deepFind(node, pred, depth) {
    if (!node || typeof node !== 'object' || depth > 16) return undefined;
    if (pred(node)) return node;
    var ks = Object.keys(node);
    for (var i = 0; i < ks.length; i++) {
      var r = deepFind(node[ks[i]], pred, depth + 1);
      if (r !== undefined) return r;
    }
    return undefined;
  }
  // Su Subito la pagina contiene anche altri annunci (suggeriti, simili): il prezzo va preso
  // solo dall'annuncio con lo stesso ID del link, e un annuncio scaduto non ha prezzo.
  var subitoGone = false;
  function subitoPrice(features) {
    var pf = null;
    if (Array.isArray(features)) {
      for (var i = 0; i < features.length; i++) if (features[i] && features[i].uri === '/price') pf = features[i];
    } else if (features && typeof features === 'object') {
      pf = features['/price'];
    }
    var vals = pf && asArray(pf.values);
    if (!vals || !vals.length) return false;
    var v = vals[0];
    if (v.key != null && /^\d+([.,]\d+)?$/.test(String(v.key))) return setPrice(String(v.key), 'subito', true);
    return setPrice(firstPriceToken(v.value || v.key || ''), 'subito', false);
  }
  function subito() {
    if (!/(^|\.)subito\.it$/.test(host)) return;
    var bodyText = document.body ? clean(document.body.textContent).slice(0, 30000) : '';
    var gone = /annuncio non esiste pi|annuncio (e' |è )?(scaduto|stato rimosso|rimosso)|annuncio non (e' |è )?pi(u'|ù) disponibile|oggetto venduto/i;
    if (gone.test(clean(document.title)) || gone.test(text(q('h1'))) || gone.test(bodyText.slice(0, 3000))) {
      subitoGone = true;
      res.available = false;
      res.price = ''; res.source = ''; res.machine = false;
      return;
    }
    var m = location.pathname.match(/-(\d{6,})\.htm/);
    var adId = m ? m[1] : null;
    var nd = q('#__NEXT_DATA__');
    if (nd && adId) {
      try {
        var data = JSON.parse(nd.textContent);
        var ad = deepFind(data, function (o) {
          return typeof o.urn === 'string' && o.urn.indexOf(adId) >= 0 && (o.features || o.subject);
        }, 0);
        if (ad) {
          if (ad.features) subitoPrice(ad.features);
          if (!res.title && typeof ad.subject === 'string') res.title = clean(ad.subject);
        }
      } catch (e) { /* struttura cambiata: si passa ai metodi generici */ }
    }
    if (!res.price) {
      // prezzo nel riquadro principale dell'annuncio, non nelle liste di annunci simili
      var cands = qa('[class*="AdInfo_price"], [class*="ad-info__price"], main [class*="price"], [class*="price"]');
      for (var i = 0; i < cands.length; i++) {
        var c = cands[i];
        if (c.closest && c.closest('a[href*=".htm"], [class*="item-card"], [class*="ItemCard"], [class*="similar"], [class*="carousel"], aside')) continue;
        var t = text(c);
        if (t.length < 30 && CURRENCY.test(t) && setPrice(firstPriceToken(t), 'subito', false)) break;
      }
    }
  }

  // ---------- 3. JSON-LD (schema.org) ----------
  var PRODUCT_TYPES = ['product', 'productgroup', 'individualproduct', 'productmodel', 'vehicle', 'car', 'book'];
  function typesOf(n) { return asArray(n && n['@type']).map(function (t) { return String(t).toLowerCase(); }); }
  function isProduct(n) { var t = typesOf(n); for (var i = 0; i < t.length; i++) if (PRODUCT_TYPES.indexOf(t[i]) >= 0) return true; return false; }
  function findProduct(node, depth) {
    if (!node || depth > 8) return null;
    if (Array.isArray(node)) {
      for (var i = 0; i < node.length; i++) { var r = findProduct(node[i], depth + 1); if (r) return r; }
      return null;
    }
    if (typeof node !== 'object') return null;
    if (isProduct(node)) return node;
    var keys = ['@graph', 'mainEntity', 'itemOffered', 'about', 'itemListElement', 'item'];
    for (var k = 0; k < keys.length; k++) { var r2 = findProduct(node[keys[k]], depth + 1); if (r2) return r2; }
    return null;
  }
  function pickOffer(offers, depth) {
    var list = asArray(offers), best = null;
    for (var i = 0; i < list.length; i++) {
      var o = list[i];
      if (!o || typeof o !== 'object') continue;
      var price = o.price, cur = o.priceCurrency;
      if ((price == null || price === '') && o.lowPrice != null) price = o.lowPrice;
      if ((price == null || price === '') && o.priceSpecification) {
        var specs = asArray(o.priceSpecification);
        for (var s = 0; s < specs.length; s++) {
          if (specs[s] && specs[s].price != null) { price = specs[s].price; cur = cur || specs[s].priceCurrency; break; }
        }
      }
      if ((price == null || price === '') && o.offers && depth < 3) {
        var inner = pickOffer(o.offers, depth + 1);
        if (inner) { price = inner.price; cur = cur || inner.currency; }
      }
      if (price == null || price === '') continue;
      var n = parseFloat(String(price).replace(/[^\d.,]/g, '').replace(',', '.'));
      var cand = { price: String(price), currency: cur ? String(cur) : '', availability: o.availability ? String(o.availability) : '', n: n };
      if (!best || (n > 0 && (!(best.n > 0) || n < best.n))) best = cand;
    }
    return best;
  }
  function imageFrom(x) {
    var a = asArray(x);
    for (var i = 0; i < a.length; i++) {
      var v = a[i];
      if (typeof v === 'string' && v) return v;
      if (v && typeof v === 'object' && (v.url || v.contentUrl)) return v.url || v.contentUrl;
    }
    return '';
  }
  var ldProduct = null, ldOffer = null;
  qa('script[type="application/ld+json"]').forEach(function (sc) {
    var raw = sc.textContent || '', data = null;
    try { data = JSON.parse(raw); } catch (e) {
      try { data = JSON.parse(raw.replace(/[\n\r\t]+/g, ' ')); } catch (e2) { return; }
    }
    var p = findProduct(data, 0);
    if (p) {
      if (!ldProduct) ldProduct = p;
      if (!ldOffer) {
        ldOffer = pickOffer(p.offers, 0);
        if (!ldOffer && p.hasVariant) {
          var vs = asArray(p.hasVariant);
          for (var v = 0; v < vs.length && !ldOffer; v++) ldOffer = pickOffer(vs[v] && vs[v].offers, 0);
        }
      }
    } else if (!ldOffer) {
      var top = asArray(data);
      for (var t = 0; t < top.length; t++) {
        if (typesOf(top[t]).indexOf('offer') >= 0) {
          ldOffer = pickOffer(top[t], 0);
          if (ldOffer) { if (!ldProduct && top[t].itemOffered) ldProduct = top[t].itemOffered; break; }
        }
      }
    }
  });

  amazon();
  subito();

  if (ldOffer) {
    var lp = String(ldOffer.price);
    // schema.org usa il punto come separatore decimale; alcuni siti mettono testo "umano"
    var machine = /^\s*\d+(\.\d+)?\s*$/.test(lp);
    setPrice(machine ? lp : firstPriceToken(lp), 'jsonld', machine);
    if (!res.currency && ldOffer.currency) res.currency = ldOffer.currency;
    if (res.available == null && ldOffer.availability) {
      if (/outofstock|soldout|discontinued/i.test(ldOffer.availability)) res.available = false;
      else if (/instock|limitedavailability|onlineonly|preorder|presale|backorder/i.test(ldOffer.availability)) res.available = true;
    }
  }
  if (ldProduct) {
    if (!res.title && ldProduct.name) res.title = clean(ldProduct.name);
    if (!res.image) res.image = absUrl(imageFrom(ldProduct.image));
  }

  // ---------- 4. meta tag e microdata ----------
  var mp = metaContent(['product:price:amount', 'og:price:amount']);
  if (mp) setPrice(mp, 'meta', /^\s*\d+(\.\d+)?\s*$/.test(mp));
  if (!res.currency) res.currency = metaContent(['product:price:currency', 'og:price:currency']);
  if (!res.price) {
    var ips = qa('[itemprop="price"]');
    for (var i = 0; i < ips.length && !res.price; i++) {
      if (ips[i].closest && ips[i].closest('del, s, strike')) continue;
      var c = ips[i].getAttribute('content');
      if (c && DIGIT.test(c)) setPrice(c, 'microdata', /^\s*\d+(\.\d+)?\s*$/.test(c));
      else setPrice(firstPriceToken(text(ips[i])), 'microdata', false);
    }
  }
  if (!res.currency) {
    var ic = q('[itemprop="priceCurrency"]');
    if (ic) res.currency = clean(ic.getAttribute('content') || ic.textContent);
  }

  // ---------- 5. piattaforme e-commerce comuni ----------
  var PLATFORM = [
    { sel: '.current-price-value', attr: 'content' },                          // PrestaShop
    { sel: '.current-price [itemprop="price"]', attr: 'content' },
    { sel: '#our_price_display' },
    { sel: '.summary .price ins .woocommerce-Price-amount' },                   // WooCommerce
    { sel: '.summary .price .woocommerce-Price-amount' },
    { sel: '.product .summary .price' },
    { sel: '[data-price-type="finalPrice"]', attr: 'data-price-amount' },        // Magento
    { sel: '.product-info-main .price-final_price .price' },
    { sel: '[data-product-price]' },                                            // Shopify
    { sel: '.price__current' }, { sel: '.price-item--sale' }, { sel: '.price-item--regular' },
    { sel: '.product__price' }, { sel: '.product-single__price' },
    { sel: '#price' }, { sel: '.product-price' }, { sel: '.price-current' }, { sel: '.sale-price' }
  ];
  for (var pi = 0; pi < PLATFORM.length && !res.price; pi++) {
    var pe = qa(PLATFORM[pi].sel);
    for (var pj = 0; pj < pe.length && !res.price; pj++) {
      var el = pe[pj];
      if (el.closest && el.closest('del, s, strike')) continue;
      if (PLATFORM[pi].attr) {
        var av2 = el.getAttribute(PLATFORM[pi].attr);
        if (av2 && DIGIT.test(av2)) { setPrice(av2, 'platform', /^\s*\d+(\.\d+)?\s*$/.test(av2)); continue; }
      }
      var tt = textWithoutStrike(el);
      if (tt.length < 60) setPrice(firstPriceToken(tt), 'platform', false);
    }
  }

  // ---------- 6. euristica: il prezzo piu' grande e in alto nella pagina ----------
  if (!res.price && document.body) {
    var hasLayout = document.body.getBoundingClientRect().height > 0;
    var vh = window.innerHeight || 800;
    var best = null, bestScore = 0;
    var all = qa('body *');
    var skipTags = /^(SCRIPT|STYLE|NOSCRIPT|OPTION|SELECT|TEXTAREA|DEL|S|STRIKE|BUTTON|A)$/;
    var badCtx = 'del, s, strike, nav, footer, [class*="old-price"], [class*="oldPrice"], [class*="strike"], [class*="was-price"], [class*="crossed"], [class*="related"], [class*="carousel"], [class*="recommend"], [class*="similar"]';
    for (var h = 0; h < all.length && h < 8000; h++) {
      var e = all[h];
      if (skipTags.test(e.tagName) || e.children.length > 4) continue;
      var et = clean(e.textContent);
      if (et.length < 2 || et.length > 25 || !CURRENCY.test(et) || !DIGIT.test(et)) continue;
      var tok = firstPriceToken(et);
      if (!tok || !CURRENCY.test(tok)) continue;
      if (e.closest && e.closest(badCtx)) continue;
      var fs = 14, posFactor = 1;
      if (hasLayout) {
        var cs = window.getComputedStyle(e);
        if (cs.display === 'none' || cs.visibility === 'hidden') continue;
        if (/line-through/.test(cs.textDecorationLine || cs.textDecoration || '')) continue;
        var r = e.getBoundingClientRect();
        if (r.width === 0 && r.height === 0) continue;
        fs = parseFloat(cs.fontSize) || 14;
        var top = r.top + (window.scrollY || 0);
        posFactor = top < vh * 1.5 ? 2 : (top < vh * 3 ? 1 : 0.4);
      }
      var idc = ((e.id || '') + ' ' + (typeof e.className === 'string' ? e.className : '')).toLowerCase();
      var score = fs * posFactor * (/price|prezzo|prix|preis/.test(idc) ? 1.5 : 1);
      if (score > bestScore) { bestScore = score; best = tok; }
    }
    if (best) setPrice(best, 'heuristic', false);
  }

  // ---------- pagine di verifica anti-bot (Cloudflare, DataDome, ...) ----------
  if (!res.price && !subitoGone) {
    var dt = clean(document.title);
    var bt = document.body ? clean(document.body.textContent).slice(0, 1500) : '';
    if (/^(just a moment|un momento|solo un momento|ci siamo quasi|attendere|attention required|access denied|accesso negato|verifica|one more step|robot check|pardon our interruption)/i.test(dt) ||
        /performing security verification|verifica di sicurezza in corso|verify you are human|verifica di essere un essere umano|checking your browser|controllo del browser|enable javascript and cookies to continue|inserisci i caratteri|enter the characters you see/i.test(bt) ||
        window._cf_chl_opt || q('#challenge-form') || q('#challenge-running') || q('#challenge-stage') ||
        q('#cf-chl-widget') || q('.cf-turnstile') || q('[name="cf-turnstile-response"]') ||
        q('script[src*="challenge-platform/h/"][src*="orchestrate"]') ||
        q('iframe[src*="challenges.cloudflare.com"]') || q('script[src*="challenges.cloudflare.com"]') ||
        q('iframe[src*="captcha-delivery.com"]') || q('iframe[src*="hcaptcha.com"]') || q('#px-captcha')) {
      res.blocked = true;
    }
  }

  // ---------- titolo, immagine, valuta ----------
  if (!res.title) res.title = metaContent(['og:title', 'twitter:title']) || text(q('h1')) || clean(document.title);
  if (!res.image) res.image = absUrl(metaContent(['og:image', 'og:image:secure_url', 'twitter:image']));
  if (!res.currency && res.price) {
    if (/€|EUR/i.test(res.price)) res.currency = 'EUR';
    else if (/£|GBP/i.test(res.price)) res.currency = 'GBP';
    else if (/CHF/i.test(res.price)) res.currency = 'CHF';
    else if (/\$|USD/i.test(res.price)) res.currency = 'USD';
  }
  res.title = res.title.slice(0, 300);
  return JSON.stringify(res);
})(__SELECTOR__);
