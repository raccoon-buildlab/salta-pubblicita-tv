# Istruzioni per l'AI che installa questo progetto

Il tuo compito: trovare la Android TV nella rete di casa dell'utente, capire se l'app può funzionarci e, se l'utente è d'accordo, installarla. Segui i passi in ordine. Parla con l'utente nella sua lingua e senza gergo: le azioni sul telecomando le fa lui.

## Regole

- Lavora solo sulla TV dell'utente e nella sua rete. Se trovi più dispositivi, chiedi qual è.
- Il controllo iniziale è di sola lettura. **Prima di installare, mostra l'esito e chiedi conferma**, dicendo che:
  - viene installata una sola app, di circa 40 KB, con l'accesso alle notifiche (il README spiega perché);
  - chiudere le pubblicità in questo modo può violare i termini di YouTube. L'alternativa ufficiale è YouTube Premium.
- Prima di scaricare strumenti sul computer, di' quali, da dove e quanto pesano, e aspetta il sì.
- La richiesta di debug che appare sulla TV la accetta l'utente, mai tu con comandi simulati.
- Non usare root, non esporre la porta 5555 su Internet, non disinstallare app esistenti senza chiedere.
- Non pubblicare la cartella della firma.
- Se un passo fallisce, fermati e leggi l'errore.

Se non puoi eseguire comandi su un computer nella stessa rete della TV, dillo all'utente e guidalo a lanciarli lui.

## 1. Trova la TV

Serve `adb`, solo da Google: https://developer.android.com/tools/releases/platform-tools

Chiedi all'utente di attivare sulla TV:
1. **Impostazioni > Sistema > Informazioni**: premere 7 volte OK su "Build" per le opzioni sviluppatore.
2. **Opzioni sviluppatore**: attivare **Debug USB**, **Debug di rete** o **Debug wireless**. I nomi cambiano secondo la marca.

Fatti dire l'indirizzo IP, in **Impostazioni > Rete**. In alternativa prova `adb mdns services`, oppure cerca tra i dispositivi già noti al computer (`arp -a`) quelli con la porta TCP 5555 aperta.

```
adb connect IP_TV:5555
adb devices
```

Con il Debug wireless servono prima `adb pair` e poi la porta indicata dalla TV. Se appare `unauthorized`, l'utente deve accettare la richiesta sulla TV. Nei comandi seguenti, se c'è più di un dispositivo, aggiungi `-s IP_TV:PORTA` dopo `adb`.

## 2. Controlla se è fattibile

```
adb shell getprop ro.build.version.sdk
adb shell pm list features android.software.leanback
adb shell pm path com.google.android.youtube.tv
```

Servono: SDK 24 o superiore, la riga `android.software.leanback` e l'app YouTube ufficiale. Se manca qualcosa spiega cosa e fermati. Non funziona su Samsung (Tizen), LG (webOS), Apple TV e Roku: per questi proponi [iSponsorBlockTV](https://github.com/dmunozv04/iSponsorBlockTV) su un computer sempre acceso.

## 3. Costruisci l'app

Su Windows basta PowerShell; servono tre file ufficiali, circa 310 MB in tutto, da estrarre in una cartella qualsiasi:

| Cosa | Da dove |
|---|---|
| JDK 21 | https://adoptium.net |
| build-tools 34 | `build-tools_r34-windows.zip` da https://dl.google.com/android/repository/ |
| piattaforma Android 34 | `platform-34-ext7_r03.zip` da https://dl.google.com/android/repository/ |

Verifica i checksum: quelli di Google sono in `repository2-3.xml` nella stessa cartella.

```powershell
.\app\costruisci.ps1 -Jdk CARTELLA_JDK -BuildTools CARTELLA\android-14 -Piattaforma CARTELLA\android-34 -Chiave CARTELLA_FIRMA
```

Lo script lancia le prove, costruisce `app/out/salta.apk` e la prima volta crea la firma in `CARTELLA_FIRMA`, che deve stare **fuori dal repository**. Di' all'utente di conservarla: senza, per aggiornare l'app bisogna prima disinstallarla.

Su Linux e macOS i passaggi sono gli stessi dello script, con i file `linux` o `macosx`: non sono stati provati.

## 4. Installa

```
adb install -r app/out/salta.apk
adb shell cmd notification allow_listener io.github.raccoonbuildlab.salta/salta.Ascolto
adb shell dumpsys deviceidle whitelist +io.github.raccoonbuildlab.salta
```

## 5. Collega YouTube

Chiedi all'utente di aprire YouTube sulla TV, andare in **Impostazioni > Collega con codice TV** e dettarti il codice di 12 cifre.

```
adb shell am broadcast -n io.github.raccoonbuildlab.salta/salta.Comando -a salta.COLLEGA --es codice CODICE
```

Deve rispondere `COLLEGA_OK`. In alternativa l'utente apre l'app "Salta pubblicità" sulla TV e scrive lì il codice.

## 6. Verifica

Chiedi all'utente di avviare un video, poi:

```
adb shell am broadcast -n io.github.raccoonbuildlab.salta/salta.Comando -a salta.STATO --ei righe 40
```

Deve risultare `YouTube: aperto` e `Collegamento: attivo`. Dopo una pubblicità compare `Pubblicita' chiusa in ...s`. Finché non la vedi, non dire all'utente che le pubblicità vengono chiuse: digli che l'installazione è riuscita e che manca la prova su una pubblicità vera.

Alla fine proponi all'utente di **spegnere il debug** dalle opzioni sviluppatore: l'app non lo usa. Servirà riaccenderlo solo per aggiornarla.

## Aggiornare o togliere

- **Aggiornare:** `git pull`, poi i passi 3 e 4 con la stessa cartella della firma. Il collegamento con YouTube resta.
- **Togliere:** `adb uninstall io.github.raccoonbuildlab.salta`, oppure dalle impostazioni della TV.

## Problemi frequenti

| Segno | Cosa fare |
|---|---|
| `COLLEGA_FALLITO` | Il codice scade: fanne generare uno nuovo |
| `YouTube: chiuso` con un video in corso | Manca l'accesso alle notifiche: ripeti `allow_listener` del passo 4 |
| `Non collegato, riprovo` che si ripete | Controlla la rete della TV, poi ricollega con un codice nuovo |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Firma diversa: disinstalla, reinstalla e ricollega |
| La pubblicità ricompare spesso | Attiva la diagnosi: `-a salta.DIAGNOSI --ez attiva true`, chiudi e riapri YouTube, poi leggi il diario con `salta.STATO --ei righe 300`. Alla fine rimettila su `false` |

## Se modifichi il codice

Le decisioni stanno in `Logica.java`, che non dipende da Android. Ogni problema visto sulla TV va prima riprodotto in `Prove.java` con gli eventi del diario, poi corretto. `costruisci.ps1 -SoloProve` lancia solo le prove.
