# Salta pubblicità su Android TV

Chiude in automatico le pubblicità dell'app YouTube ufficiale su una Android TV, senza root.
Gira direttamente sulla TV dentro [Termux](https://github.com/termux/termux-app) e si basa su
[iSponsorBlockTV](https://github.com/dmunozv04/iSponsorBlockTV).

## Installarlo con un'AI

Serve un'AI che possa eseguire comandi su un computer collegato alla stessa rete della TV, per esempio Claude Code. Incolla questo messaggio:

> Clona https://github.com/raccoon-buildlab/salta-pubblicita-tv e segui AGENTS.md. Cerca la mia TV nella rete di casa, controlla se il programma può funzionarci e dimmi l'esito. Installa solo dopo la mia conferma.

L'AI ti chiederà di attivare il debug sulla TV, accettare una o due richieste con il telecomando e leggerle il codice di collegamento di YouTube.

Per farlo a mano, i comandi sono gli stessi: vedi [AGENTS.md](AGENTS.md).

## Su quali TV funziona

Android TV o Google TV con Android 7 o superiore, l'app YouTube ufficiale e il debug di rete. **È stato provato su una sola TV**: Philips, Android 14, circa 1,7 GB di RAM. `setup/controlla.sh` verifica i requisiti senza modificare nulla.

## Come funziona

1. `yt-watch.sh` controlla se YouTube è in primo piano. Se sì avvia il programma; se YouTube resta chiuso per 60 secondi lo ferma.
2. `isbtv-lite.py` riceve da YouTube il segnale che è partita una pubblicità e la mette in muto.
3. Dopo 3 secondi ricarica lo stesso video: la pubblicità sparisce, anche se non è saltabile.
4. Quando il video riparte controlla la posizione, la corregge se serve e toglie il muto.

Nelle prove la pubblicità spariva dopo 6,5-8,2 secondi. Con più pubblicità di fila le chiude una alla volta.

## File

| File | A cosa serve |
|---|---|
| `AGENTS.md` | Guida passo per passo per un'AI |
| `setup/` | Controllo, installazione, verifica e rimozione |
| `termux/isbtv-lite.py` | Programma principale |
| `termux/yt-watch.sh` | Avvia e ferma il programma insieme a YouTube |
| `termux/keepalive.sh` | Controllo ogni 15 minuti tramite Termux:API |
| `termux/pair.py` | Collega la TV e scrive la configurazione |
| `tools/` | Strumenti di prova usati durante lo sviluppo |

## Configurazione

`~/isbtv/config.json` sulla TV; un modello è in `config.example.json`.
Contiene lo `screen_id`, che permette di comandare YouTube sulla TV: **non va pubblicato**.

| Opzione | Predefinito | Significato |
|---|---|---|
| `fast_close_ads` | `true` | Chiude le pubblicità ricaricando il video |
| `fast_close_delay` | `3.0` | Secondi di attesa prima della ricarica |
| `try_seek_ad` | `false` | Prova a saltare alla fine della pubblicità (sulla TV provata viene ignorato) |

## Limiti noti

- Il debug di rete (ADB) della TV deve restare attivo. Non esporre la porta 5555 su Internet.
- **Dopo un riavvio completo della TV il programma non resta attivo da solo.** Il controllo ogni 15 minuti lo fa ripartire, ma Android chiude Termux circa un minuto dopo. `keepalive.sh` ora lo tiene come lavoro attivo di Termux: correzione non ancora verificata. Finché non lo è, dopo un riavvio va rilanciato `setup/4-avvia.sh` o aperto Termux.
- L'installazione da zero segue i passaggi usati sulla prima TV, ma non è ancora stata ripetuta su una seconda.
- Al massimo 3 ricariche ogni 2 minuti, per non entrare in un ciclo.
- Chiudere le pubblicità in questo modo può violare i termini di servizio di YouTube. Il modo ufficiale per non averle è YouTube Premium.

## Licenza

GPL-3.0, come iSponsorBlockTV. Progetto indipendente, non affiliato a YouTube, Google o iSponsorBlockTV.
