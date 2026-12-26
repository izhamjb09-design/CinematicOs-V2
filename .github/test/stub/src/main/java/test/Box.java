package test;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Icon;
import java.util.*;
/** A pretend container for the test emulator: it asks for shortcuts the way GBox and GSpace do, with Android's own ShortcutManager. */
public class Box extends Activity {
    static Bitmap icon(String s) { Bitmap b = Bitmap.createBitmap(192, 192, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint p = new Paint(1);
        p.setColor(s.contains("Kids") ? 0xFFE53935 : s.contains("Music") ? 0xFFD81B60 : 0xFF1E88E5); c.drawRoundRect(8, 8, 184, 184, 44, 44, p); p.setColor(-1); c.drawCircle(96, 96, 52, p); p.setColor(0xFF222222); p.setTextSize(64); p.setTextAlign(Paint.Align.CENTER); c.drawText(s.contains("Kids") ? "K" : s.contains("Music") ? "M" : "Y", 96, 118, p); return b; }
    ShortcutInfo make(String id, String name) { return new ShortcutInfo.Builder(this, id).setShortLabel(name).setIcon(Icon.createWithBitmap(icon(name)))
        .setIntent(new Intent("open").setClassName(getPackageName(), "test.Inner").putExtra("app", name)).build(); }
    @Override protected void onResume() { super.onResume();
        ShortcutManager m = getSystemService(ShortcutManager.class); Intent i = getIntent(); String pin = i.getStringExtra("pin");
        android.util.Log.i("BoxUji", getPackageName() + " supported=" + m.isRequestPinShortcutSupported() + " pin=" + pin);
        if (pin != null) { i.removeExtra("pin"); String name = pin.equals("kids") ? "YouTube Kids" : pin.equals("music") ? "YouTube Music" : pin; android.util.Log.i("BoxUji", "asked=" + m.requestPinShortcut(make("app:" + pin + ",0/1", name), null)); }
        if (i.hasExtra("menu")) m.setDynamicShortcuts(Arrays.asList(make("feedback", "Maklum balas"), make("com.google.android.youtube", "YouTube")));
        // The older way GBox still holds the permission for: a broadcast with the name, the picture and the intent
        String old = i.getStringExtra("old"); if (old != null) { i.removeExtra("old"); Intent o = new Intent("open").setClassName(getPackageName(), "test.Inner").putExtra("app", old);
            if (old.equals("Web")) o = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtubekids.com/")); if (old.equals("Jahat")) o = new Intent("x").setClassName("com.cinematic.os", "com.cinematic.os.PinActivity");
            Intent x = new Intent("com.android.launcher.action.INSTALL_SHORTCUT"); x.putExtra(Intent.EXTRA_SHORTCUT_INTENT, o); x.putExtra(Intent.EXTRA_SHORTCUT_NAME, old); x.putExtra(Intent.EXTRA_SHORTCUT_ICON, icon(old)); sendBroadcast(x); }
        if (i.hasExtra("alias")) getPackageManager().setComponentEnabledSetting(new ComponentName(getPackageName(), "test.Second"), i.getStringExtra("alias").equals("on") ? 1 : 2, 1);
        if (i.hasExtra("drop")) m.disableShortcuts(Arrays.asList("app:" + i.getStringExtra("drop") + ",0/1"), "App ini sudah dibuang daripada kotak ujian"); }
}
