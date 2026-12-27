package de.schlenstedt.mp02.helfer;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.telephony.TelephonyManager;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/**
 * Schnellzugriff bei gesperrtem Telefon, dieselben Tasten wie auf dem Startbildschirm:
 * Zurueck = laufende Wiedergabe, Zurueck lang = zuletzt Gehoertes, * lang = Fahrkartenkontrolle.
 * Punkts Sperrbildschirm belegt beide nicht. Alle anderen Tasten bleiben bei ihm.
 * Wird dort ein Code verlangt (SIM-PIN, PUK, Telefoncode), gehoeren auch diese beiden ihm: Zurueck loescht dann eine Ziffer.
 */
final class Schnell {
    private static final long HALTEN_MS = 500;
    private final AccessibilityService c;
    private final Runnable geaendert;
    private final KeyguardManager km;
    private final Handler h = new Handler();
    private String vorn = "";  // welche App zuletzt ein Fenster gezeigt hat, seit der Bildschirm aus war
    private int mein = -1;     // Taste, deren Druecken wir genommen haben
    private boolean lang;

    Schnell(AccessibilityService c, Runnable geaendert) {
        this.c = c; this.geaendert = geaendert;
        km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        c.registerReceiver(schirm, f);
    }

    private final BroadcastReceiver schirm = new BroadcastReceiver() {
        @Override public void onReceive(Context x, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) { vorn = ""; h.removeCallbacks(halten); }
            geaendert.run();
        }
    };

    void ende() { h.removeCallbacks(halten); try { c.unregisterReceiver(schirm); } catch (Exception ignored) { } }

    void fenster(CharSequence paket) { if (paket != null) vorn = paket.toString(); }

    /** Nur dann laufen die Tasten ueberhaupt ueber den Helfer (oder solange eine von uns genommene Taste noch gedrueckt ist). */
    boolean noetig() { return mein != -1 || km.isKeyguardLocked(); }

    /** Der Sperrbildschirm selbst ist zu sehen, nicht Wecker, Anruf oder Player darueber. */
    private boolean sperre() {
        return km.isKeyguardLocked() && (vorn.isEmpty() || vorn.equals("com.android.systemui") || vorn.equals("com.android.launcher3") || vorn.equals("de.schlenstedt.mp02.start"));
    }

    /** Auf dem Sperrbildschirm wird gerade ein Code verlangt. Die SIM zuerst fragen: das geht auch, solange der Bildschirm nach dem Start noch haengt. */
    private boolean code() {
        int sim = ((TelephonyManager) c.getSystemService(Context.TELEPHONY_SERVICE)).getSimState();
        if (sim == TelephonyManager.SIM_STATE_PIN_REQUIRED || sim == TelephonyManager.SIM_STATE_PUK_REQUIRED) return true;
        try {
            AccessibilityNodeInfo w = c.getRootInActiveWindow(), f = w == null ? null : w.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            return f != null && (f.isEditable() || f.isPassword());
        } catch (Exception e) { return false; }
    }

    private final Runnable halten = new Runnable() {
        @Override public void run() { lang = true; if (mein == KeyEvent.KEYCODE_STAR) kontrolle(); else wiedergabe(true); }
    };

    /** true = genommen. Wer das Druecken bekam, bekommt auch das Loslassen: sonst haelt Android die Taste fuer gedrueckt und wiederholt sie. */
    boolean taste(KeyEvent e, boolean anruf) {
        int k = e.getKeyCode();
        if (e.getAction() == KeyEvent.ACTION_UP) {
            if (k != mein) return false;
            h.removeCallbacks(halten);
            mein = -1;
            if (k == KeyEvent.KEYCODE_BACK && !lang && !e.isCanceled()) wiedergabe(false);
            geaendert.run();
            return true;
        }
        if (k == mein && e.getRepeatCount() > 0) return true;
        if ((k != KeyEvent.KEYCODE_BACK && k != KeyEvent.KEYCODE_STAR) || mein != -1 || anruf || e.getRepeatCount() > 0 || !sperre() || code()) return false;
        mein = k; lang = false;
        h.postDelayed(halten, HALTEN_MS);
        return true;
    }

    private void kontrolle() {
        try {
            c.startActivity(new Intent().setClassName("de.schlenstedt.mp02.tickets", "de.schlenstedt.mp02.tickets.Kontrolle").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) { } // Tickets fehlt
    }

    private void wiedergabe(boolean zuletzt) {
        try {
            c.sendBroadcast(new Intent().setClassName("de.schlenstedt.mp02.hoeren", "de.schlenstedt.mp02.hoeren.Sperre").putExtra("zuletzt", zuletzt)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND));
        } catch (Exception ignored) { }
    }
}
