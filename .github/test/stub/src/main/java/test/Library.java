package test;
import android.media.MediaDescription;
import android.media.browse.MediaBrowser.MediaItem;
import android.media.session.MediaSession;
import android.os.Bundle;
import android.service.media.MediaBrowserService;
import java.util.*;
/** A pretend music library, only for checking the launcher on the test emulator. */
public class Library extends MediaBrowserService {
    /** Android only keeps a weak hold on a session, so without this it stops answering after a while. */
    static MediaSession held;
    @Override public void onCreate() { super.onCreate(); MediaSession s = new MediaSession(this, "stub"); held = s; setSessionToken(s.getSessionToken());
        List<MediaSession.QueueItem> q = new ArrayList<>();
        for (int i = 1; i < 30; i++) q.add(new MediaSession.QueueItem(new MediaDescription.Builder().setTitle("Giliran ujian " + i).setSubtitle("Artis " + i).build(), i));
        s.setQueue(q);
        show(s, 4);
        s.setCallback(new MediaSession.Callback() { int n = 4, st = first(); long at = 60000; boolean told;
            void put(long p) { at = p; s.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(st, p, st == 3 ? 1f : 0f).setActiveQueueItemId(n).setActions(4919).build()); }
            @Override public void onSkipToNext() { show(s, ++n); put(0); } @Override public void onSkipToPrevious() { show(s, --n); put(0); } @Override public void onSkipToQueueItem(long id) { n = (int) id; show(s, n); put(0); }
            @Override public void onPause() { st = 2; put(at); } @Override public void onPlay() { String m = android.provider.Settings.Global.getString(getContentResolver(), "ujian_mod"); android.util.Log.i("UjiMuzik", "play " + m); if ("pekak".equals(m)) return; st = "sangkut".equals(m) && !told ? 6 : 3; put(at); told = false; } @Override public void onSeekTo(long p) { told = true; put(p); } });
        if (false) s.setMetadata(new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Giliran ujian 4").putString("android.media.metadata.ARTIST", "Artis 4").putLong("android.media.metadata.DURATION", 200000).build());
        s.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(first(), 60000, first() == 3 ? 1f : 0f).setActiveQueueItemId(4).setActions(823).build());
        s.setActive(true);
        // As real players do: the same song is reported again and again, each time with a new copy of its picture, now and then without one
        final android.os.Handler h = new android.os.Handler();
        h.postDelayed(new Runnable() { int k = 0; @Override public void run() { again = ++k % 4 == 0; show(s, now); again = false; h.postDelayed(this, 1500); } }, 1500); }
    /** During the test of a long pause it comes back paused, as real players do */
    int first() { return android.provider.Settings.Global.getString(getContentResolver(), "ujian_mod") == null ? 3 : 2; }
    static int now = 4; static boolean again;
    /** A made-up cover: three coloured fields. */
    static void show(MediaSession s, int n) {
        now = n;
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(b); android.graphics.Paint p = new android.graphics.Paint();
        c.drawColor(android.graphics.Color.HSVToColor(new float[]{n * 85 % 360, .8f, .85f}));
        p.setColor(android.graphics.Color.HSVToColor(new float[]{(n * 85 + 60) % 360, .8f, .95f})); c.drawCircle(80, 90, 90, p);
        p.setColor(android.graphics.Color.HSVToColor(new float[]{(n * 85 + 180) % 360, .7f, .6f})); c.drawRect(170, 150, 300, 300, p);
        // Song 4 brings its own made-up words. Song 5 is an old carol whose words are looked up. The others have none.
        StringBuilder w = new StringBuilder(); String[] t = {"Baris ujian pertama", "Lampu malam di jalan kota", "Ini baris yang sedikit lebih panjang untuk ujian", "Pelan-pelan lagu berjalan", ""};
        for (int i = 0; i < 40; i++) w.append(String.format(Locale.US, "[%02d:%02d.00]%s\n", i * 5 / 60, i * 5 % 60, t[i % 5]));
        android.media.MediaMetadata.Builder m = new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", n == 5 ? "Silent Night" : "Giliran ujian " + n).putString("android.media.metadata.ARTIST", n == 5 ? "Bing Crosby" : "Artis " + n).putLong("android.media.metadata.DURATION", n == 5 ? 157000 : 200000); if (!again) m.putBitmap("android.media.metadata.ALBUM_ART", b);
        if (n == 4) m.putString("android.media.metadata.LYRIC", w.toString());
        s.setMetadata(m.build());
    }
    @Override public BrowserRoot onGetRoot(String p, int uid, Bundle hints) { return new BrowserRoot("root", null); }
    private MediaItem item(String id, String t, String s, int flag) { return new MediaItem(new MediaDescription.Builder().setMediaId(id).setTitle(t).setSubtitle(s).build(), flag); }
    @Override public void onLoadChildren(String id, Result<List<MediaItem>> r) {
        List<MediaItem> l = new ArrayList<>();
        if (id.equals("root")) { l.add(item("lists", "Ujian: Playlist", "", 1)); l.add(item("recent", "Ujian: Baru dimainkan", "", 1)); }
        else if (id.equals("lists")) for (int i = 1; i < 6; i++) l.add(item("p" + i, "Playlist ujian " + i, i * 7 + " lagu", 1));
        else for (int i = 1; i < 9; i++) l.add(item(id + "s" + i, "Lagu ujian " + i, id, 2));
        r.sendResult(l);
    }
}
