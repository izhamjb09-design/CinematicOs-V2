package test;
/** Reports a press on a button of the test notification. */
public class Key extends android.content.BroadcastReceiver { @Override public void onReceive(android.content.Context c, android.content.Intent i) { android.util.Log.i("BoxUji", "note key pressed"); } }
