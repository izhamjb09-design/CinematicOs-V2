package test;
import android.media.MediaDescription;
import android.media.browse.MediaBrowser.MediaItem;
import android.media.session.MediaSession;
import android.os.Bundle;
import android.service.media.MediaBrowserService;
import java.util.*;
/** A pretend music library, only for checking the launcher on the test emulator. */
public class Library extends MediaBrowserService {
    @Override public void onCreate() { super.onCreate(); MediaSession s = new MediaSession(this, "stub"); setSessionToken(s.getSessionToken());
        List<MediaSession.QueueItem> q = new ArrayList<>();
        for (int i = 1; i < 30; i++) q.add(new MediaSession.QueueItem(new MediaDescription.Builder().setTitle("Giliran ujian " + i).setSubtitle("Artis " + i).build(), i));
        s.setQueue(q);
        show(s, 4);
        s.setCallback(new MediaSession.Callback() { int n = 4; @Override public void onSkipToNext() { show(s, ++n); } });
        if (false) s.setMetadata(new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Giliran ujian 4").putString("android.media.metadata.ARTIST", "Artis 4").putLong("android.media.metadata.DURATION", 200000).build());
        s.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(3, 60000, 1f).setActiveQueueItemId(4).setActions(823).build());
        s.setActive(true); }
    /** A made-up cover: three coloured fields. */
    static void show(MediaSession s, int n) {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(300, 300, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(b); android.graphics.Paint p = new android.graphics.Paint();
        c.drawColor(android.graphics.Color.HSVToColor(new float[]{n * 85 % 360, .8f, .85f}));
        p.setColor(android.graphics.Color.HSVToColor(new float[]{(n * 85 + 60) % 360, .8f, .95f})); c.drawCircle(80, 90, 90, p);
        p.setColor(android.graphics.Color.HSVToColor(new float[]{(n * 85 + 180) % 360, .7f, .6f})); c.drawRect(170, 150, 300, 300, p);
        s.setMetadata(new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Giliran ujian " + n).putString("android.media.metadata.ARTIST", "Artis " + n).putLong("android.media.metadata.DURATION", 200000).putBitmap("android.media.metadata.ALBUM_ART", b).build());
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
