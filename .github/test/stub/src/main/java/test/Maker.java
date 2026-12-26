package test;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ShortcutManager;
import android.os.Bundle;
/** A pretend shortcut maker: launchers open it and it hands one shortcut back. */
public class Maker extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b);
        android.content.pm.ShortcutInfo i = new android.content.pm.ShortcutInfo.Builder(this, "made").setShortLabel("Buatan sendiri").setIcon(android.graphics.drawable.Icon.createWithBitmap(Box.icon("Music")))
            .setIntent(new Intent("open").setClassName(getPackageName(), "test.Inner").putExtra("app", "Buatan sendiri")).build();
        setResult(RESULT_OK, getSystemService(ShortcutManager.class).createShortcutResultIntent(i)); finish(); }
}
