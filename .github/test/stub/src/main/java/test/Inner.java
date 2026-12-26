package test;
import android.app.*;
import android.graphics.drawable.Icon;
import android.media.session.*;
import android.os.Bundle;
import android.widget.TextView;
/** A pretend app inside the pretend container. "Music" shares a session, "Nota" only a media notification. */
public class Inner extends Activity {
    static MediaSession s, kids; static int n = 5;
    static void state(int st, long at) { s.setPlaybackState(new PlaybackState.Builder().setState(st, at, 1f).setActions(823).build()); }
    @Override protected void onCreate(Bundle b) { super.onCreate(b); String app = getIntent().getStringExtra("app"); if (app == null) app = "YouTube Studio";
        TextView t = new TextView(this); t.setTextSize(44); t.setGravity(17); t.setTextColor(-1); t.setBackgroundColor(app.contains("Kids") ? 0xFFB71C1C : 0xFF37474F); t.setText("APP UJIAN: " + app + "\ndalam " + getApplicationInfo().loadLabel(getPackageManager())); setContentView(t);
        if (app.contains("Music") && s == null) { s = new MediaSession(this, "dalam-kotak"); Library.show(s, n); state(3, 30000);
            s.setCallback(new MediaSession.Callback() { @Override public void onSkipToNext() { Library.show(s, ++n); state(3, 0); } @Override public void onSkipToPrevious() { Library.show(s, --n); state(3, 0); } @Override public void onPause() { state(2, 42000); } @Override public void onPlay() { state(3, 42000); } }); s.setActive(true); }
        if (app.contains("Kids") && kids == null) { kids = new MediaSession(this, "kids-dalam-kotak"); kids.setMetadata(new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Episod ujian kanak-kanak").putString("android.media.metadata.ARTIST", "Saluran ujian")
                .putBitmap("android.media.metadata.ART", Box.icon("Kids")).putLong("android.media.metadata.DURATION", 300000L).build()); kids.setPlaybackState(new PlaybackState.Builder().setState(3, 1000, 1f).setActions(823).build()); kids.setActive(true); }
        if (app.contains("Nota")) { if (s != null) { s.release(); s = null; } NotificationManager m = getSystemService(NotificationManager.class); m.createNotificationChannel(new NotificationChannel("m", "Muzik", 2));
            PendingIntent p = PendingIntent.getBroadcast(this, 0, new android.content.Intent("test.key").setPackage(getPackageName()), 67108864);
            Icon[] k = { Icon.createWithResource(this, android.R.drawable.ic_media_previous), Icon.createWithResource(this, android.R.drawable.ic_media_pause), Icon.createWithResource(this, android.R.drawable.ic_media_next) }; String[] w = {"Sebelum nota", "Jeda nota", "Seterusnya nota"};
            Notification.Builder x = new Notification.Builder(this, "m").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Lagu dari notifikasi").setContentText("Artis notifikasi").setLargeIcon(Box.icon("Music")).setStyle(new Notification.MediaStyle());
            for (int i = 0; i < 3; i++) x.addAction(new Notification.Action.Builder(k[i], w[i], p).build()); m.notify(7, x.build()); }
    }
}
