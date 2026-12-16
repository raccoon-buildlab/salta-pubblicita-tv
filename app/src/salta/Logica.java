package salta;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Le decisioni: quando ricaricare, dove riprendere, quando togliere l'audio.
 * Non conosce ne' Android ne' la rete, cosi' si prova sul computer con un orologio finto.
 * Tutti i metodi vanno chiamati dallo stesso filo.
 */
final class Logica {
    interface Mondo {
        /** Millisecondi da un punto qualsiasi, mai all'indietro. */
        long ora();
        Object dopo(long ms, Runnable r);
        void annulla(Object timer);
        void comando(String nome, String... kv);
        /** Chiede i tratti: la risposta arriva con tratti(). */
        void chiediTratti(String video);
        void ringrazia(Segmenti.Tratto t);
        String leggi(String chiave);
        void scrivi(String chiave, String valore);
        void annota(String testo);
    }

    static final long ATTESA_INIZIALE = 1000, ATTESA_MINIMA = 500, ATTESA_MASSIMA = 6000;
    private static final long PASSO = 500;
    private static final int SUCCESSI_PER_SCENDERE = 2, SUCCESSI_PER_RIPROVARE = 10;
    private static final int MAX_RICARICHE = 5;
    private static final long FINESTRA_RICARICHE = 120_000;
    /** Una pubblicita' entro questo tempo dalla ricarica vuol dire che la ricarica non e' bastata. */
    private static final long RICOMPARSA = 12_000;
    /** Oltre, la ricarica e' persa. La TV a volte ci mette 8 secondi anche solo a eseguirla. */
    private static final long RICARICA_PERSA = 25_000;

    /** Stato che YouTube manda mentre suona una pubblicita'. */
    private static final String IN_PUBBLICITA = "1081";

    /** Meglio risentire mezzo secondo che perderlo. */
    private static final double MARGINE = 0.5;

    private final Mondo m;

    // video
    private String video = "";
    private double durata, posizione, velocita = 1;
    private long posizioneAlle;
    private boolean inRiproduzione;
    private List<Segmenti.Tratto> tratti = Collections.emptyList();
    private String trattiDi = "";
    private Object timerTratto;

    // pubblicita'
    private boolean pubblicita;
    private String videoDopo = "";
    private double riprendiDa;
    private long iniziataAlle, primaAlle, ultimoSegnale, ultimoSalta = -10_000;
    private Object timerRicarica, timerGuardia;
    /** Quelle gia' viste in questa interruzione: YouTube ne mette spesso due diverse di fila. */
    private final Set<String> serie = new HashSet<>();

    // ricarica
    private boolean ricaricando, spostato;
    private long ultimaRicarica = -1_000_000;
    private Object timerVerifica;
    private final ArrayDeque<Long> ricariche = new ArrayDeque<>();
    private long attesa, minimo;
    private int successi;
    private Object timerEsito;

    // audio
    private boolean mutoNostro, muto;
    private int volume = 100, volumeBuono = 100;

    private boolean eraShort;

    Logica(Mondo m) {
        this.m = m;
        attesa = numero(m.leggi("pausa"), ATTESA_INIZIALE);
        minimo = numero(m.leggi("pausaMinima"), ATTESA_MINIMA);
        mutoNostro = "1".equals(m.leggi("muto"));
    }

    private static long numero(String s, long predefinito) {
        try {
            return Math.max(ATTESA_MINIMA, Math.min(ATTESA_MASSIMA, Long.parseLong(s)));
        } catch (NumberFormatException e) {
            return predefinito;
        }
    }

    long attesa() { return attesa; }

    boolean inPubblicita() { return pubblicita; }

    // ---------- eventi ----------

    void evento(String tipo, Map<String, Object> d) {
        switch (tipo) {
            case "nowPlaying": nuovoVideo(d); stato(d); break;
            case "onStateChange": stato(d); break;
            case "adPlaying": segnalePubblicita(d, true); break;
            case "onAdStateChange":
                if ("0".equals(Json.testo(d, "adState"))) {
                    if (!ricaricando) finePubblicita(); // durante la ricarica decide verifica()
                } else if (!Json.testo(d, "adState").isEmpty()) {
                    segnalePubblicita(d, false);
                }
                break;
            case "onVolumeChanged": volumeCambiato(d); break;
            case "onPlaybackSpeedChanged":
                congelaPosizione();
                velocita = Math.max(0.1, Json.numero(d, "playbackSpeed", 1));
                programmaTratto();
                break;
            case "autoplayUpNext": break;
            case "onAutoplayModeChanged":
                if ("DISABLED".equals(d.get("autoplayMode"))) m.comando("setAutoplayMode", "autoplayMode", "ENABLED");
                break;
            case "loungeScreenDisconnected":
                // succede quando si apre uno Short: al ritorno va rimesso in riproduzione
                eraShort = "disconnectedByUserScreenInitiated".equals(d.get("reason"));
                scollegato();
                break;
            case "onSubtitlesTrackChanged":
                if (eraShort) {
                    eraShort = false;
                    String v = Json.testo(d, "videoId");
                    if (!v.isEmpty()) m.comando("setPlaylist", "videoId", v);
                }
                break;
            default: break;
        }
    }

    /** Il collegamento e' finito: niente timer in sospeso su un video che non c'e' piu'. */
    void scollegato() {
        timerRicarica = ferma(timerRicarica);
        timerVerifica = ferma(timerVerifica);
        timerGuardia = ferma(timerGuardia);
        timerTratto = ferma(timerTratto);
        ricaricando = false;
        pubblicita = false;
        inRiproduzione = false;
    }

    private Object ferma(Object timer) {
        if (timer != null) m.annulla(timer);
        return null;
    }

    private void nuovoVideo(Map<String, Object> d) {
        String v = Json.testo(d, "videoId");
        if (v.isEmpty()) return;
        if (!v.equals(video)) {
            video = v;
            durata = posizione = 0;
            posizioneAlle = m.ora();
            inRiproduzione = false;
        }
        double dur = Json.numero(d, "duration", 0);
        if (dur > 0 && !IN_PUBBLICITA.equals(Json.testo(d, "state")) && !pubblicita) durata = dur;
        servonoTratti(v);
    }

    private void stato(Map<String, Object> d) {
        double dur = Json.numero(d, "duration", 0), pos = Json.numero(d, "currentTime", -1);
        String st = Json.testo(d, "state");
        if (IN_PUBBLICITA.equals(st)) {
            if (pubblicita) ultimoSegnale = m.ora();
            return;
        }
        boolean suona = "1".equals(st);
        // quando si cambia o ricarica un video arriva ancora un ultimo evento di quello di prima
        boolean residuo = d.containsKey("loadedTime") && Json.numero(d, "loadedTime", 1) == 0
                && Json.numero(d, "seekableEndTime", 1) == 0;
        if (residuo && suona && inRiproduzione && dur > 0 && Math.abs(dur - durata) >= 1.5) {
            // la pubblicita' ha gia' preso lo schermo: l'annuncio vero arriva oltre mezzo secondo dopo
            congelaPosizione();
            inRiproduzione = false;
        }
        if (pos < 0 || dur <= 0 || residuo) return;
        // 1 vuol dire sempre "video in riproduzione"; gli altri stati valgono anche per le
        // pubblicita', che si riconoscono dalla durata diversa
        if (suona) durata = dur;
        else if (Math.abs(dur - durata) >= 1.5) return;
        posizione = pos;
        posizioneAlle = m.ora();
        inRiproduzione = suona;
        if (suona && ricaricando) {
            // se il punto e' gia' giusto l'audio torna subito; per correggerlo si aspetta che il video sia avviato
            if (!puntoSbagliato()) verifica();
            else if (timerVerifica == null) timerVerifica = m.dopo(300, this::verifica);
        } else if (suona) {
            finePubblicita();
            audio(true);
        } else if (ricaricando && !spostato && Json.numero(d, "seekableEndTime", 0) > 0 && puntoSbagliato()) {
            // YouTube sta caricando dal suo ultimo punto salvato, circa 20 secondi indietro:
            // correggere ora evita di caricare il video due volte
            spostato = true;
            m.annota(String.format(Locale.ROOT, "Carica da %.1fs: lo sposto a %.1fs", pos, riprendiDa));
            m.comando("seekTo", "newTime", secondi(riprendiDa));
        }
        programmaTratto();
    }

    private double posizioneOra() {
        return posizione + (inRiproduzione ? (m.ora() - posizioneAlle) / 1000.0 * velocita : 0);
    }

    private void congelaPosizione() {
        posizione = posizioneOra();
        posizioneAlle = m.ora();
    }

    // ---------- pubblicita' ----------

    private void segnalePubblicita(Map<String, Object> d, boolean inizio) {
        long ora = m.ora();
        // eco della pubblicita' appena chiusa: rimetterebbe il muto a video ripartito
        if (!inizio && !pubblicita && ora - ultimaRicarica < RICOMPARSA) return;
        ultimoSegnale = ora;
        if (inizio) {
            String c = Json.testo(d, "contentVideoId");
            videoDopo = c.isEmpty() ? video : c;
            servonoTratti(videoDopo);
            boolean ricomparsa = ricaricando || ora - ultimaRicarica < RICOMPARSA;
            if (!pubblicita || ricaricando) {
                iniziataAlle = ora;
                // dopo una nostra ricarica YouTube riparte da un punto vecchio: vale quello gia' salvato
                if (!ricomparsa) {
                    riprendiDa = videoDopo.equals(video) ? Math.max(0, posizioneOra() - MARGINE) : 0;
                    primaAlle = ora;
                    serie.clear();
                }
                timerRicarica = ferma(timerRicarica);
            }
            boolean nuova = serie.add(Json.testo(d, "adVideoId"));
            if (ricomparsa) {
                if (nuova && serie.size() < 3) m.annota("Seconda pubblicita' della serie");
                else nonBastata();
            }
            ricaricando = false;
            timerVerifica = ferma(timerVerifica);
            pubblicita = true;
            inRiproduzione = false;
            timerTratto = ferma(timerTratto);
            if (timerRicarica == null) timerRicarica = m.dopo(attesa, this::ricarica);
        }
        if (timerGuardia == null) timerGuardia = m.dopo(3000, this::guardia);
        if (ricaricando) return;
        audio(false);
        if ("true".equals(Json.testo(d, "isSkipEnabled")) && ora - ultimoSalta > 1000) {
            ultimoSalta = ora;
            m.annota("Pubblicita' saltabile: premo Salta");
            m.comando("skipAd");
        }
    }

    private void finePubblicita() {
        if (!pubblicita) return;
        pubblicita = false;
        timerRicarica = ferma(timerRicarica);
        audio(true);
        m.annota(String.format(Locale.ROOT, "Pubblicita' finita dopo %.1fs", (m.ora() - iniziataAlle) / 1000.0));
    }

    private void ricarica() {
        timerRicarica = null;
        if (!pubblicita) return;
        long ora = m.ora();
        while (!ricariche.isEmpty() && ora - ricariche.peekFirst() > FINESTRA_RICARICHE) ricariche.pollFirst();
        if (ricariche.size() >= MAX_RICARICHE || videoDopo.isEmpty()) {
            m.annota("Ricarica non tentata: troppe in poco tempo o video sconosciuto");
            return;
        }
        double da = videoDopo.equals(video) ? riprendiDa : 0;
        if (da > 0 && durata > 0 && da > durata - 3) {
            m.annota("Pubblicita' a fine video: nessuna ricarica");
            return;
        }
        ricariche.addLast(ora);
        ultimaRicarica = ora;
        ricaricando = true;
        spostato = false;
        m.annota(String.format(Locale.ROOT, "Ricarico dopo %.1fs, riprendo da %.0fs", (ora - iniziataAlle) / 1000.0, da));
        if (da > 3) m.comando("setPlaylist", "videoId", videoDopo, "currentTime", secondi(da));
        else m.comando("setPlaylist", "videoId", videoDopo);
        timerVerifica = ferma(timerVerifica);
        final long questa = ultimaRicarica;
        m.dopo(RICARICA_PERSA, () -> { if (ricaricando && ultimaRicarica == questa) verifica(); });
    }

    private boolean puntoSbagliato() {
        return riprendiDa > 3 && videoDopo.equals(video) && Math.abs(posizioneOra() - riprendiDa) > 1.5;
    }

    /** Il video e' ripartito: controlla il punto, ridai l'audio. */
    private void verifica() {
        timerVerifica = ferma(timerVerifica);
        if (!ricaricando) return;
        ricaricando = false;
        double adesso = posizioneOra();
        boolean corretta = inRiproduzione && puntoSbagliato();
        if (corretta) {
            m.annota(String.format(Locale.ROOT, "Ripartito da %.1fs invece di %.1fs: correggo", adesso, riprendiDa));
            m.comando("seekTo", "newTime", secondi(riprendiDa));
            posizione = riprendiDa;
            posizioneAlle = m.ora();
        }
        pubblicita = false;
        audio(true);
        programmaTratto();
        m.annota(String.format(Locale.ROOT, "Pubblicita' chiusa in %.1fs (attesa %.1fs%s)",
                (m.ora() - primaAlle) / 1000.0, attesa / 1000.0, corretta ? ", punto corretto" : ""));
        ferma(timerEsito);
        timerEsito = m.dopo(RICOMPARSA, this::bastata);
    }

    /** La ricarica ha funzionato: dopo un po' di successi prova ad aspettare meno. */
    private void bastata() {
        timerEsito = null;
        successi++;
        if (attesa <= minimo && successi >= SUCCESSI_PER_RIPROVARE && minimo > ATTESA_MINIMA) {
            minimo = Math.max(ATTESA_MINIMA, minimo - PASSO); // forse quella volta era solo un'altra pubblicita'
            m.scrivi("pausaMinima", String.valueOf(minimo));
        }
        if (successi < SUCCESSI_PER_SCENDERE || attesa <= minimo) return;
        successi = 0;
        attesa = Math.max(minimo, attesa - PASSO);
        m.scrivi("pausa", String.valueOf(attesa));
        m.annota(String.format(Locale.ROOT, "Va bene: la prossima volta aspetto %.1fs", attesa / 1000.0));
    }

    /** Troppo presto: aspetta di piu' e per un pezzo non scendere piu' fin li'. */
    private void nonBastata() {
        timerEsito = ferma(timerEsito);
        successi = 0;
        minimo = Math.min(3000, Math.max(minimo, attesa + PASSO));
        attesa = Math.min(ATTESA_MASSIMA, attesa + 2 * PASSO);
        m.scrivi("pausa", String.valueOf(attesa));
        m.scrivi("pausaMinima", String.valueOf(minimo));
        m.annota(String.format(Locale.ROOT, "Pubblicita' ricomparsa: attesa portata a %.1fs", attesa / 1000.0));
    }

    /** YouTube a volte non avvisa che la pubblicita' e' finita. */
    private void guardia() {
        timerGuardia = null;
        if (!pubblicita && !mutoNostro) return;
        if (m.ora() - ultimoSegnale > 15_000 && !ricaricando) {
            m.annota("Nessun segnale da 15s: la considero finita");
            finePubblicita();
            audio(true);
            return;
        }
        timerGuardia = m.dopo(3000, this::guardia);
    }

    // ---------- audio ----------

    private void volumeCambiato(Map<String, Object> d) {
        volume = (int) Json.numero(d, "volume", volume);
        muto = "true".equals(Json.testo(d, "muted"));
        if (!muto && volume >= 10) volumeBuono = volume;
        if (muto && mutoNostro && !pubblicita) m.dopo(3000, () -> { if (!pubblicita) audio(true); });
    }

    /** Toglie il muto solo se l'abbiamo messo noi: altrimenti comparirebbe la barra del volume. */
    private void audio(boolean acceso) {
        if (acceso) {
            if (!mutoNostro) return;
            segnaMuto(false);
            if (volume < 10) volume = volumeBuono; // YouTube abbassa l'audio prima della pubblicita'
        } else {
            if (muto) return; // gia' muto: da noi, oppure da chi guarda e allora resta com'e'
            segnaMuto(true);
        }
        muto = !acceso;
        m.comando("setVolume", "volume", String.valueOf(volume), "muted", String.valueOf(muto));
    }

    /** Salvato su disco: se l'app viene chiusa durante una pubblicita', l'audio torna al riavvio. */
    private void segnaMuto(boolean si) {
        mutoNostro = si;
        m.scrivi("muto", si ? "1" : "0");
    }

    // ---------- parti sponsorizzate ----------

    private void servonoTratti(String v) {
        if (v.isEmpty() || v.equals(trattiDi)) return;
        trattiDi = v;
        tratti = Collections.emptyList();
        m.chiediTratti(v);
    }

    void tratti(String v, List<Segmenti.Tratto> l) {
        if (!v.equals(trattiDi)) return;
        tratti = l;
        programmaTratto();
    }

    private void programmaTratto() {
        timerTratto = ferma(timerTratto);
        if (!inRiproduzione || pubblicita || ricaricando || !video.equals(trattiDi)) return;
        double p = posizioneOra();
        for (final Segmenti.Tratto t : tratti) {
            boolean dallInizio = p < 1 && t.inizio <= p && p < t.fine;
            if (!dallInizio && t.inizio <= p) continue; // chi torna dentro un tratto lo vuole vedere
            long fra = dallInizio ? 0 : (long) ((t.inizio - p) / velocita * 1000);
            timerTratto = m.dopo(fra, () -> {
                timerTratto = null;
                m.annota(String.format(Locale.ROOT, "Salto parte sponsorizzata: %.0fs -> %.0fs", t.inizio, t.fine));
                m.comando("seekTo", "newTime", secondi(t.fine));
                m.ringrazia(t);
            });
            return;
        }
    }

    private static String secondi(double s) { return String.format(Locale.ROOT, "%.2f", s); }
}
