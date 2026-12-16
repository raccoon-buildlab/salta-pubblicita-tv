# Salta pubblicità su Android TV

Una piccola app che chiude da sola le pubblicità dell'app YouTube ufficiale su Android TV, anche quelle non saltabili. 37 KB, senza root, senza librerie esterne.

## Installarla con un'AI

Serve un'AI che possa eseguire comandi su un computer collegato alla stessa rete della TV, per esempio Claude Code. Incolla questo messaggio:

> Clona https://github.com/raccoon-buildlab/salta-pubblicita-tv e segui AGENTS.md. Cerca la mia TV nella rete di casa, controlla se l'app può funzionarci e dimmi l'esito. Installa solo dopo la mia conferma.

L'AI ti chiederà di attivare il debug sulla TV, accettare una richiesta con il telecomando e leggerle il codice di collegamento di YouTube. Alla fine il debug si può spegnere.

Per farlo a mano, i comandi sono gli stessi: vedi [AGENTS.md](AGENTS.md).

## Su quali TV funziona

Android TV o Google TV con Android 7 o superiore e l'app YouTube ufficiale. **È stata provata su una sola TV**: Philips, Android 14, circa 1,7 GB di RAM.

## Come funziona

1. Android avvisa l'app quando YouTube inizia a riprodurre. L'app si collega a YouTube come farebbe un telefono usato da telecomando.
2. YouTube segnala che è partita una pubblicità: l'app toglie l'audio. Se c'è il tasto Salta, lo preme.
3. Dopo circa un secondo ricarica lo stesso video: la pubblicità sparisce.
4. Rimette il video al punto giusto e ridà l'audio.

YouTube ne mette spesso due di fila: l'app chiude la prima e poi la seconda. Sulla TV di prova, in una sera, 8 interruzioni su 8 sono state chiuse in 4,6-9,5 secondi: 7 erano coppie. Salta inoltre le parti sponsorizzate segnalate su [SponsorBlock](https://sponsor.ajay.app).

L'attesa del punto 3 si regola da sola tra 0,5 e 6 secondi: si accorcia finché funziona e si allunga se ricompare la stessa pubblicità.

## File

| File | A cosa serve |
|---|---|
| `AGENTS.md` | Guida passo per passo per un'AI |
| `app/src/salta/Logica.java` | Le decisioni: quando ricaricare, da dove riprendere, quando togliere l'audio |
| `app/src/salta/Telecomando.java` | Il collegamento con YouTube |
| `app/src/salta/Segmenti.java` | Le parti sponsorizzate |
| `app/src/salta/Ascolto.java` | L'aggancio ad Android, che avvia e tiene viva l'app |
| `app/src/salta/Comando.java` | Stato, collegamento e diagnosi dal computer |
| `app/test/salta/Prove.java` | Prove sul computer, senza TV |
| `app/costruisci.ps1` | Lancia le prove e costruisce l'app |

## Privacy

- L'app chiede l'**accesso alle notifiche** perché è il modo in cui Android permette di sapere quale app sta riproducendo. Le notifiche non vengono lette: il manifest chiede ad Android di non consegnarle.
- Si collega solo a `www.youtube.com` e `sponsor.ajay.app`. A SponsorBlock arrivano le prime 4 cifre dell'impronta del video, non il video che guardi; se salti una parte, anche l'identificativo di quella parte.
- Il codice della TV permette di comandare YouTube: resta nella memoria privata dell'app e non compare nel diario.

## Limiti noti

- Il collegamento con YouTube non è documentato da Google: se cambia, l'app va aggiornata.
- Non funziona con YouTube Kids.
- Al massimo 5 ricariche ogni 2 minuti, per non entrare in un ciclo.
- Chiudere le pubblicità in questo modo può violare i termini di servizio di YouTube. Il modo ufficiale per non averle è YouTube Premium.

## Versione precedente

Fino al tag `v1-python` il progetto usava Termux e iSponsorBlockTV. Per recuperarla: `git checkout v1-python`.

## Licenza

GPL-3.0. Il codice è stato riscritto da zero, ma la conoscenza del collegamento con YouTube viene da [iSponsorBlockTV](https://github.com/dmunozv04/iSponsorBlockTV) e [pyytlounge](https://github.com/FabioGNR/pyytlounge). Progetto indipendente, non affiliato a YouTube o Google.
