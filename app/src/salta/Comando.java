package salta;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Comandi dal computer, con "adb shell am broadcast". Il manifest lo riserva a chi ha il permesso
 * DUMP, cioe' alla shell di ADB: le altre app della TV non possono usarlo.
 */
public final class Comando extends BroadcastReceiver {
    @Override public void onReceive(final Context c, final Intent i) {
        final Motore m = Motore.prendi(c);
        final String azione = String.valueOf(i.getAction());
        final PendingResult esito = goAsync();
        new Thread(() -> {
            try {
                esito.setResultData(esegui(m, azione, i));
            } finally {
                esito.finish();
            }
        }, "comando").start();
    }

    private static String esegui(Motore m, String azione, Intent i) {
        switch (azione) {
            case "salta.STATO":
                return "\n" + m.riassunto() + "\n--- diario\n" + m.registro.ultime(i.getIntExtra("righe", 25));
            case "salta.COLLEGA": {
                String codice = i.getStringExtra("codice");
                return codice != null && m.abbina(codice) ? "COLLEGA_OK" : "COLLEGA_FALLITO: codice sbagliato o scaduto";
            }
            case "salta.SCHERMO": {
                // codice permanente gia' noto, per passare da un'altra installazione
                String id = i.getStringExtra("id");
                if (id == null || !id.matches("[A-Za-z0-9_-]{10,100}")) return "SCHERMO_FALLITO";
                m.schermo(id);
                return "SCHERMO_OK";
            }
            case "salta.DIAGNOSI":
                m.diagnosi(i.getBooleanExtra("attiva", false));
                return "DIAGNOSI " + (m.diagnosi ? "attiva (dal prossimo avvio di YouTube)" : "spenta");
            default: return "Azione sconosciuta";
        }
    }
}
