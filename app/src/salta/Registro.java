package salta;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.Map;

/** Diario su file, al massimo due da 64 KB. Non deve mai contenere i codici del collegamento. */
final class Registro {
    private static final long MASSIMO = 64 * 1024;

    private final File file, vecchio;
    private final SimpleDateFormat formato = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT);

    Registro(File cartella) {
        file = new File(cartella, "diario.txt");
        vecchio = new File(cartella, "diario-vecchio.txt");
    }

    synchronized void scrivi(String riga) {
        if (file.length() > MASSIMO) {
            vecchio.delete();
            file.renameTo(vecchio);
        }
        try (FileOutputStream o = new FileOutputStream(file, true)) {
            o.write((formato.format(new Date()) + " " + riga + "\n").getBytes("UTF-8"));
        } catch (IOException ignorato) {
            // senza diario si funziona lo stesso
        }
    }

    synchronized String ultime(int righe) {
        ArrayDeque<String> l = new ArrayDeque<>();
        for (File f : new File[] {vecchio, file}) {
            if (!f.exists()) continue;
            try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
                String s;
                while ((s = r.readLine()) != null) {
                    l.addLast(s);
                    if (l.size() > righe) l.removeFirst();
                }
            } catch (IOException ignorato) {
                // si mostra quello che si riesce a leggere
            }
        }
        StringBuilder b = new StringBuilder();
        for (String s : l) b.append(s).append('\n');
        return b.toString();
    }

    private static final String[] UTILI = {"state", "adState", "currentTime", "duration", "loadedTime", "seekableEndTime",
            "videoId", "contentVideoId", "adVideoId", "isSkippable", "isSkipEnabled", "muted", "volume", "cpn", "reason",
            "playbackSpeed", "autoplayMode"};

    /** Solo i campi che servono a capire i tempi. */
    static String breve(Map<String, Object> d) {
        // per capire se YouTube dice quante pubblicita' ci sono: nomi di tutti i campi
        if (d.containsKey("adVideoId")) return d.keySet() + " " + campi(d);
        return campi(d);
    }

    private static String campi(Map<String, Object> d) {
        StringBuilder b = new StringBuilder();
        for (String k : UTILI) if (d.containsKey(k)) b.append(k).append('=').append(d.get(k)).append(' ');
        return b.toString();
    }
}
