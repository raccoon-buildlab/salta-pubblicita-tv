package salta;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Una sola pagina: stato, codice TV e ultime righe del diario. */
public final class Schermata extends Activity {
    private TextView testo;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = (int) (40 * getResources().getDisplayMetrics().density);
        l.setPadding(p, p / 2, p, p / 2);

        final EditText codice = new EditText(this);
        codice.setHint("Codice TV di 12 cifre (YouTube > Impostazioni > Collega con codice TV)");
        codice.setInputType(InputType.TYPE_CLASS_NUMBER);
        codice.setSingleLine(true);

        final Button collega = new Button(this);
        collega.setText("Collega");
        collega.setOnClickListener(v -> {
            final String c = codice.getText().toString();
            collega.setEnabled(false);
            new Thread(() -> {
                final boolean ok = Motore.prendi(this).abbina(c);
                runOnUiThread(() -> {
                    collega.setEnabled(true);
                    if (ok) codice.setText("");
                    aggiorna(ok ? "Collegato." : "Codice sbagliato o scaduto: fanne generare uno nuovo.");
                });
            }, "abbina").start();
        });

        Button accesso = new Button(this);
        accesso.setText("Accesso alle notifiche");
        accesso.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            } catch (ActivityNotFoundException e) {
                aggiorna("Questa TV non ha la pagina: l'accesso va dato dal computer, vedi le istruzioni.");
            }
        });

        testo = new TextView(this);
        testo.setTextSize(14);
        ScrollView s = new ScrollView(this);
        s.addView(testo);

        l.addView(codice);
        l.addView(collega);
        l.addView(accesso);
        l.addView(s);
        setContentView(l);
    }

    @Override protected void onResume() {
        super.onResume();
        aggiorna("");
    }

    private void aggiorna(String avviso) {
        String permessi = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        boolean accesso = permessi != null && permessi.contains(getPackageName() + "/");
        Motore m = Motore.prendi(this);
        testo.setText((avviso.isEmpty() ? "" : avviso + "\n\n")
                + "Accesso alle notifiche: " + (accesso ? "dato" : "MANCANTE, senza non puo' funzionare") + "\n"
                + m.riassunto() + "\n\n" + m.registro.ultime(15));
    }
}
