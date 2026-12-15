package salta;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Parti sponsorizzate segnalate dagli utenti di SponsorBlock (sponsor.ajay.app). */
final class Segmenti {
    static final String BASE = "https://sponsor.ajay.app/api/";
    private static final String CATEGORIE = "[\"sponsor\",\"selfpromo\",\"intro\",\"outro\",\"interaction\"]";
    private static final double MINIMO = 1;

    static final class Tratto {
        final double inizio;
        double fine;
        final List<String> id = new ArrayList<>();

        Tratto(double inizio, double fine, String id) {
            this.inizio = inizio;
            this.fine = fine;
            this.id.add(id);
        }
    }

    private Segmenti() {}

    /** Al servizio arrivano solo le prime 4 cifre dell'impronta: non sa quale video guardi. */
    static List<Tratto> scarica(String video) throws IOException {
        Rete.Risposta r = Rete.get(BASE + "skipSegments/" + impronta(video).substring(0, 4) + "?"
                + Rete.modulo("categories", CATEGORIE, "actionType", "skip", "service", "youtube"));
        if (r.codice == 404) return Collections.emptyList();
        if (r.codice != 200) throw new IOException("SponsorBlock " + r.codice);
        return estrai(r.testo, video);
    }

    static List<Tratto> estrai(String json, String video) {
        List<Tratto> tutti = new ArrayList<>();
        for (Object o : Json.lista(Json.leggi(json))) {
            Map<String, Object> v = Json.mappa(o);
            if (!video.equals(v.get("videoID"))) continue;
            for (Object s : Json.lista(v.get("segments"))) {
                List<Object> e = Json.lista(Json.mappa(s).get("segment"));
                if (e.size() == 2 && e.get(0) instanceof Double && e.get(1) instanceof Double) {
                    tutti.add(new Tratto((Double) e.get(0), (Double) e.get(1), Json.testo(Json.mappa(s), "UUID")));
                }
            }
        }
        Collections.sort(tutti, (a, b) -> Double.compare(a.inizio, b.inizio));
        // unisce i tratti sovrapposti o a meno di un secondo l'uno dall'altro
        List<Tratto> uniti = new ArrayList<>();
        for (Tratto t : tutti) {
            Tratto prima = uniti.isEmpty() ? null : uniti.get(uniti.size() - 1);
            if (prima != null && t.inizio - prima.fine < 1) {
                prima.fine = Math.max(prima.fine, t.fine);
                prima.id.addAll(t.id);
            } else {
                uniti.add(t);
            }
        }
        List<Tratto> buoni = new ArrayList<>();
        for (Tratto t : uniti) if (t.fine - t.inizio > MINIMO) buoni.add(t);
        return buoni;
    }

    /** Avvisa chi ha segnalato il tratto che e' servito a qualcuno. */
    static void ringrazia(Tratto t) throws IOException {
        for (String id : t.id) Rete.post(BASE + "viewedVideoSponsorTime?" + Rete.modulo("UUID", id), "");
    }

    private static String impronta(String testo) {
        try {
            StringBuilder b = new StringBuilder();
            for (byte x : MessageDigest.getInstance("SHA-256").digest(testo.getBytes("UTF-8"))) {
                b.append(String.format("%02x", x));
            }
            return b.toString();
        } catch (NoSuchAlgorithmException | IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
