package local.rbk;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    /** Cached cards, one "source TAB ref TAB digits" line each. */
    String cards() { return sp.getString("cards", ""); }
    void setCards(String v) { sp.edit().putString("cards", v).apply(); }

    /** Digits of the card on screen. */
    String current() { return sp.getString("current", ""); }
    void setCurrent(String v) { sp.edit().putString("current", v).apply(); }

    /** Outcome of the last "Get cards", shown under the button. */
    String lastRefill() { return sp.getString("lastRefill", ""); }
    void setLastRefill(String v) { sp.edit().putString("lastRefill", v).apply(); }
}
