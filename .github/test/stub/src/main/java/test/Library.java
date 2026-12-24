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
        s.setMetadata(new android.media.MediaMetadata.Builder().putString("android.media.metadata.TITLE", "Giliran ujian 4").putString("android.media.metadata.ARTIST", "Artis 4").putLong("android.media.metadata.DURATION", 200000).build());
        s.setPlaybackState(new android.media.session.PlaybackState.Builder().setState(3, 60000, 1f).setActiveQueueItemId(4).setActions(823).build());
        s.setActive(true); }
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
