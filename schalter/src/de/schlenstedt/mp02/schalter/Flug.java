package de.schlenstedt.mp02.schalter;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.util.Log;

/** Flugzeugmodus an oder aus (Extra „an“). RESULT_OK heisst: geschaltet; sonst nimmt der Startbildschirm den Weg ueber den Helfer. */
public final class Flug extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (!i.hasExtra("an")) return;
        try {
            ConnectivityManager.class.getMethod("setAirplaneMode", boolean.class)
                .invoke(c.getSystemService(Context.CONNECTIVITY_SERVICE), i.getBooleanExtra("an", false));
            if (isOrderedBroadcast()) setResultCode(android.app.Activity.RESULT_OK);
        } catch (Exception e) { Log.w("Schalter", "Flugzeugmodus liess sich nicht schalten", e); }
    }
}
