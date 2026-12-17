// Apre pagine reali (urls.txt) in Chrome con l'identita' di una WebView Android
// ed esegue extract.js come fa l'app. Serve a vedere come va sui siti veri.
const fs = require('fs');
const path = require('path');
const puppeteer = require('puppeteer-core');

const assets = process.argv[2];
const src = fs.readFileSync(path.join(assets, 'extract.js'), 'utf8');
const idx = src.lastIndexOf('__SELECTOR__');
const script = src.slice(0, idx) + 'null' + src.slice(idx + '__SELECTOR__'.length);
const urls = fs.readFileSync(path.join(__dirname, 'urls.txt'), 'utf8')
  .split('\n').map(s => s.trim()).filter(s => s && !s.startsWith('#'));

const UA = 'Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/AP2A.240805.005; wv) AppleWebKit/537.36 ' +
  '(KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.135 Mobile Safari/537.36';

(async () => {
  const browser = await puppeteer.launch({
    executablePath: process.env.CHROME_PATH || '/usr/bin/google-chrome',
    headless: true,
    args: ['--no-sandbox', '--lang=it-IT'],
  });
  let found = 0;
  for (const url of urls) {
    const page = await browser.newPage();
    await page.setUserAgent(UA);
    await page.setViewport({ width: 412, height: 915, isMobile: true, hasTouch: true, deviceScaleFactor: 2.6 });
    await page.setExtraHTTPHeaders({ 'Accept-Language': 'it-IT,it;q=0.9,en;q=0.5' });
    let out = {};
    try {
      await page.goto(url, { waitUntil: 'domcontentloaded', timeout: 45000 });
      for (const wait of [1500, 2000, 3000, 4000, 5000]) {
        await new Promise(r => setTimeout(r, wait));
        out = JSON.parse(await page.evaluate(script));
        out.pageTitle = await page.title();
        out.snippet = await page.evaluate(() => (document.body ? document.body.innerText : '').replace(/\s+/g, ' ').slice(0, 160));
        if (out.price) break;
      }
    } catch (e) {
      out = { error: String((e && e.message) || e).slice(0, 200) };
    }
    if (out.price) found++;
    const verdict = out.price ? 'PREZZO' : out.blocked ? 'BLOCCATO (verifica anti-bot)' : out.error ? 'ERRORE' : 'NON TROVATO';
    console.log(`\n[${verdict}] ${url}`);
    console.log(`  prezzo: ${out.price || '-'}  fonte: ${out.source || '-'}  valuta: ${out.currency || '-'}  disponibile: ${out.available}`);
    console.log(`  titolo: ${(out.title || '').slice(0, 90)}`);
    if (!out.price) console.log(`  <title>: ${out.pageTitle || '-'}\n  testo: ${out.snippet || '-'}`);
    if (out.error) console.log(`  errore: ${out.error}`);
    await page.close();
  }
  await browser.close();
  console.log(`\nPrezzo trovato su ${found} pagine su ${urls.length}`);
})();
