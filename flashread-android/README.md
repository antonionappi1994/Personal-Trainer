# FlashRead — lettore rapido per Android

App Android per leggere ebook **EPUB**, **PDF** e file **TXT** una parola alla volta
(tecnica RSVP), alla velocità che scegli tu.

## Funzioni

- **Una parola alla volta**, con la lettera su cui fissare lo sguardo evidenziata in rosso e
  sempre nella stessa posizione, così l'occhio non deve muoversi.
- **Velocità regolabile** da 100 a 1000 parole al minuto (slider e pulsanti −/+ a passi di 25).
- **Pause intelligenti**: un po' più lunghe su virgole, fine frase e fine paragrafo, e sulle parole lunghe.
- **Avvio graduale**: le prime parole dopo l'avvio sono più lente.
- **In pausa** compare il testo intorno alla parola corrente: tocca una parola per saltarci.
- Frase precedente/successiva, barra di avanzamento con tempo rimanente.
- **Indice**: capitoli per gli EPUB, pagine per i PDF.
- **Libreria** con l'avanzamento di ogni libro; la posizione viene salvata in automatico.
- Tema chiaro/scuro/di sistema, dimensione del testo regolabile, schermo sempre acceso durante la lettura.
- Apertura diretta da file manager ("Apri con…") o con "Condividi".

Il testo viene estratto una volta sola all'importazione e salvato nella memoria dell'app.
I PDF scansionati (solo immagini, senza testo selezionabile) non sono supportati.

## Compilazione

Servono JDK 17+ e l'Android SDK (piattaforma 35).

```bash
cd flashread-android
echo "sdk.dir=/percorso/android-sdk" > local.properties
./gradlew assembleRelease     # APK in app/build/outputs/apk/release/
./gradlew testDebugUnitTest   # test (parser, temporizzazione, interfaccia con Robolectric)
```

L'APK release è firmato con la chiave di debug della macchina che lo compila, così si può
installare direttamente. Un APK compilato su un'altra macchina ha una firma diversa: per
installarlo sopra una versione precedente bisogna prima disinstallare quella.

## Struttura

- `parser/` — estrazione del testo: `EpubParser` (jsoup), `PdfParser` (PdfBox-Android), `TxtParser`
- `reader/` — suddivisione in parole (`Tokenizer`), regole di temporizzazione (`Rsvp`), `ReaderViewModel`
- `data/` — libreria e impostazioni (`BookRepository`), importazione dei file (`BookImporter`)
- `ui/` — schermate Compose: libreria e lettore
