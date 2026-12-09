# Pubblicare Lampo su Google Play — guida passo passo

Tutto il materiale è in questa cartella (`lampo-android/store/`):

| Cosa | File |
|---|---|
| App da caricare (Play) | `app-release.aab` (inviato a parte; si rigenera con `./gradlew bundleRelease`) |
| APK per provarla sul telefono | `app-release.apk` (inviato a parte; `./gradlew assembleRelease`) |
| Icona 512×512 | `icon-512.png` |
| Feature graphic 1024×500 | `it/feature-graphic.png`, `en/feature-graphic.png` |
| Screenshot telefono (7, 1080×1920) | `it/screenshots/`, `en/screenshots/` |
| Video dimostrativo (21 s) | `it/lampo-demo-it.mp4`, `en/lampo-demo-en.mp4` |
| Testi della scheda | `it/scheda-store.md`, `en/store-listing.md` |
| Informativa sulla privacy | `privacy-policy.html` / `privacy-policy.md` |

Dati fissi dell'app:

- **ID applicazione:** `app.lampo.reader` (non si potrà più cambiare)
- **Versione:** 1.1.0 (versionCode 2) — a ogni aggiornamento aumenta `versionCode` in `app/build.gradle.kts`
- **Prodotto in-app:** `lampo_pro` (acquisto unico, *non* abbonamento)
- **Lingue:** inglese (predefinita) e italiano

---

## 0. Prima di tutto: la chiave di caricamento

Il file `keystore/lampo-upload.jks` e le password in `keystore.properties` firmano ogni versione che carichi. **Non sono nel repository** (sono esclusi da git) e ti sono stati inviati a parte.

1. Salvali in due posti sicuri (es. gestore di password + chiavetta). Senza di essi non puoi pubblicare aggiornamenti finché Google non ti assegna una nuova chiave (si può fare dal Play Console, ma richiede giorni).
2. Per ricompilare: metti `keystore.properties` nella cartella `lampo-android/` e la cartella `keystore/` accanto, poi `./gradlew bundleRelease`.

Certificato di caricamento — impronta SHA-256:
`12:17:96:80:FA:3E:08:11:48:F3:79:0B:4F:9D:B3:3D:1D:80:0D:22:B3:FB:8D:E8:AF:E7:1C:A6:D7:1C:FD:8F`

## 1. Pubblica l'informativa sulla privacy

Google chiede un indirizzo web pubblico. La via più semplice, già pronta:

- Il file `store/privacy-policy.md` è nel repository GitHub (pubblico). Una volta unito il branch nel ramo principale, l'indirizzo sarà
  `https://github.com/antonionappi1994/Personal-Trainer/blob/main/lampo-android/store/privacy-policy.md`.
  Finché resta sul branch di lavoro, usa
  `https://github.com/antonionappi1994/Personal-Trainer/blob/ccr-8c22e058-wn6c4z/lampo-android/store/privacy-policy.md`.
- In alternativa (più elegante): attiva GitHub Pages o carica `privacy-policy.html` su qualsiasi hosting.

L'informativa rimanda all'indirizzo email di contatto che indicherai nella scheda Play: nessun dato personale è scritto nei file.

## 2. Crea l'app nel Play Console

Play Console → **Crea app**:
- Nome: `Lampo: lettura veloce` · Lingua predefinita: **Italiano** (o Inglese, se punti al mercato internazionale)
- Tipo: **App** · Gratuita o a pagamento: **Gratuita** (gli acquisti in-app sono permessi)
- Accetta le dichiarazioni.

## 3. Test chiuso obbligatorio (account personali)

Per gli account sviluppatore **personali creati dopo il 13 novembre 2023**, Google richiede, prima della produzione, un **test chiuso con almeno 12 tester che restino iscritti per 14 giorni consecutivi**.

1. Test → **Test chiuso** → crea un canale (es. "Alpha").
2. Crea una lista di tester (email Google di amici/familiari, almeno 12, meglio 15–20 per sicurezza).
3. Carica `app-release.aab`, scrivi le note di rilascio (testo in `scheda-store.md`), invia alla revisione.
4. Manda ai tester il link di partecipazione; devono **accettare l'invito e installare** l'app, e restare iscritti 14 giorni.
5. Passati i 14 giorni: Panoramica pubblicazione → **Richiedi accesso alla produzione** (rispondi alle domande sul test).

Se il tuo account è aziendale o è stato creato prima di quella data, puoi andare direttamente in produzione.

## 4. Firma dell'app

Alla prima pubblicazione accetta **Firma dell'app di Google Play** (consigliato e obbligatorio per gli AAB). Google conserva la chiave di firma; tu usi la tua chiave di caricamento (punto 0).

## 5. Crea il prodotto Lampo Pro

Si può fare solo **dopo aver caricato un AAB** (anche nel test chiuso).

Monetizza → Prodotti → **Prodotti in-app** → Crea prodotto:
- **ID prodotto:** `lampo_pro` (esattamente così: l'app cerca questo ID)
- Nome: `Lampo Pro` · Descrizione: `Libreria illimitata, fino a 1200 ppm, allenamento, OCR, temi e backup. Acquisto unico.`
- Prezzo consigliato: **3,99 €** (Google converte negli altri paesi)
- **Attiva** il prodotto.

Per provarlo senza pagare: Impostazioni → **Test delle licenze** → aggiungi la tua email: gli acquisti saranno di prova. I tester del canale chiuso possono provarlo allo stesso modo.

## 6. Scheda dello Store

Crescita → Presenza nello store → **Scheda principale**:
- Nome, descrizione breve e completa: copia da `it/scheda-store.md` (aggiungi la traduzione inglese con *Gestisci traduzioni* → Inglese (Stati Uniti), testi in `en/store-listing.md`, e le immagini della cartella `en/`).
- Icona: `icon-512.png` · Feature graphic: `it/feature-graphic.png`
- Screenshot telefono: i 7 file di `it/screenshots/` nell'ordine numerato.
- **Video:** Google accetta solo un link YouTube. Carica `it/lampo-demo-it.mp4` su YouTube (anche "Non in elenco") e incolla il link.
- Categoria: **Libri e consultazione**. Email di contatto: la tua email di sviluppatore.

## 7. Contenuti dell'app (Criteri → Contenuti dell'app)

**Informativa sulla privacy:** l'URL del punto 1.

**Accesso all'app:** "Tutte le funzionalità sono disponibili senza accesso" (non ci sono account; le funzioni Pro richiedono solo l'acquisto).

**Annunci:** No, l'app non contiene annunci.

**Classificazione dei contenuti (IARC):** categoria *Riferimento, notizie o istruzione*. Rispondi **No** a violenza, contenuti sessuali, linguaggio, sostanze, gioco d'azzardo; **No** a interazione tra utenti e condivisione della posizione; acquisti digitali: **Sì**. Nota: l'app mostra il testo di file e link scelti dall'utente, ma non è un browser e non contiene contenuti propri.

**Pubblico di destinazione:** seleziona **13–15, 16–17, 18+** (non scegliere fasce sotto i 13 anni, per non rientrare nel programma Famiglie). L'app non è progettata per bambini.

**App di notizie:** No. **App per la salute / governative / finanziarie:** No.

**Sicurezza dei dati** (risposte consigliate, coerenti con l'informativa):
- *L'app raccoglie o condivide dati utente?* **Sì** — solo per via delle librerie Google incluse:
  - **Informazioni e prestazioni dell'app → Diagnostica**: raccolti, non condivisi, scopo *Analisi*, raccolta obbligatoria (ML Kit invia a Google metriche anonime di utilizzo e prestazioni).
  - **ID dispositivo o altri ID**: raccolti, non condivisi, scopo *Analisi* (identificativi tecnici usati da ML Kit).
  - **Informazioni finanziarie → Cronologia acquisti**: raccolti, non condivisi, scopo *Funzionalità dell'app* (verifica dell'acquisto Pro tramite Google Play).
- *Dati criptati in transito?* **Sì**.
- *Gli utenti possono chiedere la cancellazione dei dati?* L'app non ha account: rispondi che i dati restano sul dispositivo e si cancellano eliminando i libri o disinstallando l'app.
- I libri, il testo, le statistiche e i segnalibri **non** vanno dichiarati: non lasciano mai il dispositivo.

> Verifica le voci di ML Kit sulla pagina ufficiale di Google "ML Kit — Data disclosure" prima di inviare: Google aggiorna periodicamente l'elenco.

**Autorizzazioni:** l'app usa solo Internet (per scaricare gli articoli dai link) e la fatturazione di Google Play. Non chiede accesso a file, foto, posizione o contatti: i libri si aprono con il selettore di sistema.

## 8. Paesi e pubblicazione

Produzione → **Paesi/regioni**: scegli dove distribuire (vedi la nota sui brevetti più sotto per gli Stati Uniti). Crea la release di produzione con lo stesso AAB e inviala alla revisione (di solito 1–7 giorni).

## 9. Aggiornamenti futuri

1. Aumenta `versionCode` (e `versionName`) in `app/build.gradle.kts`.
2. `./gradlew testDebugUnitTest bundleRelease`
3. Carica il nuovo `app/build/outputs/bundle/release/app-release.aab`.
4. Per rigenerare screenshot e video dopo modifiche grafiche:
   `./gradlew testDebugUnitTest -Pstore --tests 'app.lampo.store.*' && python3 store/tools/make_store_assets.py && store/tools/make_video.sh`

---

## Note importanti

**Brevetti sulla lettura RSVP.** La tecnica di mostrare una parola alla volta (RSVP) esiste dagli anni '70 ed è usata da molte app. Spritz Technology ha però depositato negli Stati Uniti brevetti su specifiche modalità di visualizzazione con il punto di fissazione (es. US 8,903,174, da verificare). Non è un parere legale: prima di distribuire negli **Stati Uniti** conviene una verifica con un consulente brevettuale; puoi iniziare dall'Italia e dall'Unione Europea. Non usare il marchio "Spritz" nei testi.

**DRM.** Lampo non rimuove protezioni: i libri con DRM mostrano un messaggio chiaro. Non promettere nella scheda la compatibilità con libri acquistati su Kindle o altri negozi con DRM.

**Dimensione.** L'AAB pesa circa 30 MB perché include il riconoscimento del testo (OCR) sul dispositivo per tutte le architetture; Google Play consegna a ogni telefono solo la parte che gli serve.

**Prova su un telefono.** Prima del test chiuso, installa `app-release.apk` sul tuo Android (consenti l'installazione da origini sconosciute). L'acquisto Pro funziona solo con l'app scaricata da Google Play (anche dal test chiuso).
