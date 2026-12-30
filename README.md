# GamePlayer

Player Android per RPG Maker MV, RPG Maker MZ e giochi HTML5 locali. Android 12 o successivo, WebView di sistema, interfaccia italiana e inglese e funzionamento offline.

L'interfaccia segue la lingua di Android e usa l'inglese per le lingue non supportate. Da Android 13 puoi scegliere italiano o inglese per la sola app in **Impostazioni Android → App → GamePlayer → Lingua**. La traduzione comprende libreria, ordinamento, controller, plugin, cheat e salvataggi; i testi e i nomi forniti dai giochi restano originali.

## Utilizzo

1. Al primo avvio, segui o salta la guida iniziale. Nella libreria vuota premi il pulsante centrale **Scegli una cartella da scansionare**, seleziona una cartella nella memoria interna o sulla SD e scegli **Usa questa cartella**. La stessa azione resta disponibile da **+** e **⋮**.
2. La ricerca attraversa le sottocartelle fino a trovare `index.html` o `index.htm`. Quando trova il gioco, non scende ulteriormente nei suoi asset e prosegue nelle cartelle sorelle. Ricava motore, titolo, versione e icona da script, `data/System.json`, `package.json` e HTML.
3. Apri una scheda e scegli **Gioca**. **⋮ → Scansiona cartelle collegate** ripete la ricerca.
4. Durante il gioco, **Start / Menu** apre pausa, cheat, salvataggi e impostazioni. Il pulsante sullo schermo resta disponibile anche quando è collegato un controller.

**Aggiungi un singolo gioco** permette di scegliere la cartella del gioco oppure il suo EXE, `index.html` o `index.htm`. Partendo dall’EXE, l’app cerca la pagina web nella stessa cartella e nelle sottocartelle, compresa `www`; l’eseguibile Windows non viene eseguito. Se Android non ha già concesso accesso alla cartella, viene chiesto di autorizzarla per leggere anche le risorse. Se vengono trovati più giochi, un elenco permette di aggiungerne soltanto uno. Un titolo già presente viene segnalato senza duplicarlo o modificarne i dati.

**⋮ → Temi** (disponibile anche nelle preferenze) offre **Classico**, il design originale predefinito; **Aurora**, con copertine grandi e sfondo blu sfumato; **Console**, con righe ampie e dettagli ambra; **Carta**, una grafica chiara. La scelta resta memorizzata e riguarda i menu, senza cambiare la grafica dei giochi. Tutte le nuove schermate supportano touch, controller, portrait e landscape. **Guida iniziale** riapre il tutorial quando serve; dopo averlo completato o saltato non appare più automaticamente.

La stessa risorsa viene identificata dal provider di documenti e dall'ID del file, indipendentemente dalla cartella dalla quale viene raggiunta. Scansioni ripetute e radici sovrapposte aggiornano la scheda esistente. Preferiti, nomi personalizzati, data di aggiunta e ultimo avvio vengono conservati. Due copie fisiche diverse di un gioco restano separate, anche se hanno lo stesso titolo.

Per le pagine RPG Maker che dichiarano gli script del motore, la scansione verifica che gli script locali richiesti esistano. Le copie parziali vengono escluse dai nuovi risultati e segnalate nel riepilogo. Le schede già presenti rimangono in libreria: se mancano gli script, l'apertura mostra i file necessari e permette di tornare indietro, prima di importare salvataggi o eseguire il gioco. Un `index.html` conservato in una cartella di backup può non rappresentare un gioco completo.

La libreria usa schede compatte, una griglia in landscape e una barra con ricerca, ordinamento e strumenti. **Ordina** offre titolo A–Z/Z–A, data di aggiunta, ultimo avvio, ultimo salvataggio e motore. La scelta resta memorizzata. I filtri Tutti, Preferiti e Recenti si combinano con ricerca e ordinamento; Recenti mostra i giochi avviati almeno una volta.

**Ultimo salvataggio** usa la data più recente degli slot e autosave MV/MZ, nell'archivio dell'app e nella cartella `save` originale. Esclude configurazione, indice globale e backup. Le importazioni conservano la data originale; le copie importate dalle versioni precedenti vengono riallineate solo quando coincidono con il file originale e non hanno backup di modifiche. I file della SD non vengono modificati. La lettura avviene in background e viene aggiornata al ritorno nella libreria. I giochi senza date note rimangono in fondo, anche nell'ordine crescente. Per i giochi già presenti prima della versione 0.1.2 la data di aggiunta non era registrata: viene indicata come non disponibile. Per HTML5 generico vengono considerati i file JSON nell'archivio e nella cartella `save`; non è possibile dedurre universalmente l'ultimo salvataggio da localStorage o IndexedDB.

Android conserva l'autorizzazione alla cartella selezionata. Non occorre il permesso di accesso indiscriminato a tutti i file. Le cartelle riservate da Android e alcune radici non sono selezionabili: scegli una sottocartella contenente i giochi. Se la SD viene rimossa, l'app segnala il problema senza eliminare la libreria.

## Controller e touch

| Comando predefinito | Azione |
| --- | --- |
| D-pad / stick sinistro | Movimento e navigazione |
| A / B | Conferma / annulla |
| X / Y | Scatto / menu del gioco |
| LB / RB, LT / RT | Pagina precedente / successiva |
| Start o Select | Menu del player |
| Stick destro | Puntatore mouse |
| Pressione stick destro | Clic del puntatore |

Il **profilo generale**, nelle preferenze della libreria, definisce i comandi comuni. Apri **Controlli del gioco** dalle azioni della scheda oppure dal menu di pausa per personalizzare un singolo gioco. I pulsanti non personalizzati continuano a seguire il profilo generale, anche quando viene aggiornato; ogni assegnazione indica se è generale o personalizzata. Puoi riportare un solo pulsante al comando generale oppure usare **Ripristina profilo generale** per eliminare tutte le personalizzazioni del gioco. Modalità dello stick destro e zona morta hanno la stessa gestione per gioco. Le modifiche si applicano tornando alla partita, senza riavviarla.

Sono rimappabili pulsanti, trigger, D-pad e direzioni degli stick. Il selettore offre azioni RPG comuni, lettere A–Z, numeri 0–9, F1–F24, navigazione e modifica, modificatori, simboli e tastierino numerico. I simboli seguono il layout US indicato nel selettore; Shift, Ctrl, Alt e Meta possono essere tenuti premuti insieme a un altro pulsante. I tasti vengono inviati al gioco come eventi tastiera web: gli effetti dipendono dai comandi supportati dal gioco, senza attivare scorciatoie del sistema Android.

Lo stick destro può passare da puntatore a pulsanti rimappabili. I controlli touch seguono il profilo del gioco. **Ripristina mappatura Xbox** nelle preferenze generali ripristina i comandi standard, la modalità puntatore e la zona morta al 25%. La navigazione dei menu mantiene A/B standard anche quando vengono cambiati i comandi del gioco.

Apri **Personalizza pulsanti su schermo** nelle preferenze generali o nei **Controlli del gioco**. Trascina un pulsante e usa il cursore o i tasti − e + per ridimensionarlo. Tocca la griglia per spostare il pannello o scegli un pulsante dall’elenco se è coperto. Puoi ruotare l’anteprima e salvare disposizioni distinte per verticale e orizzontale. **Ripristina** agisce sul singolo pulsante o su tutto l’orientamento visualizzato. Se assegni la lettera Z ad A, in partita vedrai Z.

Con **Aggiungi pulsante** scegli un’azione di gioco o un tasto della tastiera. Con **Rimuovi pulsante** lo togli dallo schermo senza modificare il controller. Per recuperarlo scegli di nuovo lo stesso tasto oppure, per i comandi standard, usa **Mostra di nuovo** in fondo all’elenco. Il pulsante ☰ resta disponibile per aprire il menu di pausa.

Con il controller usa LB/RB per scegliere il pulsante oppure A per aprire l’elenco, aggiungere o rimuovere un comando. Spostalo con la croce direzionale o la levetta sinistra, ridimensionalo con X/Y e ruota l’anteprima con R3. Premi Start per salvare, Select per ripristinare o B per uscire.

Stick, D-pad e pulsanti funzionano anche nella libreria, nei dialoghi e negli editor. Negli editor, sinistra/destra modifica il campo numerico selezionato. Zona morta e dimensione touch sono configurabili. I controlli touch appaiono automaticamente quando non viene rilevato un controller; è possibile forzarli visibili o nasconderli. Rotazione automatica o orientamento bloccato nelle impostazioni del player.

Nella libreria: **A** apre le azioni del gioco, **B** torna indietro o rimuove il filtro, **X** cerca, **Y** ordina, **LB/RB** cambia filtro e **Start/Select** apre gli strumenti. D-pad e stick spostano la selezione fra schede e barra; la selezione resta visibile e viene conservata durante la rotazione.

## Plugin per gioco

Apri **Plugin del gioco** dalle azioni della scheda in libreria oppure dal menu di pausa. L'elenco legge `js/plugins.js` del gioco MV/MZ e mostra stato effettivo, stato originale, file mancanti e dipendenze riconosciute. **X** cerca per nome, **Y** filtra, **Start** apre gli strumenti; D-pad/stick e **A/B** navigano e confermano.

Ogni plugin può essere attivato, disattivato oppure riportato allo stato originale. L'attivazione include le dipendenze riconosciute presenti nel gioco. Sono riconosciuti i metadati `@base`, `@orderAfter`, `@orderBefore` e alcune dipendenze MV comuni. Gli strumenti consentono di verificare o riparare le dipendenze attive, attivare la localizzazione DKTools quando presente e ripristinare la configurazione originale. File assenti e dipendenze circolari vengono segnalati; non vengono scaricati plugin esterni.

I nomi delle dipendenze possono differire per maiuscole e minuscole se corrispondono a un solo plugin disponibile. Il nome esatto ha precedenza; le dipendenze obbligatorie ambigue vengono segnalate. Profili e ordine di caricamento conservano i nomi originali dei file.

Le versioni personalizzate di `LL_StandingPictureMV` con ritratti Spine configurati richiedono `PictureSpine`; i normali ritratti statici non aggiungono questa dipendenza. Quando il gioco contiene `ImageSourceDecrypter` e usa immagini cifrate, la verifica lo include fra le dipendenze di `PictureSpine` e lo carica prima delle animazioni.

**Salva** conserva le scelte soltanto per quel gioco, nell'archivio privato del player. Le scansioni e gli altri giochi non le modificano. I parametri e i file originali restano invariati. La configurazione viene applicata prima dell'esecuzione dei plugin al successivo avvio; il menu **Riavvia gioco** avvisa dei progressi non salvati prima di riavviare. Tornare dal menu plugin alla partita conserva la sessione corrente.

Il player non può ricavare automaticamente tutte le dipendenze dei plugin personalizzati né conoscere quali funzioni opzionali un autore intendesse abilitare. Per HTML5 senza un elenco RPG Maker viene indicata l'assenza del catalogo. Non viene eseguito il codice del gioco per leggere l'elenco dei plugin.

## Cheat e salvataggi

Il cheat editor modifica oro, livello, HP/MP/TP, oggetti, armi, armature, switch e variabili della partita MV/MZ in corso. I nomi provengono dal database del gioco. Le modifiche diventano persistenti quando si salva nel gioco.

**Blocca** applica il valore inserito e lo mantiene durante la partita. Puoi cambiare un valore bloccato con **Applica**. **Sblocca** elimina il blocco e lascia il valore attuale. Le variabili possono essere bloccate se contengono numeri interi, testo o valori booleani. Gli oggetti e gli array JSON restano modificabili. Il blocco del livello sospende anche i cambiamenti di esperienza. Bloccare switch o variabili della storia può impedire il completamento di un evento.

GamePlayer ricorda i blocchi separatamente per gioco. Dopo un caricamento o una nuova partita puoi scegliere **Riattiva** oppure **Non ora**. La scheda **Blocchi** mostra quanti sono attivi sul totale salvato e permette di riattivarli singolarmente o rimuoverli. Il controller usa la croce direzionale per spostarsi, **A** per confermare e **B** per uscire.

Il save editor è basato sui formati del progetto RPG Save Editor. Supporta MV LZ-String Base64, MZ zlib con stringa binaria UTF-8 e JSON. Comprende party, bonus statistiche, inventario, switch, variabili e campi avanzati con ricerca e paginazione. Conserva metadati JsonEx, riferimenti e campi sconosciuti dei plugin. Non converte le strutture del salvataggio in classi del runtime.

- I salvataggi MV/MZ sono separati per gioco nell'archivio privato dell'app.
- In MV vengono rispettati anche i nomi dei file definiti dai plugin, come `SoundTest.rpgsave`: gli identificatori personalizzati non vengono confusi con le impostazioni. Lettura, scrittura e backup usano lo stesso nome validato.
- La risoluzione dei nomi supporta anche i plugin che interrogano direttamente il gestore globale dei salvataggi. La funzione della directory viene sostituita soltanto durante questa risoluzione sincrona e ripristinata anche in caso di errore.
- Al primo avvio, i file nella cartella `save` del gioco vengono importati solo se lo slot non è già presente nell'app.
- Il plugin MV `CommonSave` usa lo stesso archivio: i dati condivisi già importati vengono letti e conservati, anche se il browser non contiene ancora una copia. Gli altri dati del browser e `sessionStorage` restano indipendenti.
- Ogni sostituzione crea un backup. **Ripristina backup** consente anche di annullare il ripristino successivo.
- **Importa file** ed **Esporta** usano il selettore Android; i file del gioco non vengono sovrascritti automaticamente.
- Dopo una modifica esterna, ricarica la partita. La partita già in memoria può sovrascrivere uno slot se viene salvata successivamente.
- Per HTML5 generico, localStorage e IndexedDB sono conservati per origine del gioco. Il save editor può lavorare sui file JSON esportati dal gioco; non interpreta automaticamente tutti i formati dei motori HTML5.

## Compilazione

Apri il progetto in Android Studio con SDK 36. La build Gradle usa Android Gradle Plugin 9.0.0, Gradle 9.1.0 e JDK 17 o successivo compatibile con Gradle (verificata con JDK 25).

```sh
./gradlew :app:assembleDebug :app:lintDebug
```

È disponibile anche una build senza download di dipendenze, con JDK e Android SDK 36 / Build Tools 36.0.0 già installati:

```sh
./scripts/build-local.sh
```

Produce `build/local/GamePlayer-debug.apk`, firmato con una chiave di sviluppo locale. Non è una build firmata per la distribuzione in produzione.

Gli APK di distribuzione sono disponibili nelle [release GitHub](https://github.com/MiLattanzio/Game-Player/releases). Nella libreria apri **⋮ → Aggiornamenti** oppure premi **Start** sul controller e scegli **Aggiornamenti**. **Controlla ora** cerca la versione stabile più recente.

Da GamePlayer 0.1.28 puoi scegliere **Scarica e installa** senza aprire il browser. Se Android lo richiede, abilita **Consenti da questa fonte** per GamePlayer e torna all’app. Puoi annullare il download prima che termini. GamePlayer verifica dimensione, SHA-256, nome del pacchetto, versione e firma dell’APK prima di passarlo all’installatore di Android. Conferma l’aggiornamento nella schermata di sistema. Il link alle note di rilascio apre GitHub nel browser.

Il controllo automatico è attivo per impostazione predefinita. Quando torni alla libreria, l’app contatta l’API pubblica di GitHub al massimo una volta ogni 24 ore e mostra eventuali aggiornamenti in fondo alla schermata. Non invia titoli, percorsi o salvataggi. Puoi disattivare il controllo giornaliero e continuare a usare la verifica manuale. Download e installazione richiedono un’azione dell’utente.

Il workflow **Release APK** compila l’APK firmato, esegue test e lint e pubblica APK e checksum SHA-256. Versione e codice sono centralizzati in `version.properties`. La [guida al rilascio](docs/releases.md) descrive la configurazione della firma e la procedura di pubblicazione.

## Verifiche

```sh
./scripts/test.sh
./scripts/build-local.sh
./scripts/build-device-checks.sh
adb install -r build/local/GamePlayer-debug.apk
adb install -r build/device-checks/checks.apk
adb shell am instrument -w it.gameplayer.tests/it.gameplayer.DeviceChecks
```

I controlli su dispositivo richiedono una libreria precedentemente scansionata attraverso il selettore. Avviano un gioco MV e un gioco MZ disponibili, controllano il runtime, gli input e la rotazione, verificano l'editor con un file temporaneo eliminato al termine. Per ripetere anche la scansione con radici duplicate: aggiungi `-e scan true`. `fixtures/web-game` contiene un piccolo gioco HTML5 di prova con sottocartella e contatore persistente.

Per verificare soltanto la libreria, le date, il layout e la navigazione dei menu: aggiungi `-e menuOnly true` al comando di strumentazione.

Le procedure e la copertura dei controlli sono in [docs/verification.md](docs/verification.md). I dati dei giochi usati per le prove restano esclusi dal repository.

## Compatibilità

In **Controlli e preferenze → Compatibilità plugin desktop** puoi attivare un adattamento globale per i giochi che richiedono funzioni Node.js comuni. È disattivato inizialmente e si applica alla successiva apertura del gioco; la sessione corrente conserva la propria modalità.

La modalità espone `require('path')`, un sottoinsieme di `require('fs')` e le informazioni di percorso di `process`. Supporta lettura dei file e delle cartelle del gioco, metadati e scritture testuali nella sola cartella virtuale `save`, collegata ai salvataggi privati e ai backup del player. Non modifica gli asset originali. Le librerie web mantengono il proprio caricamento browser e il motore non viene identificato come NW.js. Moduli o operazioni non supportati producono un errore esplicito: questa modalità non è un'installazione completa di Node.js.

Il player usa gli script e le risorse originali di ciascun gioco. Servizio locale virtuale HTTPS, lettura diretta tramite Storage Access Framework, MIME per audio/WebAssembly e richieste parziali per i media. Le risorse dei giochi restano nelle cartelle selezionate. Il bridge di salvataggio accede soltanto all'archivio del gioco corrente e accetta nomi di slot validati.

La ricerca delle risorse riconosce anche nomi di file e cartelle alterati dall'estrazione ZIP: Shift-JIS/Windows-31J o UTF-8 interpretati come CP437 o CP850. I nomi già corrispondenti hanno precedenza; una corrispondenza alternativa deve essere univoca e reversibile. I file non vengono rinominati e il loro contenuto, anche cifrato, rimane invariato.

Le richieste parallele degli asset condividono la stessa lettura di ciascuna cartella. Per il plugin MV `Drill_CoreOfActionSequence`, le animazioni vengono caricate quando servono: vengono evitati sia la prenotazione globale all'avvio sia il precaricamento di tutte le sequenze alla creazione o al ripristino degli sprite, che possono esaurire la memoria del motore web. Durante il caricamento del fotogramma successivo rimane visibile l'ultimo già pronto. Le richieste di `Galv_ImageCache`, incluse quelle lanciate dagli eventi dopo un caricamento, usano la coda di richieste del motore senza riservare permanentemente tutte le immagini o bloccare l'ingresso nella scena. I controller delle animazioni e i file originali del plugin e del gioco non vengono modificati. Se il renderer si arresta, il player mostra le opzioni per riaprire il gioco o tornare alla libreria.

In MV, quando il foglio delle icone di stato supera la dimensione massima delle texture WebGL del dispositivo, il player carica sulla GPU soltanto l'icona visualizzata. Colori, trasparenza e risoluzione restano quelli originali; questo evita i quadrati neri sopra i nemici con fogli `IconSet` molto grandi. I fogli compatibili con il dispositivo mantengono il comportamento del motore.

Per le altre immagini MV del renderer PIXI 4, comprese le texture dei personaggi Spine, le immagini che superano il limite GPU vengono ridotte durante il caricamento grafico. Dimensioni logiche, coordinate delle animazioni e file originali restano invariati. La riduzione riguarda soltanto le risorse troppo grandi per il dispositivo; non aumenta la risoluzione delle immagini piccole. Il buffer temporaneo viene riutilizzato e liberato dopo ogni caricamento.

In MZ con PIXI 5, anche gli atlanti Spine che superano il limite GPU vengono adattati. Il ridimensionamento avviene sulla CPU e limita ciascuna texture fuori misura a 2048 pixel per lato, o al limite hardware se inferiore, per contenere la memoria dei modelli con molte immagini. Restano invariati coordinate, proporzioni e file originali; le texture adattate possono perdere dettaglio negli ingrandimenti. Trasparenza e modalità alpha vengono conservate e i buffer temporanei vengono liberati dopo il trasferimento.

In MV il plugin `messageColor` può cercare i parametri con un nome diverso da quello del file e passare un indice non numerico alla palette, causando un errore `getImageData`. Durante il ripristino del colore del messaggio, il player sostituisce soltanto gli indici non finiti con il colore configurato nel plugin, oppure con il colore predefinito se la configurazione non è valida. I colori espliciti dei dialoghi e gli altri lettori di pixel mantengono il comportamento originale.

Le varianti dei rinforzi nemici che richiamano direttamente le barre HP dichiarano automaticamente `MOG_HPGauge` come dipendenza nel menu plugin. Se questi plugin vengono attivati dopo la creazione di un salvataggio, il player inizializza soltanto i loro campi mancanti, conservando HP, MP, stati, cronologia e rinforzi già presenti.

Il plugin MV `PicturePointColor`, quando attivo, legge i colori soltanto dopo il caricamento dell'immagine e con coordinate valide. Finché l'immagine non è pronta restituisce il valore previsto dal plugin per un punto esterno, evitando errori all'avvio dei menu basati su immagini.

La pausa mantiene attiva la pianificazione dei fotogrammi MV mentre sospende l'aggiornamento della partita. Alla ripresa riallinea l'orologio del motore, anche dopo il passaggio ad altre schermate o il ritorno dal secondo piano. MZ conserva la pianificazione del proprio motore.

Questa versione copre giochi web locali: non esegue Ruby/RGSS, Ren'Py, eseguibili Windows, moduli Node.js nativi o plugin che richiedono NW.js e accesso arbitrario al filesystem. Le dipendenze remote sono bloccate; i giochi devono includere i propri asset. La compatibilità con ogni plugin MV/MZ richiede prove specifiche. Aggiorna Android System WebView se un gioco utilizza funzionalità web recenti.

Le licenze dei componenti inclusi sono riportate in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
