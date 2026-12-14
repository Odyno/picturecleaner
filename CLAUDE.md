# CLAUDE.md — PictureCleaner

Applicazione Android che trova immagini generate nelle cartelle dei messenger
(biglietti «Buongiorno», immagini generate dall'AI, meme), le sposta in quarantena
per la revisione e le elimina in blocco. Anche foto e documenti reali possono essere
selezionati per errore: controllare la quarantena prima dell'eliminazione.

## Come funziona

- Sorgenti (`files/Sources.kt`): nelle cartelle `Android/media/com.whatsapp/.../Media`
  e `Android/media/com.whatsapp.w4b/.../Media` (WhatsApp Business), nelle sezioni
  `Images`, `Video`, `Animated Gifs`; inoltre in
  `Pictures|Movies/Viber`, `Pictures|Movies/Telegram`, `Pictures/ChatGPT`.
  `DCIM/Camera` e le cartelle degli screenshot non sono sorgenti automatiche.
  Gli screenshot nelle cartelle scansionate possono comunque essere candidati.
- `Private` (contenuti delle chat bloccate) e `Sent` (contenuti inviati dal
  proprietario) in qualsiasi sezione `WhatsApp <...>` sono esclusi per impostazione
  predefinita (`Sources.isExcluded`). Ogni cartella ha il proprio interruttore
  (`SourceScope`, chiavi `includePrivate` / `includeSent` nelle preferenze `settings`).
  Disattivando l'interruttore, `purgeExcluded` riporta al posto originale i file
  della cartella presenti in quarantena ed elimina il record, l'etichetta e la cache
  delle miniature; lo stesso avviene all'avvio.
- Le chat chiuse accessibili sono disponibili solo in WhatsApp e WhatsApp Business
  (`Private`). Le chat segrete di Telegram, le chat nascoste di Viber e Signal
  conservano i contenuti nella memoria interna dell'applicazione e, senza root, non
  sono accessibili. Un nuovo messenger con una cartella di questo tipo va aggiunto a
  `Sources.lockedChatFolders`. L'interruttore delle chat bloccate viene mostrato solo
  se contengono contenuti (`Sources.hasLockedChatMedia`, controllato a ogni
  `onResume`) oppure se è già attivato.
- I file in `Private` non vanno nella quarantena comune, ma in
  `Pictures/.PictureCleanerPrivate` con un file `.nomedia`; MediaScanner non viene
  eseguito né per questi file né per il loro percorso originale
  (`Quarantine.rescan`), in modo che una chat bloccata non appaia nella Galleria.
  `Sent` viene spostato nella quarantena normale.
- Classificatore: PE-Core-T-16-384. L'embedding di ogni immagine viene salvato in
  `images.embedding` (512 float, little-endian). L'avvio usa una classificazione
  zero-shot basata su tre gruppi di prompt (photo / generated / document): punteggio =
  probabilità di `generated`, più `document` se è attiva l'opzione «anche schermate,
  volantini, menu e documenti sono spazzatura».
- Addestramento sul telefono (`Ranker`, `LogisticRegression`): «Elimina» scrive
  l'etichetta junk, mentre «Ripristina» scrive keep nella tabella `labels`;
  l'etichetta sopravvive all'eliminazione del file. Dopo ogni decisione la
  regressione viene riaddestrata e tutti i punteggi vengono ricalcolati dagli
  embedding salvati, senza eseguire nuovamente CLIP. Il peso del modello personale
  è n/(n+100), dove n conta solo le decisioni esplicite dell'utente; il modello
  viene attivato a partire da 10 decisioni dell'utente per ciascuna classe.
  Una decisione «Ripristina» senza embedding viene appresa solo dopo un controllo
  riuscito; l'eliminazione senza embedding rimane bloccata.
- Esempi da «mantenere» presi da `DCIM/Camera` (`Sources.referenceFolder`): durante
  il controllo, fino a 300 foto casuali della fotocamera ricevono l'etichetta keep.
  Questi esempi erano stati introdotti con il modello precedente per ridurre i
  falsi positivi; il loro effetto con PE-Core-T non è stato misurato su foto
  personali. Le foto della fotocamera non sono candidate nelle scansioni
  automatiche, ma possono essere condivise esplicitamente con l'app.
- Video: embedding = media degli embedding normalizzati di tre fotogrammi
  (10/50/90% della durata, `MediaMetadataRetriever`). Video e immagini usano lo
  stesso modello, la stessa quarantena e le stesse etichette. L'anteprima nella
  griglia usa `coil-video`; la visualizzazione usa `VideoView`.
- L'embedding viene calcolato prima dell'eliminazione (`withEmbeddings`): dopo aver
  eliminato il file non è più possibile ottenere l'etichetta.
- «Condividi → Sposta nel cestino (Pulizia immagini)» dalla Galleria
  (`ShareActivity`): il file indicato da `MediaStore.DATA` viene spostato in
  quarantena e riceve subito l'etichetta junk. Le cartelle escluse non vengono
  accettate. L'addestramento e il ricalcolo sono condivisi con la schermata
  principale tramite `classify/Scoring` (una sola istanza per processo, protetta da
  lock).
- Soglia predefinita provvisoria: 0.8 (chiave `threshold_v2`); la precedente
  valutazione pubblica era limitata, dataset e risultati non sono inclusi e la
  parità sul materiale personale non è dimostrata.
- La quarantena è uno spostamento fisico in `Pictures/PictureCleaner`, visibile nella
  Galleria come album. Il percorso originale è salvato in Room. «Ripristina» riporta
  il file al percorso originale e lo contrassegna come `KEPT`; tali file non vengono
  più toccati dalle scansioni successive.
- Durante la sincronizzazione, se una voce in quarantena non ha né il file corrente
  né quello originale, la voce viene rimossa anche se lo storage è solo
  temporaneamente indisponibile; il suo stato di revisione non è più recuperabile
  tramite quella voce.
- L'eliminazione è definitiva (`File.delete` + MediaScanner), senza usare il cestino
  Samsung.
- È necessaria l'autorizzazione `MANAGE_EXTERNAL_STORAGE`: senza di essa non è
  possibile spostare file in `Android/media`. L'applicazione è personale e non viene
  pubblicata nel Play Store.

## Lingue

Le stringhe si trovano solo nelle risorse: `values` (inglese e lingua di fallback),
`values-it`, `values-ru` e `values-de`. Ogni nuova stringa va aggiunta a tutti e
quattro i file; non inserire testo direttamente nel codice Kotlin. Le dimensioni dei
file usano `Formatter.formatShortFileSize`, mentre le unità sono localizzate dal
sistema.

## Licenze

Il repository è pubblico. Il codice usa la licenza MIT (`LICENSE`). I pesi in
`assets/` derivano dal modello Meta PE-Core-T e sono coperti da Apache 2.0
(`LICENSE-MODEL` e `assets/NOTICE-MODEL`). Quando il modello viene sostituito o
riesportato, aggiornare la sezione License in `README.md` e le relative licenze.
Non includere percorsi o dati personali nei commit.

## Modello

`app/src/main/assets/clip_visual.onnx` e `clip_text.json` sono salvati in git,
quindi la compilazione dell'APK non richiede torch. I prompt originali sono in
`calibration/prompts.json`. `calibration/export.py` esporta e verifica la coppia
con il checkpoint PE-Core-T fissato; le istruzioni Docker sono in `README.md`.
Non sovrascrive gli asset dell'app. Dopo modifiche a modello o prompt, verificare
insieme entrambi gli asset e la compatibilità delle classificazioni. `ClipScorer`
usa la scala del modello e softmax su tutti i prompt. Input: RGB 384×384,
ridimensionamento per deformazione e normalizzazione con media e deviazione
standard 0.5.

`calibration/data` e `out` contengono immagini personali del telefono e non vengono
inclusi in git.

## Compilazione e installazione

```bash
export JAVA_HOME=<percorso-jdk-17>
./gradlew testDebugUnitTest assembleDebug
```

In WSL l'USB non è disponibile, quindi l'installazione avviene tramite `adb.exe` di
Windows:

```bash
ADBW=/mnt/c/path/to/platform-tools/adb.exe
cp app/build/outputs/apk/debug/app-debug.apk /mnt/c/Temp/picturecleaner-debug.apk
"$ADBW" install -r 'C:\Temp\picturecleaner-debug.apk'
"$ADBW" shell appops set de.drepp.picturecleaner MANAGE_EXTERNAL_STORAGE allow
```

In un ciclo `while read`, richiamare `adb.exe` con `</dev/null`; altrimenti consumerà
lo stdin.
