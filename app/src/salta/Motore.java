package salta;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Tiene insieme logica, collegamento e memoria. Uno solo per processo. */
final class Motore implements Logica.Mondo, Telecomando.Ascoltatore {
    /** Dopo che YouTube sparisce si resta collegati un po', per chi rientra subito. */
    private static final long ATTESA_CHIUSURA = 60_000;

    private static Motore unico;

    private final SharedPreferences memoria;
    final Registro registro;
    private final Handler filo;
    private final ExecutorService rete = Executors.newSingleThreadExecutor();
    private final Logica logica;
    private Telecomando telecomando;
    private boolean youtube;
    volatile boolean diagnosi;
    volatile int chiuse;

    static synchronized Motore prendi(Context c) {
        if (unico == null) unico = new Motore(c.getApplicationContext());
        return unico;
    }

    private Motore(Context c) {
        memoria = c.getSharedPreferences("salta", Context.MODE_PRIVATE);
        registro = new Registro(c.getFilesDir());
        diagnosi = "1".equals(leggi("diagnosi"));
        HandlerThread t = new HandlerThread("logica");
        t.start();
        filo = new Handler(t.getLooper());
        logica = new Logica(this);
    }

    boolean abbinato() { return !leggi("schermo").isEmpty(); }

    /** Android ci avvisa quando YouTube compare o sparisce tra le app che riproducono. */
    void youtube(final boolean aperto) {
        filo.post(() -> {
            if (aperto == youtube) return;
            youtube = aperto;
            filo.removeCallbacks(chiusura);
            if (aperto) accendi();
            else filo.postDelayed(chiusura, ATTESA_CHIUSURA);
        });
    }

    private final Runnable chiusura = this::spegni;

    private void accendi() {
        String schermo = leggi("schermo");
        if (schermo.isEmpty()) {
            annota("YouTube aperto, ma manca il codice TV");
            return;
        }
        if (telecomando != null && telecomando.attivo()) return;
        annota("YouTube aperto");
        telecomando = new Telecomando(Telecomando.BASE, schermo, this);
        telecomando.accendi();
    }

    private void spegni() {
        if (telecomando == null) return;
        telecomando.spegni();
        telecomando = null;
        logica.scollegato();
        annota("YouTube chiuso");
    }

    /** Salva il codice dello schermo e si ricollega. */
    void schermo(final String id) {
        scrivi("schermo", id);
        annota("Codice TV salvato");
        filo.post(() -> {
            if (telecomando != null) spegni();
            if (youtube) accendi();
        });
    }

    /** Da chiamare fuori dal filo principale. */
    boolean abbina(String codice) {
        try {
            String id = Telecomando.abbina(Telecomando.BASE, codice);
            if (id == null) return false;
            schermo(id);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    void diagnosi(boolean si) {
        diagnosi = si;
        scrivi("diagnosi", si ? "1" : "0");
    }

    String riassunto() {
        Telecomando t = telecomando;
        return "Codice TV: " + (abbinato() ? "presente" : "MANCANTE")
                + "\nYouTube: " + (youtube ? "aperto" : "chiuso")
                + "\nCollegamento: " + (t != null && t.collegato() ? "attivo" : "spento")
                + String.format(java.util.Locale.ROOT, "\nAttesa prima di chiudere: %.1fs", logica.attesa() / 1000.0);
    }

    // ---------- Telecomando.Ascoltatore ----------

    @Override public void evento(final String tipo, final Map<String, Object> dati) {
        filo.post(() -> {
            if (diagnosi) registro.scrivi("  " + tipo + " " + Registro.breve(dati));
            logica.evento(tipo, dati);
        });
    }

    @Override public void stato(String testo) { annota(testo); }

    @Override public boolean continuare() { return youtube; }

    // ---------- Logica.Mondo ----------

    @Override public long ora() { return SystemClock.elapsedRealtime(); }

    @Override public Object dopo(long ms, final Runnable r) {
        // un oggetto nuovo ogni volta: annullare un timer non deve toccarne altri
        Runnable t = new Runnable() {
            @Override public void run() { r.run(); }
        };
        filo.postDelayed(t, Math.max(0, ms));
        return t;
    }

    @Override public void annulla(Object timer) { filo.removeCallbacks((Runnable) timer); }

    @Override public void comando(String nome, String... kv) {
        if (diagnosi) registro.scrivi("  -> " + nome + " " + java.util.Arrays.toString(kv));
        if (telecomando != null) telecomando.comando(nome, kv);
    }

    @Override public void chiediTratti(final String video) {
        rete.execute(() -> {
            List<Segmenti.Tratto> l;
            try {
                l = Segmenti.scarica(video);
            } catch (IOException | RuntimeException e) {
                l = Collections.emptyList();
            }
            final List<Segmenti.Tratto> trovati = l;
            filo.post(() -> logica.tratti(video, trovati));
        });
    }

    @Override public void ringrazia(final Segmenti.Tratto t) {
        rete.execute(() -> {
            try {
                Segmenti.ringrazia(t);
            } catch (IOException | RuntimeException ignorato) {
                // solo una cortesia verso SponsorBlock
            }
        });
    }

    @Override public String leggi(String chiave) { return memoria.getString(chiave, ""); }

    @Override public void scrivi(String chiave, String valore) { memoria.edit().putString(chiave, valore).apply(); }

    @Override public void annota(String testo) { registro.scrivi(testo); }
}
