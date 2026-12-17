# Tracker Prezzi

App Android personale per seguire il prezzo di qualsiasi prodotto, su qualsiasi negozio online.
Niente account, niente server: tutto resta sul telefono.

## Come si usa

1. Apri un negozio dalla home (Amazon.it, Subito, RedGaming o qualsiasi altro sito), oppure **condividi** un link verso l'app da Amazon, Chrome, Subito…
2. Sulla pagina del prodotto premi **Segui prezzo**.
3. Se il prezzo rilevato non è quello giusto, tocca **"Il prezzo è sbagliato? Toccalo sulla pagina"** e tocca la cifra: da lì in poi verrà letto sempre da quel punto.
4. Facoltativo: imposta un **prezzo obiettivo**.

L'app ricontrolla i prezzi in background (ogni 6 ore di default, modificabile) e manda una notifica quando un prezzo scende, arriva all'obiettivo o un prodotto torna disponibile.

## Come funziona la lettura del prezzo

Ogni controllo apre la pagina del prodotto in una WebView invisibile (lo stesso motore di Chrome) ed esegue `app/src/main/assets/extract.js`, che cerca il prezzo in quest'ordine:

1. l'elemento scelto toccando il prezzo, se c'è;
2. regole specifiche per Amazon e Subito;
3. dati strutturati schema.org (JSON-LD), meta tag e microdata;
4. strutture comuni di Shopify, WooCommerce, PrestaShop, Magento;
5. euristica: il prezzo più grande e più in alto nella pagina.

Alcuni siti (es. RedGaming, protetto da Cloudflare) a volte chiedono una verifica "non sono un robot". Se un controllo resta bloccato, apri il prodotto nell'app una volta: superata la verifica, i controlli successivi usano gli stessi cookie.

## Compilazione

Ogni push su `main` compila l'APK con GitHub Actions e lo pubblica nelle **Releases** del repository.
In locale: apri la cartella con Android Studio, oppure `./gradlew assembleRelease`.

L'APK è firmato con una chiave fissa (`app/tracker.keystore`) così ogni nuova versione si installa sopra la precedente senza perdere i dati.

Test dello script di estrazione: `cd tools/extract-test && npm install && npm test`.
