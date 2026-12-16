package salta;

import com.sun.net.httpserver.HttpServer;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Prove senza TV: la logica con un orologio finto, il collegamento con un finto YouTube locale. */
public final class Prove {
    static int fatte, fallite;

    static void verifica(String cosa, boolean ok) {
        fatte++;
        if (!ok) { fallite++; System.out.println("FALLITA: " + cosa); }
    }

    static final class Finto implements Logica.Mondo {
        static final class T { long quando; int n; Runnable r; }
        long ora = 1_000_000;
        int n;
        final PriorityQueue<T> timer = new PriorityQueue<>((a, b) -> a.quando != b.quando ? Long.compare(a.quando, b.quando) : a.n - b.n);
        final List<String> comandi = new ArrayList<>();
        final Map<String, String> memoria = new HashMap<>();
        final List<String> note = new ArrayList<>();
        Logica l;

        Finto(String... mem) {
            memoria.put("pausa", "3000");
            for (int i = 0; i < mem.length; i += 2) memoria.put(mem[i], mem[i + 1]);
            l = new Logica(this);
        }

        public long ora() { return ora; }
        public Object dopo(long ms, Runnable r) { T t = new T(); t.quando = ora + Math.max(0, ms); t.n = n++; t.r = r; timer.add(t); return t; }
        public void annulla(Object t) { timer.remove(t); }
        public void comando(String nome, String... kv) { comandi.add(nome + Arrays.toString(kv)); }
        public void chiediTratti(String v) { }
        public void ringrazia(Segmenti.Tratto t) { }
        public String leggi(String k) { return memoria.getOrDefault(k, ""); }
        public void scrivi(String k, String v) { memoria.put(k, v); }
        public void annota(String t) { note.add(t); }

        void passa(long ms) {
            long fine = ora + ms;
            while (!timer.isEmpty() && timer.peek().quando <= fine) { T t = timer.poll(); ora = t.quando; t.r.run(); }
            ora = fine;
        }

        void ev(String tipo, String... kv) {
            Map<String, Object> m = new LinkedHashMap<>();
            for (int i = 0; i < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
            l.evento(tipo, m);
        }

        void video(String id, double pos) {
            ev("nowPlaying", "videoId", id, "duration", "1000", "currentTime", "" + pos, "state", "1", "loadedTime", "9");
        }

        void pubblicita(String id) { ev("adPlaying", "contentVideoId", id, "isSkipEnabled", "false", "duration", "30"); }

        void suona(double pos) {
            ev("onStateChange", "duration", "1000", "currentTime", "" + pos, "state", "1", "loadedTime", "12", "seekableEndTime", "1000");
        }

        long conta(String inizio) { return comandi.stream().filter(c -> c.startsWith(inizio)).count(); }
        String ultimo(String inizio) { String r = ""; for (String c : comandi) if (c.startsWith(inizio)) r = c; return r; }
    }

    static void logica() {
        Finto f = new Finto();
        f.video("A", 100);
        f.passa(10_000);
        f.pubblicita("A");
        verifica("muto subito", f.ultimo("setVolume").contains("true"));
        f.passa(2_900);
        verifica("non ricarica prima dell'attesa", f.conta("setPlaylist") == 0);
        f.passa(200);
        verifica("ricarica dal punto giusto", f.ultimo("setPlaylist").equals("setPlaylist[videoId, A, currentTime, 109.50]"));
        f.ev("onStateChange", "duration", "1000", "currentTime", "90", "state", "1", "loadedTime", "0", "seekableEndTime", "0");
        f.passa(500);
        verifica("ignora l'evento residuo", f.ultimo("setVolume").contains("true"));
        f.ev("onAdStateChange", "adState", "0");
        f.suona(89);
        f.passa(400);
        verifica("corregge il punto", f.ultimo("seekTo").equals("seekTo[newTime, 109.50]"));
        verifica("ridà l'audio", f.ultimo("setVolume").contains("false"));
        f.ev("onAdStateChange", "adState", "1081");
        verifica("l'eco non rimette il muto", f.ultimo("setVolume").contains("false"));
        verifica("un muto e un audio", f.conta("setVolume") == 2);

        f = new Finto();
        f.video("A", 100);
        f.pubblicita("A");
        f.passa(3_000);
        f.suona(100.2);
        f.passa(400);
        verifica("punto gia' giusto: nessuna correzione", f.conta("seekTo") == 0);

        // impara: due successi, mezzo secondo in meno
        f = new Finto();
        double p = 100;
        for (int i = 0; i < 2; i++) {
            f.video("A", p);
            f.pubblicita("A");
            f.passa(3_000);
            f.suona(p);
            f.passa(200_000);
            p += 200;
        }
        verifica("scende a 2,5s", f.l.attesa() == 2500 && "2500".equals(f.memoria.get("pausa")));

        // ricomparsa: sale e non scende piu' fin li'
        f = new Finto("pausa", "1500");
        f.video("A", 100);
        f.pubblicita("A");
        f.passa(1_500);
        f.passa(1_500);
        f.pubblicita("A");
        verifica("sale a 2,5s", f.l.attesa() == 2500 && "2000".equals(f.memoria.get("pausaMinima")));
        f.passa(2_500);
        verifica("ricarica di nuovo dallo stesso punto", f.conta("setPlaylist") == 2
                && f.ultimo("setPlaylist").contains("99.50"));
        f.suona(80);
        f.passa(400);
        verifica("punto originale dopo due ricariche", f.ultimo("seekTo").contains("99.50"));

        // due pubblicita' diverse di fila (15/12): e' una serie, l'attesa non c'entra
        f = new Finto("pausa", "1000");
        f.ev("nowPlaying", "videoId", "V", "state", "1", "currentTime", "500", "duration", "1000", "loadedTime", "560", "seekableEndTime", "1000");
        f.ev("adPlaying", "adVideoId", "X", "contentVideoId", "V", "duration", "15");
        f.passa(4_000);
        f.ev("adPlaying", "adVideoId", "Y", "contentVideoId", "V", "duration", "12");
        verifica("una serie non allunga l'attesa", f.l.attesa() == 1000);
        f.passa(1_000);
        f.suona(499.6);
        verifica("chiude anche la seconda", f.conta("setPlaylist") == 2 && f.ultimo("setPlaylist").contains("499.50")
                && f.ultimo("setVolume").contains("false"));
        f.ev("adPlaying", "adVideoId", "Y", "contentVideoId", "V", "duration", "12");
        verifica("la stessa che ricompare invece si'", f.l.attesa() == 2000);

        // limite
        f = new Finto("pausa", "500");
        f.video("A", 100);
        for (int i = 0; i < 8; i++) { f.pubblicita("A"); f.passa(6_500); }
        verifica("al massimo 5 ricariche in 2 minuti", f.conta("setPlaylist") == 5);

        // a fine video
        f = new Finto();
        f.video("A", 998.5);
        f.pubblicita("A");
        f.passa(4_000);
        verifica("a fine video non ricarica", f.conta("setPlaylist") == 0);

        // saltabile
        f = new Finto();
        f.video("A", 50);
        f.ev("adPlaying", "contentVideoId", "A", "isSkipEnabled", "true");
        verifica("preme Salta", f.conta("skipAd") == 1);
        f.ev("onAdStateChange", "adState", "0");
        f.passa(5_000);
        verifica("finita da sola: niente ricarica", f.conta("setPlaylist") == 0 && f.ultimo("setVolume").contains("false"));

        // fine mai arrivata
        f = new Finto();
        f.ev("onAdStateChange", "adState", "1");
        f.passa(30_000);
        verifica("muto tolto senza segnale di fine", f.ultimo("setVolume").contains("false"));

        // muto di chi guarda
        f = new Finto();
        f.video("A", 50);
        f.ev("onVolumeChanged", "volume", "40", "muted", "true");
        f.pubblicita("A");
        f.passa(3_000);
        f.suona(50);
        f.passa(60_000);
        verifica("non tocca il muto di chi guarda", f.conta("setVolume") == 0);

        // muto rimasto da una chiusura improvvisa
        f = new Finto("muto", "1");
        f.ev("onVolumeChanged", "volume", "40", "muted", "true");
        f.passa(4_000);
        verifica("ripara il muto rimasto", f.ultimo("setVolume").equals("setVolume[volume, 40, muted, false]"));

        // video che inizia con la pubblicita'
        f = new Finto();
        f.ev("nowPlaying", "videoId", "B", "duration", "0", "currentTime", "0", "state", "3");
        f.pubblicita("B");
        f.passa(3_000);
        verifica("all'inizio riparte da capo", f.ultimo("setPlaylist").equals("setPlaylist[videoId, B]"));
        f.passa(26_000);
        verifica("audio di nuovo acceso anche senza conferma", f.ultimo("setVolume").contains("false"));

        // gli eventi veri della prima pubblicita' chiusa sulla TV (15/12): la durata del video non e' ancora nota
        f = new Finto();
        f.ev("nowPlaying", "videoId", "U", "state", "3", "currentTime", "0", "duration", "0", "loadedTime", "0", "seekableEndTime", "0");
        f.ev("onStateChange", "state", "-1", "currentTime", "0", "duration", "15.041", "loadedTime", "0", "seekableEndTime", "0");
        f.ev("adPlaying", "adState", "-1", "currentTime", "0", "duration", "15.041", "contentVideoId", "U", "isSkipEnabled", "false");
        f.ev("onStateChange", "state", "1081", "currentTime", "0.113", "duration", "15.041", "loadedTime", "0", "seekableEndTime", "0");
        f.ev("onAdStateChange", "adState", "1", "currentTime", "0", "isSkipEnabled", "false");
        f.ev("nowPlaying", "videoId", "U", "state", "1081", "adState", "1", "currentTime", "1.184", "duration", "15.041", "loadedTime", "15.01", "seekableEndTime", "15.015");
        f.passa(3_000);
        f.ev("onStateChange", "state", "1081", "currentTime", "3.658", "duration", "15.041", "loadedTime", "0", "seekableEndTime", "0");
        f.ev("nowPlaying", "videoId", "U", "state", "3", "adState", "-1", "currentTime", "0", "duration", "0", "loadedTime", "0", "seekableEndTime", "0");
        f.ev("onAdStateChange", "adState", "0", "currentTime", "0", "isSkipEnabled", "false");
        f.passa(2_700);
        verifica("ancora muto mentre carica", f.conta("setVolume") == 1);
        f.ev("onStateChange", "state", "1", "currentTime", "0.472", "duration", "1453.281", "loadedTime", "13.313", "seekableEndTime", "1453.252");
        verifica("audio appena il video riparte", f.ultimo("setVolume").contains("false"));
        f.passa(60_000);
        verifica("una sola ricarica, nessuno spostamento", f.conta("setPlaylist") == 1 && f.conta("seekTo") == 0);

        // eventi veri a meta' video (15/12): YouTube carica da 2525 invece che da 2547
        f = new Finto();
        f.ev("nowPlaying", "videoId", "V", "state", "1", "currentTime", "2547", "duration", "3050.521", "loadedTime", "2560", "seekableEndTime", "3050.4");
        f.ev("onStateChange", "state", "1", "currentTime", "0", "duration", "15", "loadedTime", "0", "seekableEndTime", "0");
        f.passa(600); // il video e' gia' fermo: questo tempo non va contato
        f.ev("adPlaying", "adState", "-1", "currentTime", "0", "duration", "15.041", "contentVideoId", "V", "isSkipEnabled", "false");
        f.passa(3_000);
        f.ev("nowPlaying", "videoId", "V", "state", "3", "adState", "-1", "currentTime", "0", "duration", "0", "loadedTime", "0", "seekableEndTime", "0");
        f.ev("onAdStateChange", "adState", "0");
        f.ev("onStateChange", "state", "-1", "currentTime", "2547", "duration", "3050.521", "loadedTime", "0", "seekableEndTime", "0");
        verifica("non sposta prima del tempo", f.conta("seekTo") == 0);
        f.ev("onStateChange", "state", "-1", "currentTime", "2525", "duration", "3050.521", "loadedTime", "0", "seekableEndTime", "3050.4474");
        f.ev("onStateChange", "state", "3", "currentTime", "2525", "duration", "3050.521", "loadedTime", "0", "seekableEndTime", "3050.4474");
        verifica("sposta mentre carica, una volta sola", f.conta("seekTo") == 1 && f.ultimo("seekTo").contains("2546.50"));
        verifica("resta muto finche' carica", f.conta("setVolume") == 1);
        f.ev("onStateChange", "state", "1", "currentTime", "2547.1", "duration", "3050.521", "loadedTime", "2560", "seekableEndTime", "3050.4474");
        f.passa(1_000);
        verifica("ripartito al punto giusto: audio e nessun altro spostamento", f.conta("seekTo") == 1 && f.ultimo("setVolume").contains("false"));

        // eventi veri (16/12): la TV ci mette 8 secondi a eseguire la ricarica, poi carica da 1031 invece che da 1052
        f = new Finto("pausa", "500");
        f.ev("nowPlaying", "videoId", "V", "state", "1", "currentTime", "1052.55", "duration", "3050.521", "loadedTime", "1070", "seekableEndTime", "3050.4");
        f.ev("adPlaying", "adVideoId", "X", "contentVideoId", "V", "duration", "12.381", "isSkipEnabled", "false");
        f.passa(8_800);
        f.ev("onStateChange", "state", "1081", "currentTime", "7.719", "duration", "12.381", "loadedTime", "0", "seekableEndTime", "0");
        f.ev("nowPlaying", "videoId", "V", "state", "3", "adState", "-1", "currentTime", "0", "duration", "0", "loadedTime", "0", "seekableEndTime", "0");
        f.ev("onAdStateChange", "adState", "0");
        f.passa(1_100);
        f.ev("onStateChange", "state", "-1", "currentTime", "1052", "duration", "3050", "loadedTime", "0", "seekableEndTime", "0");
        f.ev("onStateChange", "state", "-1", "currentTime", "1031", "duration", "3050.521", "loadedTime", "1031", "seekableEndTime", "3050.4474");
        verifica("TV lenta: sposta lo stesso al punto giusto", f.ultimo("seekTo").contains("1052.05"));
        verifica("TV lenta: muto finche' non riparte", f.conta("setVolume") == 1);
        f.passa(3_000);
        f.ev("adPlaying", "adVideoId", "Y", "contentVideoId", "V", "duration", "15", "isSkipEnabled", "false");
        f.passa(500);
        verifica("TV lenta: la seconda pubblicita' non cambia il punto", f.ultimo("setPlaylist").contains("1052.05"));
        f.ev("onStateChange", "state", "1", "currentTime", "1052.1", "duration", "3050.521", "loadedTime", "1060", "seekableEndTime", "3050.4474");
        verifica("TV lenta: audio alla ripartenza", f.ultimo("setVolume").contains("false"));
        // video ripartito da solo, senza avviso di fine pubblicita'
        f = new Finto();
        f.video("A", 50);
        f.pubblicita("A");
        f.passa(1_000);
        f.suona(50);
        f.passa(5_000);
        verifica("video gia' ripartito: niente ricarica", f.conta("setPlaylist") == 0);

        // chiusura di YouTube a meta'
        f = new Finto();
        f.video("A", 100);
        f.pubblicita("A");
        f.passa(1_000);
        f.ev("loungeScreenDisconnected");
        f.passa(10_000);
        verifica("scollegato: nessuna ricarica", f.conta("setPlaylist") == 0);

        // tratti
        f = new Finto();
        f.video("A", 10);
        f.l.tratti("A", Collections.singletonList(new Segmenti.Tratto(20, 35, "x")));
        f.passa(9_900);
        verifica("non salta in anticipo", f.conta("seekTo") == 0);
        f.passa(200);
        verifica("salta il tratto", f.ultimo("seekTo").equals("seekTo[newTime, 35.00]"));
        f.comandi.clear();
        f.suona(25);
        f.passa(60_000);
        verifica("chi torna dentro lo vede", f.conta("seekTo") == 0);
        f.ev("onPlaybackSpeedChanged", "playbackSpeed", "2");
        f.suona(10);
        f.passa(5_100);
        verifica("tiene conto della velocita'", f.conta("seekTo") == 1);
    }

    static void json() {
        Map<String, Object> m = Json.mappa(Json.leggi(" {\"a\":[1,-2.5e1,true,null,\"x\\\"\\u00e8\\n\"],\"b\":{}} "));
        verifica("json", m.get("a").equals(Arrays.asList(1.0, -25.0, true, null, "x\"è\n")) && Json.mappa(m.get("b")).isEmpty());
        for (String s : new String[] {"", "{", "[1,", "{\"a\"}", "[1]x", "\"a", "tru", "\"\\u12"}) {
            boolean errore = false;
            try { Json.leggi(s); } catch (IllegalArgumentException e) { errore = true; }
            verifica("json rifiuta: " + s, errore);
        }
        List<Segmenti.Tratto> t = Segmenti.estrai("[{\"videoID\":\"altro\",\"segments\":[{\"segment\":[1,9],\"UUID\":\"z\"}]},"
                + "{\"videoID\":\"A\",\"segments\":[{\"segment\":[50,60],\"UUID\":\"c\"},{\"segment\":[10,20],\"UUID\":\"a\"},"
                + "{\"segment\":[20.5,30],\"UUID\":\"b\"},{\"segment\":[90,90.5],\"UUID\":\"d\"}]}]", "A");
        verifica("tratti uniti, ordinati e senza quelli corti", t.size() == 2 && t.get(0).inizio == 10 && t.get(0).fine == 30
                && t.get(0).id.size() == 2 && t.get(1).inizio == 50);
    }

    static String blocco(String s) { return s.length() + "\n" + s; }

    static void collegamento() throws Exception {
        final List<String> richieste = Collections.synchronizedList(new ArrayList<>());
        final int[] ascolti = {0};
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.setExecutor(Executors.newCachedThreadPool());
        s.createContext("/", x -> {
            String q = String.valueOf(x.getRequestURI().getRawQuery()), corpo = new String(x.getRequestBody().readAllBytes(), "UTF-8");
            richieste.add(x.getRequestMethod() + " " + x.getRequestURI().getPath() + " " + q + " | " + corpo);
            String r;
            boolean resta = false;
            int codice = 200;
            if (x.getRequestURI().getPath().endsWith("get_lounge_token_batch")) {
                r = "{\"screens\":[{\"screenId\":\"s\",\"loungeToken\":\"tok+1\"}]}";
            } else if (x.getRequestMethod().equals("GET")) {
                int n = ++ascolti[0];
                if (n == 1) r = blocco("[[3,[\"onVolumeChanged\",{\"volume\":\"70\",\"muted\":\"false\",\"nota\":\"perché\"}]]]\n") + blocco("[[4,[\"noop\"]]]\n");
                else if (n == 2) { r = blocco("[[5,[\"nowPlaying\",{\"videoId\":\"A\"}]]\n,[6,[\"autoplayUpNext\"]]]\n"); resta = true; }
                else if (n == 3) { r = "Unknown SID"; codice = 400; }
                else { r = ""; resta = true; }
            } else if (corpo.contains("req0__sc")) {
                r = "ok";
            } else {
                r = blocco("[[0,[\"c\",\"SID1\",\"\",8]],[1,[\"S\",\"GS1\"]],[2,[\"loungeStatus\",{\"devices\":\"[]\"}]]]\n");
            }
            byte[] b = r.getBytes("UTF-8");
            x.sendResponseHeaders(codice, 0);
            OutputStream o = x.getResponseBody();
            o.write(b);
            o.flush();
            if (resta) try { Thread.sleep(ascolti[0] == 2 ? 700 : 3000); } catch (InterruptedException ignorato) { }
            x.close();
        });
        s.start();
        final List<String> eventi = Collections.synchronizedList(new ArrayList<>());
        final CountDownLatch visto = new CountDownLatch(1);
        Telecomando t = new Telecomando("http://127.0.0.1:" + s.getAddress().getPort(), "schermo", new Telecomando.Ascoltatore() {
            public void evento(String tipo, Map<String, Object> d) { eventi.add(tipo + d); if (tipo.equals("nowPlaying")) visto.countDown(); }
            public void stato(String testo) { eventi.add("# " + testo); }
            public boolean continuare() { return true; }
        });
        t.accendi();
        verifica("eventi ricevuti", visto.await(5, TimeUnit.SECONDS));
        verifica("accenti nei blocchi", eventi.toString().contains("perché"));
        t.comando("setPlaylist", "videoId", "A", "currentTime", "12.50");
        t.comando("seekTo", "newTime", "3.00");
        Thread.sleep(400);
        verifica("primo comando", richieste.stream().anyMatch(r -> r.contains("RID=2") && r.contains("SID=SID1") && r.contains("loungeIdToken=tok%2B1")
                && r.endsWith("count=1&ofs=1&req0__sc=setPlaylist&req0_videoId=A&req0_currentTime=12.50")));
        verifica("secondo comando", richieste.stream().anyMatch(r -> r.contains("RID=3") && r.contains("ofs=2&req0__sc=seekTo")));
        verifica("riprende l'ascolto dal punto giusto", richieste.stream().anyMatch(r -> r.startsWith("GET") && r.contains("AID=4")));
        long prima = richieste.stream().filter(r -> r.contains("pairing_type")).count();
        verifica("un solo collegamento per piu' ascolti", prima == 1);
        Thread.sleep(1500);
        verifica("sessione scaduta: si ricollega", richieste.stream().filter(r -> r.contains("pairing_type")).count() == 2);
        t.spegni();
        Thread.sleep(300);
        int n = richieste.size();
        verifica("saluta quando si spegne", richieste.stream().anyMatch(r -> r.contains("TYPE=terminate")));
        Thread.sleep(1500);
        verifica("spento resta spento", richieste.size() == n);
        s.stop(0);
    }

    public static void main(String[] a) throws Exception {
        json();
        logica();
        collegamento();
        System.out.println(fatte - fallite + " prove riuscite su " + fatte);
        System.exit(fallite == 0 ? 0 : 1);
    }
}
