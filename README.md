# Salta pubblicità su Android TV

Chiude in automatico le pubblicità dell'app YouTube ufficiale su una Android TV, senza root.
Gira direttamente sulla TV dentro [Termux](https://github.com/termux/termux-app) e si basa su
[iSponsorBlockTV](https://github.com/dmunozv04/iSponsorBlockTV).

Provato su una Philips con Android 14 e circa 1,7 GB di RAM, con iSponsorBlockTV 2.11.0.

## Come funziona

1. `yt-watch.sh` controlla se YouTube è in primo piano. Se sì avvia il programma, se YouTube resta chiuso per 60 secondi lo ferma.
2. `isbtv-lite.py` riceve da YouTube il segnale che è partita una pubblicità e la mette in muto.
3. Dopo 3 secondi ricarica lo stesso video: la pubblicità sparisce, anche se non è saltabile.
4. Quando il video riparte controlla la posizione, la corregge se serve e toglie il muto.

Nelle ultime due prove la pubblicità è stata chiusa in 7,0 e 6,6 secondi.

## File

| File | A cosa serve |
|---|---|
| `termux/tx_env.sh` | Variabili d'ambiente per lanciare Termux da ADB |
| `termux/tx_install.sh` | Installa Python, adb e iSponsorBlockTV |
| `termux/pair.py`, `termux/runpair.sh` | Collegano la TV con il codice di YouTube e scrivono `config.json` |
| `termux/isbtv-lite.py` | Programma principale |
| `termux/yt-watch.sh` | Avvia e ferma il programma insieme a YouTube |
| `termux/keepalive.sh`, `termux/setupjob.sh` | Controllo ogni 15 minuti tramite Termux:API |
| `termux/bashrc-hook.sh` | Avvio immediato quando si apre Termux |
| `termux/boot-start.sh`, `termux/setup-watch.sh` | Avvio con Termux:Boot (vedi i limiti) |
| `tools/deploy.sh` | Installa una nuova versione di `isbtv-lite.py` e riavvia |
| `tools/patch_mute.py` | Prima correzione del muto, ora superata da `isbtv-lite.py` |
| `tools/adlab.py`, `tools/unmute.py` | Strumenti di prova |

## Configurazione

`pair.py` crea `~/isbtv/config.json`. Un modello è in `config.example.json`.
Il file vero contiene lo `screen_id` della TV, che permette di comandarne YouTube: **non va pubblicato**.

Opzioni aggiunte rispetto a iSponsorBlockTV:

| Opzione | Predefinito | Significato |
|---|---|---|
| `fast_close_ads` | `true` | Chiude le pubblicità ricaricando il video |
| `fast_close_delay` | `3.0` | Secondi di attesa prima della ricarica |
| `try_seek_ad` | `false` | Prova a saltare alla fine della pubblicità (sulla TV provata viene ignorato) |

## Limiti noti

- Il debug di rete (ADB) della TV deve restare attivo.
- Termux:Boot non funziona sulla TV provata: Android lo chiude all'avvio per mancanza di memoria.
- La ripartenza automatica dopo un riavvio completo della TV non è ancora stata verificata.
- Al massimo 3 ricariche ogni 2 minuti, per non entrare in un ciclo.
- Chiudere le pubblicità in questo modo può violare i termini di servizio di YouTube.
