package salta;

import android.content.ComponentName;
import android.content.Context;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.List;

/**
 * Il punto di aggancio ad Android. Il sistema avvia e tiene vivo da solo chi ha l'accesso alle
 * notifiche, anche dopo un riavvio. Delle notifiche non si legge nulla: serve soltanto
 * l'elenco delle app che stanno riproducendo, per sapere quando c'e' YouTube.
 */
public final class Ascolto extends NotificationListenerService
        implements MediaSessionManager.OnActiveSessionsChangedListener {
    private static final String YOUTUBE = "com.google.android.youtube.tv";

    private MediaSessionManager sessioni;
    private MediaController spiato;

    @Override public void onListenerConnected() {
        sessioni = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
        ComponentName io = new ComponentName(this, Ascolto.class);
        sessioni.removeOnActiveSessionsChangedListener(this);
        sessioni.addOnActiveSessionsChangedListener(this, io);
        Motore.prendi(this).annota("App avviata");
        onActiveSessionsChanged(sessioni.getActiveSessions(io));
    }

    @Override public void onListenerDisconnected() {
        if (sessioni != null) sessioni.removeOnActiveSessionsChangedListener(this);
        requestRebind(new ComponentName(this, Ascolto.class));
    }

    @Override public void onActiveSessionsChanged(List<MediaController> attive) {
        MediaController trovata = null;
        if (attive != null) {
            for (MediaController c : attive) if (YOUTUBE.equals(c.getPackageName())) trovata = c;
        }
        Motore m = Motore.prendi(this);
        m.youtube(trovata != null);
        if (spiato != null) spiato.unregisterCallback(spia);
        spiato = m.diagnosi ? trovata : null;
        if (spiato != null) spiato.registerCallback(spia);
    }

    /** Solo in diagnosi: cosa racconta YouTube ad Android durante una pubblicita'. */
    private final MediaController.Callback spia = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState s) {
            if (s == null) return;
            Motore.prendi(Ascolto.this).annota("  [android] stato=" + s.getState() + " pos=" + s.getPosition()
                    + " azioni=" + s.getActions());
        }

        @Override public void onMetadataChanged(MediaMetadata d) {
            if (d == null) return;
            Motore.prendi(Ascolto.this).annota("  [android] durata=" + d.getLong(MediaMetadata.METADATA_KEY_DURATION)
                    + " titolo=" + d.getString(MediaMetadata.METADATA_KEY_TITLE));
        }
    };

    @Override public void onNotificationPosted(StatusBarNotification n) { /* non ci interessano */ }

    @Override public void onNotificationRemoved(StatusBarNotification n) { /* non ci interessano */ }
}
