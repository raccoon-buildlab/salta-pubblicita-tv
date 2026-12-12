# Istruzioni per l'AI che installa questo progetto

Il tuo compito: trovare la Android TV nella rete di casa dell'utente, capire se il programma può funzionarci e, se l'utente è d'accordo, installarlo. Segui i passi in ordine. Parla con l'utente nella sua lingua e senza gergo: le azioni sul telecomando le fa lui.

## Regole

- Lavora solo sulla TV dell'utente e nella sua rete. Se trovi più dispositivi, chiedi qual è.
- Il controllo iniziale è di sola lettura. **Prima di installare qualcosa, mostra l'esito e chiedi conferma**, dicendo che:
  - vengono installate due app (Termux e Termux:API) e circa 900 MB di dati;
  - il debug di rete della TV deve restare acceso;
  - chiudere le pubblicità in questo modo può violare i termini di YouTube. L'alternativa ufficiale è YouTube Premium.
- La richiesta di debug che appare sulla TV la accetta l'utente, mai tu con comandi simulati.
- Non usare root, non esporre la porta 5555 su Internet, non disinstallare app esistenti senza chiedere.
- Non mostrare e non caricare online `config.json` e `isbtv.log`: contengono codici che permettono di comandare YouTube sulla TV. Usa `setup/verifica.sh`, che li nasconde.
- Se un passo fallisce, fermati e leggi l'errore. Non saltare i controlli.

Se non puoi eseguire comandi su un computer nella stessa rete della TV, dillo all'utente e guidalo a lanciarli lui.

## 1. Prepara il computer

Servono questo repository e `adb`. Se manca, dopo aver chiesto, scaricalo solo da Google: https://developer.android.com/tools/releases/platform-tools

## 2. Trova la TV

Chiedi all'utente di attivare sulla TV:
1. **Impostazioni > Sistema > Informazioni**: premere 7 volte OK su "Build" per le opzioni sviluppatore.
2. **Opzioni sviluppatore**: attivare **Debug USB** o **Debug di rete**. I nomi cambiano secondo la marca.

Il modo più sicuro è farsi dire l'indirizzo IP, in **Impostazioni > Rete**. In alternativa prova `adb mdns services`, oppure cerca tra i dispositivi già noti al computer (`arp -a`) quelli con la porta TCP 5555 aperta. Le porte 6466 e 6467 aperte indicano di solito una Android TV con il debug spento.

```
adb connect IP_TV:5555
adb devices
```

Se appare `unauthorized`, l'utente deve accettare la richiesta sulla TV e spuntare "Consenti sempre". Nei comandi seguenti, se c'è più di un dispositivo, aggiungi `-s IP_TV:5555` dopo `adb`.

Se la TV offre solo il **Debug wireless** con codice, la porta 5555 non è attiva. Dopo `adb pair` e `adb connect` si può provare `adb tcpip 5555`, ma di solito si perde a ogni riavvio: avvisa l'utente prima di proseguire.

## 3. Controlla se è fattibile

Dalla cartella del repository:

```
adb shell mkdir -p /data/local/tmp/salta
adb push setup termux /data/local/tmp/salta/
adb shell sh /data/local/tmp/salta/setup/controlla.sh
```

- `ESITO: FATTIBILE`: riporta all'utente le righe `ATTENZIONE` e chiedi conferma per installare.
- `ESITO: NON FATTIBILE`: spiega le righe `BLOCCO` e fermati. Non cercare di aggirarle.

Non funziona su Samsung (Tizen), LG (webOS), Apple TV, Roku, Fire TV e Chromecast senza Android TV. Per questi, proponi [iSponsorBlockTV](https://github.com/dmunozv04/iSponsorBlockTV) su un computer sempre acceso.

## 4. Installa

Scarica le app **solo dalle release GitHub ufficiali**, nelle versioni provate:

| App | Release | File |
|---|---|---|
| Termux | https://github.com/termux/termux-app/releases/tag/v0.118.3 | `termux-app_v0.118.3+github-debug_PROCESSORE.apk` |
| Termux:API | https://github.com/termux/termux-api/releases/tag/v0.54.1 | `termux-api-app_v0.54.1+github.debug.apk` |

`PROCESSORE` è quello indicato da `controlla.sh`. Verifica gli SHA-256 con i file dei checksum nelle stesse pagine. Le versioni di F-Droid e del Play Store non vanno bene: serve quella "github-debug", perché gli script usano `run-as`.

```
adb install termux-app.apk
adb install termux-api-app.apk
adb shell sh /data/local/tmp/salta/setup/1-prepara.sh
adb shell sh /data/local/tmp/salta/setup/2-installa.sh
```

`2-installa.sh` può richiedere 10 minuti o più. Finché risponde `INSTALLA_IN_CORSO` rilancialo: non ricomincia da capo.

## 5. Collega YouTube

Chiedi all'utente di aprire YouTube sulla TV, andare in **Impostazioni > Collega con codice TV** e dettarti il codice di 12 cifre.

```
adb shell sh /data/local/tmp/salta/setup/3-collega.sh CODICE
```

## 6. Avvia

Avvisa l'utente che sulla TV può apparire una seconda richiesta di debug, quella di Termux: va accettata con "Consenti sempre".

```
adb shell sh /data/local/tmp/salta/setup/4-avvia.sh
```

## 7. Verifica

Con YouTube aperto sulla TV da almeno 15 secondi:

```
adb shell sh /data/local/tmp/salta/setup/verifica.sh
```

Deve risultare il controllo attivo, **una sola copia** di controllo e programma e una riga `Connected to device`. Dopo una pubblicità deve comparire `Ad chiusa con ricarica dopo ...s`. Finché non la vedi, non dire all'utente che le pubblicità vengono chiuse: digli che l'installazione è riuscita e che manca la prova su una pubblicità vera.

Spiega infine all'utente che:
- ogni pubblicità resta in muto per circa 6-8 secondi, poi il video riprende dal punto giusto;
- dopo uno spegnimento completo della TV il programma potrebbe non ripartire da solo: in quel caso basta aprire Termux una volta, oppure rilanciare `4-avvia.sh`.

## Aggiornare o togliere

- **Aggiornare:** ripeti il `push` del passo 3, poi `1-prepara.sh` e `4-avvia.sh`.
- **Togliere:** con il consenso dell'utente, `adb shell sh /data/local/tmp/salta/setup/disinstalla.sh`. Termux resta: rimuovilo solo se l'ha installato questa procedura e l'utente conferma. Ricordagli di spegnere il debug di rete.

## Problemi frequenti

| Segno | Cosa fare |
|---|---|
| `COLLEGA_FALLITO` | Il codice scade: fanne generare uno nuovo |
| Nessuna richiesta di debug sulla TV | Premere Home sul telecomando e rilanciare `4-avvia.sh` |
| La pubblicità ricompare dopo la ricarica | Alza `fast_close_delay` in `~/isbtv/config.json` (predefinito 3.0) e rilancia `4-avvia.sh` |
| Il programma si ferma spesso | Poca RAM: riparte da solo entro circa 15 minuti |
| Audio muto dopo un blocco | Riaprire YouTube: il muto viene tolto al riavvio del programma |
| `$'\r': command not found` | File con fine riga Windows: riclona il repository |
