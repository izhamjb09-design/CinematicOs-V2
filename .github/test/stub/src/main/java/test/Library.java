package test;
import android.media.MediaDescription;
import android.media.browse.MediaBrowser.MediaItem;
import android.media.session.MediaSession;
import android.os.Bundle;
import android.service.media.MediaBrowserService;
import java.util.*;
/** A pretend music library, only for checking the launcher on the test emulator. */
public class Library extends MediaBrowserService {
    @Override public void onCreate() { super.onCreate(); MediaSession s = new MediaSession(this, "stub"); setSessionToken(s.getSessionToken()); }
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
