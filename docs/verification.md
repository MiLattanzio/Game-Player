# Verifiche tecniche

## Profili dei controlli per gioco

La versione 0.1.24 include 76 test JavaScript e i controlli Java su salvataggi e archivi. I nuovi test verificano gli eventi per lettere, numeri, tasti funzione, simboli e tastierino numerico, le combinazioni con modificatori e il rilascio dei pulsanti condivisi. Compilazione e lint Android completati senza errori.

Le prove su dispositivo verificano ereditarietà del profilo generale, isolamento tra giochi, persistenza, ripristino delle assegnazioni, modalità stick e zona morta. Con un gioco HTML5 dimostrativo sono stati verificati selezione dei tasti con Xbox in portrait e landscape, conservazione del focus, comandi touch e applicazione delle modifiche alla partita senza ricreare la WebView. Le impostazioni precedenti vengono ripristinate e il gioco dimostrativo viene rimosso dalla libreria al termine delle prove.

## Inizializzazione delle finestre dei nomi

La versione 0.1.23 corregge l'inizializzazione del colore in `MPP_MessageEX` per MV. I test sintetici riproducono il campionamento della palette prima dell'assegnazione del colore, verificano i colori successivi, gli argomenti e il valore restituito dal costruttore, gli override tardivi e l'installazione ripetuta. Plugin disattivati, altri motori ed errori indipendenti restano invariati. I test JavaScript sono 73, oltre ai controlli Java su archivi e salvataggi.

Sul dispositivo è stata verificata la ricostruzione delle finestre dopo l'errore e la ripresa della scena con un colore del nome personalizzato. I dati della sessione e le schermate diagnostiche sono temporanei e non fanno parte del repository.

## Localizzazione

La versione 0.1.22 include 69 test JavaScript e i controlli Java su archivi e salvataggi. I controlli delle traduzioni verificano chiavi, parametri, quantità, lingua alternativa e conservazione letterale dei nomi forniti dai giochi. Compilazione locale e lint Android completati senza errori.

Sul dispositivo Android 13 è stata eseguita la modalità `localizationOnly` di `DeviceChecks` sia con lingua automatica italiana sia con la lingua dell'app impostata su inglese. Verificati risorse native, plurali, messaggi di errore, preferenze esistenti, dialoghi con controller, HTML5 con Xbox A, etichette statiche e dinamiche del save editor, categorie tradotte, scrittura e backup di salvataggi sintetici e navigazione del cheat editor. Il catalogo sintetico viene rimosso e la libreria originale ripristinata al termine. La lingua dell'app è stata riportata alla selezione automatica.

Su Android 12 la lingua segue il sistema; la selezione per la sola app è esposta ad Android 13 e successivi tramite `locales_config.xml`. I contenuti forniti dai giochi non vengono tradotti dal player.

## Controlli locali

```sh
./scripts/test.sh
./scripts/build-local.sh
./gradlew :app:assembleDebug :app:lintDebug
```

I test locali utilizzano dati sintetici e verificano:

- codec MV/MZ, Unicode, metadati JsonEx e conservazione dei campi dei plugin;
- scritture concorrenti, importazione, date, backup, ripristino e validazione dei percorsi;
- separazione fra configurazione, slot e archivi personalizzati dei plugin MV;
- risoluzione dei nomi tramite il gestore globale, chiamate annidate e ripristino dei descrittori anche in caso di errore;
- moduli desktop supportati, percorsi POSIX, Unicode, letture binarie, callback, errori e rifiuto dei percorsi esterni;
- gestione degli input e ripresa dalla pausa, con pianificazione distinta per MV e MZ;
- caricamento delle animazioni su richiesta e selezione del percorso audio;
- ripristino degli sprite animati senza precaricamento massivo, fotogrammi in attesa, visibilità e conservazione dei controller salvati;
- precaricamenti da avvio ed eventi accodati dal motore, senza prenotazioni permanenti delle immagini;
- icone di stato oltre il limite GPU, trasparenza e conservazione dei pixel;
- adattamento delle texture grandi, ripristino delle sorgenti e ricreazione del renderer;
- atlanti MZ/PIXI 5 oltre il limite GPU, memoria dei caricamenti, coordinate, sorgenti ImageBitmap e alpha premoltiplicato;
- campionamento dei colori con immagini pronte e coordinate valide.
- palette dei messaggi con parametri rinominati, indici non finiti, colori espliciti, ripristino dei metodi e plugin caricati tardivamente;
- attivazione tardiva delle barre HP e dei rinforzi, inizializzazione dei vecchi salvataggi e conservazione dei dati esistenti;
- nomi degli archivi con codifiche errate, conversioni reversibili e rifiuto delle sostituzioni di caratteri.

## Controlli Android

```sh
./scripts/build-device-checks.sh
adb install -r build/local/GamePlayer-debug.apk
adb install -r build/device-checks/checks.apk
adb shell am instrument -w it.gameplayer.tests/it.gameplayer.DeviceChecks
```

La suite Android usa una libreria disponibile sul dispositivo e un provider SAF sintetico. Verifica scansione ricorsiva, arresto alla radice del gioco, deduplicazione, metadati, ordinamenti, date, menu, controller, rotazione, salvataggi e avvio dei motori. `fixtures/web-game` contiene soltanto pagine di prova create per il progetto.

Le modalità opzionali si selezionano con `-e nome true`:

| Modalità | Copertura |
| --- | --- |
| `menuOnly` | Libreria, ordinamento, layout e navigazione |
| `desktopOnly` | Opzione globale con Xbox, caricamento prima dei plugin, lettura SAF, salvataggi isolati, backup e disattivazione |
| `archiveNamesOnly` | Nomi ZIP, cartelle annidate, precedenza, ambiguità e lettura delle risorse |
| `scan` | Scansione di radici sovrapposte |
| `audioCheck` | Formati alternativi, MIME, intervalli di byte e riproduzione |
| `startupOnly` | Segnalazione di script mancanti prima dell'avvio |
| `focusCheck` | Focus, rotazione e ritorno dal menu |
| `pauseCheck` | Pausa/ripresa e navigazione del titolo |
| `pluginMenuOnly` | Catalogo e configurazione delle dipendenze di localizzazione |
| `pluginRulesOnly` | Regole sintetiche, nomi canonici, maiuscole/minuscole, ambiguità e cicli |
| `pluginCheck` | Avvio con localizzazione e conservazione dei parametri |
| `iconCheck` | Atlante delle icone oltre il limite della GPU |
| `textureCheck` | Texture grandi e geometria delle animazioni |
| `soundCheck` | Separazione dell'archivio musicale dalla configurazione |

Le verifiche specializzate richiedono un gioco compatibile, scelto al momento tramite l'argomento `gameId`. La modalità `pluginCheck` accetta facoltativamente `locale` e `localizationKey`; nessuna chiave di dialogo di un gioco reale è incorporata nei test. I controlli dell'editor usano un file temporaneo eliminato al termine.

### Tastiera nel cheat editor

Con una partita avviata, apri il cheat editor e tocca un campo numerico anche nelle righe in fondo all'elenco. In portrait e landscape, verifica che il pannello termini sopra la tastiera e che il campo selezionato e il relativo pulsante **Applica** siano visibili. Ripeti con il campo di ricerca e con la navigazione tramite controller. Chiudi e riapri la tastiera e il pannello: l'area di gioco deve recuperare l'altezza originale, senza applicare modifiche ai valori per il solo cambio di focus o orientamento.

## Dati diagnostici

La documentazione contiene soltanto descrizioni tecniche generiche. Titoli, identificativi, percorsi, dialoghi, elenchi della libreria, profili personali, salvataggi, schermate e rapporti ricavati da giochi reali non fanno parte del repository.

La suite non esporta automaticamente schermate e non include testo della pagina o messaggi delle eccezioni esterne nei rapporti. Le directory di build e diagnostica e i formati di salvataggio sono esclusi da Git.

## Limiti

I controlli verificano i comportamenti indicati, non l'intero svolgimento dei giochi o tutti i plugin possibili. Le prove su un dispositivo non certificano ogni versione Android, WebView o GPU. Moduli nativi NW.js/Node.js e risorse remote non sono supportati.

## Avvio, importazione singola e temi

`adb shell am instrument -w -e libraryExperienceOnly true it.gameplayer.tests/it.gameplayer.DeviceChecks`

Il controllo usa il provider SAF sintetico: EXE con `www`, indice nella cartella principale, selezione HTML diretta, cartelle ambigue, permesso su una cartella diversa, annullamento e identità stabile attraverso radici diverse. Verifica che la reimportazione mantenga una sola scheda e conservi preferiti, nome e date. Prova il tutorial soltanto al primo avvio, avanzamento Xbox e rotazione; poi i pulsanti centrali e i quattro temi in entrambi gli orientamenti, compreso l’apertura dei selettori tramite controller. Libreria e preferenze personali vengono preservate. `-e screenshots true` salva nel cache del dispositivo soltanto le schermate sintetiche della libreria vuota.
