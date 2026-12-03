# Lampo — lettura veloce per Android

Lampo mostra ebook, PDF e articoli **una parola alla volta** (RSVP), con la lettera di
fissazione sempre nello stesso punto, alla velocità che scegli.

ID applicazione: `app.lampo.reader` · minSdk 26 · targetSdk 36 · lingue: inglese e italiano.

## Funzioni

- **Lettura lampo** da 100 a 1200 ppm, 1–3 parole per lampo, pause sulla punteggiatura,
  partenza dolce, gesti (tocco, scorrimento) e tasti del volume.
- **Vista pagina** sulla stessa posizione, con "Lampo da qui".
- **Formati:** EPUB (copertine, rilevamento DRM), PDF (indice dal sommario, rimozione di
  intestazioni e numeri di pagina, OCR sul dispositivo per i PDF scansionati), MOBI/AZW3,
  FB2, DOCX, TXT, HTML; **articoli web** da link condiviso; testo condiviso o selezionato.
- **Libreria** con copertine generate, ricerca, ordinamento, "Continua a leggere";
  segnalibri, indice e ricerca nel libro.
- **Progressi:** obiettivo giornaliero, serie di giorni, statistiche, test di velocità e
  comprensione, modalità allenamento.
- **Accessibilità:** temi Carta/Seppia/Notte/Abisso, Literata, Atkinson Hyperlegible,
  OpenDyslexic, TalkBack, layout per tablet.
- **Lampo Pro** (acquisto unico `lampo_pro` con Google Play Billing): libreria illimitata,
  fino a 1200 ppm, gruppi di parole, allenamento, OCR, temi e caratteri extra, statistiche
  complete, backup. La versione gratuita: 3 libri, 500 ppm.
- Sezioni nell'app: informativa sulla privacy, licenze open source, introduzione,
  backup/ripristino, lingua dell'app.

## Compilazione

Servono JDK 17+ e l'Android SDK (piattaforma 36).

```bash
cd lampo-android
echo "sdk.dir=/percorso/android-sdk" > local.properties
./gradlew testDebugUnitTest          # test (Robolectric, anche dell'interfaccia)
./gradlew bundleRelease              # AAB per Google Play
./gradlew assembleRelease            # APK
```

La release viene firmata con la chiave indicata in `keystore.properties` (non versionato:
`storeFile`, `storePassword`, `keyAlias`, `keyPassword`); senza quel file usa la chiave di debug.

## Materiale per lo store

In `store/`: screenshot, feature graphic, icona, video, testi della scheda (IT/EN),
informativa sulla privacy e la guida **[PUBBLICAZIONE.md](store/PUBBLICAZIONE.md)**.
Si rigenerano dall'app vera con:

```bash
./gradlew testDebugUnitTest -Pstore --tests 'app.lampo.store.*'
python3 store/tools/make_store_assets.py && store/tools/make_video.sh
```
