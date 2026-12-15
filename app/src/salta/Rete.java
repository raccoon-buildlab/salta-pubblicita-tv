package salta;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** Richieste HTTP con quello che c'e' gia' nel sistema. */
final class Rete {
    private Rete() {}

    static final class Risposta {
        final int codice;
        final String testo;

        Risposta(int codice, String testo) {
            this.codice = codice;
            this.testo = testo;
        }
    }

    /** "a=1&b=2" a partire da chiave, valore, chiave, valore... I valori null sono saltati. */
    static String modulo(String... kv) {
        StringBuilder b = new StringBuilder();
        try {
            for (int i = 0; i + 1 < kv.length; i += 2) {
                if (kv[i + 1] == null) continue;
                if (b.length() > 0) b.append('&');
                b.append(URLEncoder.encode(kv[i], "UTF-8")).append('=').append(URLEncoder.encode(kv[i + 1], "UTF-8"));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return b.toString();
    }

    static HttpURLConnection apri(String url, int attesaLettura) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(attesaLettura);
        c.setUseCaches(false);
        return c;
    }

    static Risposta post(String url, String corpo) throws IOException {
        HttpURLConnection c = apri(url, 12000);
        byte[] b = corpo.getBytes("UTF-8");
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        c.setFixedLengthStreamingMode(b.length);
        try (OutputStream o = c.getOutputStream()) {
            o.write(b);
        }
        return leggi(c);
    }

    static Risposta get(String url) throws IOException {
        return leggi(apri(url, 12000));
    }

    /** Legge tutto: cosi' la connessione resta aperta e il comando dopo e' piu' rapido. */
    static Risposta leggi(HttpURLConnection c) throws IOException {
        int codice = c.getResponseCode();
        InputStream in = codice >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in == null) return new Risposta(codice, "");
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[4096];
        try {
            int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
        } finally {
            in.close();
        }
        return new Risposta(codice, o.toString("UTF-8"));
    }
}
