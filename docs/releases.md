# Pubblicare una release

La versione dell’app è definita soltanto in `version.properties`: aumenta `VERSION_CODE` a ogni aggiornamento e modifica `VERSION_NAME` (formato `major.minor.patch`). Aggiungi le note in `docs/releases/VERSION_NAME.md`, poi pubblica il commit nel repository.

## Firma

In **Settings → Secrets and variables → Actions** sono necessari quattro repository secrets:

| Nome | Contenuto |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Keystore codificato Base64, senza interruzioni di riga |
| `ANDROID_KEYSTORE_PASSWORD` | Password del keystore |
| `ANDROID_KEY_ALIAS` | Alias della chiave |
| `ANDROID_KEY_PASSWORD` | Password della chiave |

Usa sempre la stessa chiave per consentire aggiornamenti senza disinstallare l’app. Conserva una copia privata del keystore e delle password: i secret GitHub non sono esportabili. La cartella locale `.signing/` è esclusa da Git e non viene rimossa dalle pulizie di build. Chiavi e password non devono entrare nei commit né negli allegati della release.

## Procedura consigliata

1. Apri **Actions → Release APK → Run workflow**.
2. Seleziona il branch contenente la versione da pubblicare e inserisci il tag `vVERSION_NAME`.
3. Il workflow verifica versione e tag, esegue i test, compila e controlla l’APK release firmato e Android Lint.
4. Crea una release in bozza, allega APK e checksum SHA-256, quindi la pubblica. Il tag punta esattamente al commit compilato.

Questo percorso funziona anche con le release immutabili, perché gli allegati vengono aggiunti prima della pubblicazione. Se il tag esiste già, scegli quel tag nel selettore del workflow, oppure un branch che punti allo stesso commit: il controllo impedisce di allegare una build proveniente da sorgenti diversi.

È supportata anche la creazione manuale da **Releases → Draft a new release → Publish release**: l’evento `release.published` avvia automaticamente la compilazione e aggiunge gli allegati alla release appena pubblicata. Questo secondo percorso richiede release modificabili; per quelle immutabili usa **Run workflow**.

L’APK e il checksum restano disponibili negli asset della release e anche come artifact della run per 30 giorni. Gli asset esistenti non vengono sovrascritti: una nuova versione richiede un nuovo tag. Dopo un errore puoi rieseguire la run; se un caricamento parziale ha già creato un allegato, controllalo prima di rimuoverlo dalla bozza e riprovare.

## Build locale di distribuzione

Imposta `ANDROID_KEYSTORE_PATH` con il percorso assoluto del keystore e le variabili `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`, poi esegui:

```sh
./scripts/test.sh
./scripts/build-release.sh
```

Servono JDK 25, Node.js 24, Android SDK 36 e Build Tools 36.0.0. Gli output sono `build/release/GamePlayer-vVERSION_NAME.apk` e il relativo `.sha256`. La build fallisce se mancano i dati di firma o se il tag non corrisponde alla versione.

Riferimenti: [eventi release di GitHub Actions](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#release), [release immutabili](https://docs.github.com/en/code-security/concepts/supply-chain-security/immutable-releases), [firma delle app Android](https://developer.android.com/studio/publish/app-signing).
