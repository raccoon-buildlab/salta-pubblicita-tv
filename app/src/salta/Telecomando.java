package salta;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Il collegamento con YouTube sulla TV, lo stesso che usa il telefono come telecomando.
 * Un filo resta in ascolto (YouTube manda gli eventi quando accadono), un altro invia i comandi.
 */
final class Telecomando {
    interface Ascoltatore {
        void evento(String tipo, Map<String, Object> dati);
        void stato(String testo);
        /** YouTube si e' scollegato: true se conviene riprovare subito. */
        boolean continuare();
    }

    static final String BASE = "https://www.youtube.com/api/lounge";
    private static final String APP = "ytios-phone-20.15.1";
    private static final String NOME = "Salta pubblicita";

    private final String base;
    private final String schermo;
    private final Ascoltatore ascoltatore;
    private final ExecutorService invio = Executors.newSingleThreadExecutor();

    private volatile boolean attivo;
    private Thread filo;
    private volatile HttpURLConnection ascolto;
    private volatile String gettone, sid, gsession;
    private volatile String ultimo = "0";
    private int numero;

    Telecomando(String base, String schermo, Ascoltatore ascoltatore) {
        this.base = base;
        this.schermo = schermo;
        this.ascoltatore = ascoltatore;
    }

    boolean attivo() { return attivo; }

    boolean collegato() { return sid != null && gsession != null; }

    synchronized void accendi() {
        if (attivo) return;
        attivo = true;
        filo = new Thread(this::ciclo, "telecomando");
        filo.start();
    }

    synchronized void spegni() {
        if (!attivo) return;
        attivo = false;
        if (collegato()) {
            final String url = indirizzo("CVER", "1", "RID", String.valueOf(++numero), "auth_failure_option", "send_error");
            invio.execute(() -> {
                try {
                    Rete.post(url, Rete.modulo("ui", "", "TYPE", "terminate", "clientDisconnectReason",
                            "MDX_SESSION_DISCONNECT_REASON_DISCONNECTED_BY_USER"));
                } catch (IOException ignorato) {
                    // YouTube chiude comunque la sessione da solo
                }
            });
        }
        perso(false);
        chiudiAscolto();
        if (filo != null) filo.interrupt();
        filo = null;
    }

    /** Invia un comando: nome, poi chiave, valore, chiave, valore... */
    void comando(final String nome, final String... kv) {
        invio.execute(() -> {
            if (!collegato()) return;
            final String url;
            final int ofs;
            synchronized (this) {
                ofs = numero++;
                url = indirizzo("RID", String.valueOf(numero));
            }
            String[] corpo = new String[6 + kv.length];
            corpo[0] = "count"; corpo[1] = "1";
            corpo[2] = "ofs"; corpo[3] = String.valueOf(ofs);
            corpo[4] = "req0__sc"; corpo[5] = nome;
            for (int i = 0; i + 1 < kv.length; i += 2) {
                corpo[6 + i] = "req0_" + kv[i];
                corpo[7 + i] = kv[i + 1];
            }
            try {
                Rete.Risposta r = Rete.post(url, Rete.modulo(corpo));
                if (r.codice != 200) {
                    ascoltatore.stato("Comando " + nome + " rifiutato: " + r.codice);
                    if (finita(r.codice)) chiudiAscolto();
                }
            } catch (IOException e) {
                ascoltatore.stato("Comando " + nome + " non inviato: " + e.getClass().getSimpleName());
            }
        });
    }

    // ---------- ciclo di ascolto ----------

    private boolean mio() { return attivo && Thread.currentThread() == filo; }

    private void ciclo() {
        synchronized (this) { /* attende che accendi() abbia assegnato il filo */ }
        int tentativi = 0;
        while (mio()) {
            try {
                if (gettone == null) gettone = nuovoGettone(base, schermo);
                if (!collegato()) {
                    collega();
                    ascoltatore.stato("Collegato a YouTube");
                }
                tentativi = 0;
                // Finita una richiesta si riprende dallo stesso punto, senza ricollegarsi.
                while (mio() && collegato()) ascolta();
                if (mio() && !ascoltatore.continuare()) {
                    synchronized (this) {
                        if (filo == Thread.currentThread()) { attivo = false; filo = null; }
                    }
                    return;
                }
            } catch (IOException | RuntimeException e) {
                if (!mio()) return;
                perso(false);
                if (tentativi == 0 || tentativi == 10) {
                    ascoltatore.stato("Non collegato, riprovo: " + e.getClass().getSimpleName() + " " + motivo(e));
                }
                // YouTube appena aperto impiega qualche secondo a farsi trovare
                if (!dormi(tentativi < 10 ? 1000 : 15000)) return;
                tentativi++;
                if (tentativi > 10 && !ascoltatore.continuare()) {
                    synchronized (this) {
                        if (filo == Thread.currentThread()) { attivo = false; filo = null; }
                    }
                    return;
                }
            }
        }
    }

    /** I messaggi delle eccezioni di rete possono contenere l'indirizzo con i codici: si mostrano solo i nostri. */
    private static String motivo(Exception e) {
        return e instanceof Errore ? e.getMessage() : "";
    }

    private static final class Errore extends IOException {
        Errore(String m) { super(m); }
    }

    private boolean dormi(long ms) {
        try {
            Thread.sleep(ms);
            return mio();
        } catch (InterruptedException e) {
            return false;
        }
    }

    static String nuovoGettone(String base, String schermo) throws IOException {
        Rete.Risposta r = Rete.post(base + "/pairing/get_lounge_token_batch", Rete.modulo("screen_ids", schermo));
        if (r.codice != 200) throw new Errore("autorizzazione " + r.codice);
        List<Object> l = Json.lista(Json.mappa(Json.leggi(r.testo)).get("screens"));
        String g = l.isEmpty() ? "" : Json.testo(Json.mappa(l.get(0)), "loungeToken");
        if (g.isEmpty()) throw new Errore("autorizzazione vuota");
        return g;
    }

    /** Dal codice TV di 12 cifre al codice permanente dello schermo, oppure null. */
    static String abbina(String base, String codice) throws IOException {
        Rete.Risposta r = Rete.post(base + "/pairing/get_screen",
                Rete.modulo("pairing_code", codice.replaceAll("[^0-9A-Za-z]", "")));
        if (r.codice != 200) return null;
        String id = Json.testo(Json.mappa(Json.mappa(Json.leggi(r.testo)).get("screen")), "screenId");
        return id.isEmpty() ? null : id;
    }

    private void collega() throws IOException {
        Rete.Risposta r = Rete.post(base + "/bc/bind", Rete.modulo(
                "id", schermo, "mdx-version", "3", "TYPE", "xmlhttp", "theme", "cl",
                "sessionSource", "MDX_SESSION_SOURCE_UNKNOWN",
                "connectParams", "{\"setStatesParams\": \"{\"playbackSpeed\":0}\"}",
                "RID", "1", "CVER", "1", "capabilities", "que,dsdtr,atp,vsp", "ui", "false",
                "app", APP, "pairing_type", "manual", "VER", "8", "loungeIdToken", gettone,
                "device", "REMOTE_CONTROL", "name", NOME));
        if (r.codice == 401) gettone = null;
        if (r.codice != 200) throw new Errore("collegamento " + r.codice);
        synchronized (this) { numero = 1; }
        ultimo = "0";
        Reader testo = new StringReader(r.testo);
        while (blocco(testo)) { /* primi eventi */ }
        if (!collegato()) throw new Errore("YouTube non disponibile");
    }

    private void ascolta() throws IOException {
        HttpURLConnection c = Rete.apri(indirizzo("RID", "rpc", "CI", "0", "TYPE", "xmlhttp"), 60000);
        // senza compressione gli eventi arrivano subito, non a gruppi
        c.setRequestProperty("Accept-Encoding", "identity");
        ascolto = c;
        try {
            int codice = c.getResponseCode();
            if (finita(codice)) return;
            if (codice != 200) throw new Errore("ascolto " + codice);
            Reader testo = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"), 2048);
            while (mio() && blocco(testo) && collegato()) { /* un gruppo di eventi alla volta */ }
        } finally {
            ascolto = null;
            c.disconnect();
        }
    }

    /** Un blocco: lunghezza in caratteri, a capo, poi una lista di eventi. False a fine testo. */
    private boolean blocco(Reader in) throws IOException {
        int lunghezza = 0;
        boolean cifre = false;
        while (true) {
            int c = in.read();
            if (c < 0) return false;
            if (c == '\n') {
                if (cifre) break;
                continue;
            }
            if (c == '\r') continue;
            if (c < '0' || c > '9' || lunghezza > 10_000_000) throw new Errore("risposta inattesa");
            lunghezza = lunghezza * 10 + c - '0';
            cifre = true;
        }
        char[] b = new char[lunghezza];
        int letti = 0;
        while (letti < lunghezza) {
            int n = in.read(b, letti, lunghezza - letti);
            if (n < 0) throw new EOFException();
            letti += n;
        }
        for (Object e : Json.lista(Json.leggi(new String(b)))) {
            List<Object> voce = Json.lista(e);
            if (voce.size() < 2) continue;
            List<Object> corpo = Json.lista(voce.get(1));
            if (voce.get(0) instanceof Double) ultimo = String.valueOf(((Double) voce.get(0)).longValue());
            if (corpo.isEmpty()) continue;
            smista(String.valueOf(corpo.get(0)), corpo.size() > 1 ? corpo.get(1) : null);
        }
        return true;
    }

    private void smista(String tipo, Object dato) {
        switch (tipo) {
            case "c": sid = String.valueOf(dato); return;
            case "S": gsession = String.valueOf(dato); return;
            case "noop": return;
            case "loungeScreenDisconnected":
                ascoltatore.evento(tipo, Json.mappa(dato));
                perso(true);
                return;
            case "loungeStatus":
                // YouTube Kids non si puo' comandare: meglio restare fuori
                if (String.valueOf(Json.mappa(dato).get("devices")).contains("TVHTML5_FOR_KIDS")) {
                    ascoltatore.evento("profiloBambini", Json.mappa(null));
                    perso(false);
                }
                return;
            default: ascoltatore.evento(tipo, Json.mappa(dato));
        }
    }

    private boolean finita(int codice) {
        if (codice == 401) { perso(true); return true; }
        if (codice == 400 || codice == 404 || codice == 410) { perso(false); return true; }
        return false;
    }

    private void perso(boolean ancheGettone) {
        sid = null;
        gsession = null;
        if (ancheGettone) gettone = null;
    }

    private void chiudiAscolto() {
        final HttpURLConnection c = ascolto;
        // in un filo a parte: Android vieta la rete nel filo principale
        if (c != null) new Thread(c::disconnect, "chiudi").start();
    }

    private String indirizzo(String... altri) {
        return base + "/bc/bind?" + Rete.modulo("name", NOME, "loungeIdToken", gettone, "SID", sid, "AID", ultimo,
                "gsessionid", gsession, "device", "REMOTE_CONTROL", "app", APP, "VER", "8", "v", "2")
                + "&" + Rete.modulo(altri);
    }
}
