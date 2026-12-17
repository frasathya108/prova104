const fs = require('fs');
const path = require('path');
const { JSDOM } = require('jsdom');

const ASSETS = process.argv[2];
const extractSrc = fs.readFileSync(path.join(ASSETS, 'extract.js'), 'utf8');
const pickerSrc = fs.readFileSync(path.join(ASSETS, 'picker.js'), 'utf8');

function run(html, url, selector) {
  const dom = new JSDOM(html, { url, runScripts: 'outside-only' });
  const src = extractSrc.replace('__SELECTOR__', JSON.stringify(selector == null ? null : selector));
  return JSON.parse(dom.window.eval(src));
}

let fails = 0;
function check(name, got, exp) {
  const bad = Object.keys(exp).filter(k => JSON.stringify(got[k]) !== JSON.stringify(exp[k]));
  if (bad.length) { fails++; console.log('FAIL', name, bad.map(k => `${k}: got ${JSON.stringify(got[k])} want ${JSON.stringify(exp[k])}`).join('; ')); }
  else console.log('ok  ', name, `[${got.source}] ${got.price} | ${got.title.slice(0, 40)}`);
}

// Amazon: prezzo di listino barrato prima, prezzo vero in priceToPay
check('amazon desktop', run(`<html><head><title>Amazon.it</title></head><body>
<span id="productTitle">  Cuffie Bluetooth XYZ  </span>
<div id="corePriceDisplay_desktop_feature_div">
 <span class="a-price a-text-price"><span class="a-offscreen">129,99€</span></span>
 <span class="a-price priceToPay"><span class="a-offscreen">89,99€</span><span aria-hidden="true"><span class="a-price-whole">89<span class="a-price-decimal">,</span></span><span class="a-price-fraction">99</span><span class="a-price-symbol">€</span></span></span>
</div>
<img id="landingImage" data-old-hires="https://m.media-amazon.com/images/I/abc.jpg" src="x.jpg">
<div id="availability"><span>Disponibilità immediata</span></div>
<div class="carousel"><span class="a-price"><span class="a-offscreen">9,99€</span></span></div>
</body></html>`, 'https://www.amazon.it/dp/B0ABCDEFGH'), { price: '89,99€', source: 'amazon', title: 'Cuffie Bluetooth XYZ', image: 'https://m.media-amazon.com/images/I/abc.jpg', available: true, currency: 'EUR' });

// Amazon mobile con offscreen vuoto: ricostruisce da whole/fraction
check('amazon mobile whole/fraction', run(`<body><h1 id="title">TV 55"</h1>
<div id="corePrice_mobile_feature_div"><span class="a-price"><span class="a-offscreen"></span><span aria-hidden="true"><span class="a-price-symbol">€</span><span class="a-price-whole">1.299<span class="a-price-decimal">,</span></span><span class="a-price-fraction">00</span></span></span></div>
<div id="availability">Attualmente non disponibile.</div></body>`, 'https://www.amazon.it/gp/aw/d/B0XXXXXXXX'), { price: '1.299,00 €', available: false });

check('amazon captcha', run(`<body><form action="/errors/validateCaptcha"><input id="captchacharacters"></form></body>`, 'https://www.amazon.it/dp/B0ABCDEFGH'), { blocked: true, price: '' });

check('cloudflare challenge', run(`<html><head><title>Just a moment...</title></head><body><h1>redgaming.it</h1><div id="challenge-stage"></div></body></html>`, 'https://redgaming.it/'), { blocked: true, price: '' });
check('pagina normale non bloccata', run(`<head><title>Mouse | Negozio</title><script src="/cdn-cgi/challenge-platform/scripts/jsd/main.js"></script></head><body><h1>Mouse</h1><span itemprop="price" content="19.90"></span></body>`, 'https://negozio.it/mouse'), { blocked: false, price: '19.90' });

// JSON-LD con @graph e AggregateOffer
check('jsonld graph aggregate', run(`<head><script type="application/ld+json">{"@context":"https://schema.org","@graph":[{"@type":"WebPage"},{"@type":"Product","name":"Mouse Gaming RGB","image":["https://shop.it/m.jpg"],"offers":{"@type":"AggregateOffer","lowPrice":"39.90","highPrice":"49.90","priceCurrency":"EUR","availability":"https://schema.org/InStock"}}]}</script></head><body><h1>altro</h1></body>`, 'https://shop.it/p/mouse'), { price: '39.90', machine: true, source: 'jsonld', title: 'Mouse Gaming RGB', currency: 'EUR', available: true, image: 'https://shop.it/m.jpg' });

// JSON-LD con piu' offerte: prende la piu' bassa; immagine come ImageObject relativo
check('jsonld multi offers', run(`<script type="application/ld+json">[{"@type":"Product","name":"SSD 2TB","image":{"@type":"ImageObject","url":"/img/ssd.png"},"offers":[{"@type":"Offer","price":"149.00","priceCurrency":"EUR","availability":"OutOfStock"},{"@type":"Offer","price":"139.50","priceCurrency":"EUR","availability":"InStock"}]}]</script>`, 'https://negozio.it/ssd'), { price: '139.50', image: 'https://negozio.it/img/ssd.png', available: true });

// JSON-LD ProductGroup con varianti
check('jsonld productgroup', run(`<script type="application/ld+json">{"@type":"ProductGroup","name":"Felpa","hasVariant":[{"@type":"Product","offers":{"@type":"Offer","price":59.95,"priceCurrency":"EUR"}}]}</script>`, 'https://moda.it/felpa'), { price: '59.95', title: 'Felpa' });

// JSON-LD con prezzo scritto male e newline dentro le stringhe
check('jsonld human price + bad json', run(`<script type="application/ld+json">{"@type":"Product","name":"Tastiera
meccanica","offers":{"price":"1.249,00 €","priceCurrency":"EUR"}}</script>`, 'https://x.it/k'), { price: '1.249,00 €', machine: false, title: 'Tastiera meccanica' });

// Shopify: meta og:price
check('shopify meta', run(`<head><meta property="og:title" content="GPU RTX"><meta property="og:image" content="//cdn.shopify.com/g.jpg"><meta property="og:price:amount" content="699.00"><meta property="og:price:currency" content="EUR"></head><body><span class="price-item price-item--regular">€699,00</span></body>`, 'https://www.redgaming.it/products/gpu'), { price: '699.00', source: 'meta', currency: 'EUR', title: 'GPU RTX', image: 'https://cdn.shopify.com/g.jpg' });

// WooCommerce in saldo: deve prendere il prezzo in <ins>, non quello barrato
check('woocommerce sale', run(`<body><h1 class="product_title">Sedia gaming</h1><div class="product"><div class="summary"><p class="price"><del><span class="woocommerce-Price-amount amount">249,00&nbsp;€</span></del> <ins><span class="woocommerce-Price-amount amount">199,00&nbsp;€</span></ins></p></div></div></body>`, 'https://store.it/sedia'), { price: '199,00 €', source: 'platform', title: 'Sedia gaming' });

// PrestaShop: attributo content
check('prestashop', run(`<body><h1>Monitor 27</h1><div class="current-price"><span class="current-price-value" content="279.9">279,90 €</span></div></body>`, 'https://presta.it/monitor'), { price: '279.9', machine: true });

// Microdata
check('microdata', run(`<div itemscope itemtype="https://schema.org/Product"><h1 itemprop="name">Lampada</h1><span itemprop="price" content="24.50">24,50 €</span><meta itemprop="priceCurrency" content="EUR"></div>`, 'https://x.it/lampada'), { price: '24.50', source: 'microdata', currency: 'EUR' });

// Subito con __NEXT_DATA__ (features come mappa e come array)
check('subito next data map', run(`<body><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"initialState":{"detail":{"item":{"subject":"PS5 come nuova","urn":"id:ad:list:100000001","features":{"/price":{"uri":"/price","label":"Prezzo","values":[{"key":"350","value":"350 €"}]}}}}}}}}</script><h1>PS5 come nuova</h1></body>`, 'https://www.subito.it/console-videogiochi/ps5-milano-100000001.htm'), { price: '350', machine: true, source: 'subito', title: 'PS5 come nuova' });
check('subito next data array', run(`<body><script id="__NEXT_DATA__" type="application/json">{"props":{"ad":{"subject":"Bici","urn":"id:ad:list:200000002","urls":{},"features":[{"uri":"/condition","values":[{"key":"20","value":"Usato"}]},{"uri":"/price","values":[{"key":"1.200 €","value":"1.200 €"}]}]}}}</script></body>`, 'https://www.subito.it/biciclette/bici-roma-200000002.htm'), { price: '1.200 €', machine: false, title: 'Bici' });
check('subito dom fallback', run(`<body><h1>Divano</h1><p class="index-module_price__N7M2x">150 €</p><a href="/arredamento/altro-2.htm"><p class="item-price">90 €</p></a></body>`, 'https://www.subito.it/arredamento/divano-milano-123456789.htm'), { price: '150 €', source: 'subito' });
// annuncio scaduto: la pagina mostra altri annunci con prezzo, ma non va preso nessun prezzo
check('subito annuncio scaduto', run(`<head><title>Questo annuncio non esiste più</title><meta property="og:price:amount" content="460"></head><body><h1>Questo annuncio non esiste più</h1><script id="__NEXT_DATA__" type="application/json">{"props":{"items":[{"urn":"id:ad:x:list:999999999","subject":"PS5 altra","features":{"/price":{"values":[{"key":"460","value":"460 €"}]}}}]}}</script><div class="similar"><span class="price">460 €</span></div></body>`, 'https://www.subito.it/videogiochi/ps5-digital-edition-milano-641858762.htm'), { price: '', available: false, blocked: false });
// suggerimenti prima dell'annuncio vero nel JSON: deve prendere quello con l'ID del link
check('subito id annuncio', run(`<body><script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"related":[{"urn":"id:ad:x:list:111111111","subject":"Altro","features":{"/price":{"values":[{"key":"99","value":"99 €"}]}}}],"ad":{"urn":"id:ad:x:list:662587909","subject":"7900xtx","features":{"/price":{"values":[{"key":"650","value":"650 €"}]}}}}}}</script></body>`, 'https://www.subito.it/informatica/7900xtx-roma-662587909.htm'), { price: '650', title: '7900xtx', source: 'subito' });
check('cloudflare italiano', run(`<html><head><title>Solo un momento...</title></head><body><h1>redgaming.it</h1><p>Verifica di sicurezza in corso</p></body></html>`, 'https://redgaming.it/prodotto'), { blocked: true });

// Solo euristica
check('heuristic', run(`<body><nav><span>Carrello 0,00 €</span></nav><h1>Prodotto strano</h1><div class="box"><span class="big-prezzo">€ 42,00</span></div><div class="related"><span>€ 5,00</span></div></body>`, 'https://strano.it/p'), { price: '€ 42,00', source: 'heuristic', title: 'Prodotto strano' });

// Selettore scelto dall'utente ha la precedenza
const pageSel = `<head><meta property="og:price:amount" content="10.00"></head><body><div class="x"><b>Prezzo vero:</b> <span class="mine">13,37 €</span></div></body>`;
check('custom selector', run(pageSel, 'https://y.it/p', 'div.x > span.mine'), { price: '13,37 €', source: 'selector' });
check('custom selector missing', run(pageSel, 'https://y.it/p', 'div.nope'), { price: '10.00', selectorMissing: true });

// Picker: simula il tocco su "99" dentro il prezzo Amazon e riusa il selettore
(function pickerTest() {
  const html = `<body><div id="main"><div class="pbox"><span class="a-price big"><span aria-hidden="true"><span class="a-price-whole">49<span class="a-price-decimal">,</span></span><span class="a-price-fraction">99</span><span class="a-price-symbol">€</span></span></span></div><div class="pbox"><span class="a-price big"><span aria-hidden="true"><span class="a-price-whole">5,</span><span class="a-price-fraction">00</span><span class="a-price-symbol">€</span></span></span></div></div></body>`;
  const dom = new JSDOM(html, { url: 'https://foo.it/x', runScripts: 'outside-only' });
  let picked = null;
  dom.window.AndroidPicker = { onPicked: (s, t) => { picked = { s, t }; } };
  const r = dom.window.eval(pickerSrc);
  const target = dom.window.document.querySelectorAll('.a-price-fraction')[0];
  target.dispatchEvent(new dom.window.MouseEvent('click', { bubbles: true, cancelable: true }));
  if (!picked) { fails++; console.log('FAIL picker: nessuna selezione'); return; }
  const n = dom.window.document.querySelectorAll(picked.s).length;
  const again = JSON.parse(dom.window.eval(extractSrc.replace('__SELECTOR__', JSON.stringify(picked.s))));
  const ok = r === 'ok' && n === 1 && again.price === '49,99€';
  if (!ok) fails++;
  console.log(ok ? 'ok  ' : 'FAIL', 'picker', picked.s, '| testo:', picked.t, '| match:', n, '| prezzo:', again.price);
  dom.window.__tpPickerStop();

  // tocco sul secondo prezzo: deve seguire 5,00 e non 49,99
  const dom2 = new JSDOM(html, { url: 'https://foo.it/x', runScripts: 'outside-only' });
  let p2 = null;
  dom2.window.AndroidPicker = { onPicked: (s, t) => { p2 = { s, t }; } };
  dom2.window.eval(pickerSrc);
  dom2.window.document.querySelectorAll('.a-price-whole')[1].dispatchEvent(new dom2.window.MouseEvent('click', { bubbles: true, cancelable: true }));
  const again2 = JSON.parse(dom2.window.eval(extractSrc.replace('__SELECTOR__', JSON.stringify(p2.s))));
  const ok2 = dom2.window.document.querySelectorAll(p2.s).length === 1 && again2.price === '5,00€';
  if (!ok2) fails++;
  console.log(ok2 ? 'ok  ' : 'FAIL', 'picker secondo prezzo', p2.s, '| prezzo:', again2.price);
})();

console.log(fails ? `\n${fails} FALLITI` : '\nTutti i test passati');
process.exit(fails ? 1 : 0);
