package local.rbk;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    /** Cached cards, one {@link Card#serialize()} line each. */
    String cards() { return sp.getString("cards", ""); }
    void setCards(String v) { sp.edit().putString("cards", v).apply(); }

    /** Cards removed with "Remove this card", same format. */
    String removed() { return sp.getString("removed", ""); }
    void setRemoved(String v) { sp.edit().putString("removed", v).apply(); }

    String currentKey() { return sp.getString("current", ""); }
    void setCurrentKey(String v) { sp.edit().putString("current", v).apply(); }

    String source() { return sp.getString("source", Sources.DEFAULT); }
    void setSource(String v) { sp.edit().putString("source", v).apply(); }

    /** Outcome of the last refill, shown under the button. */
    String lastRefill() { return sp.getString("lastRefill", ""); }
    void setLastRefill(String v) { sp.edit().putString("lastRefill", v).apply(); }

    boolean fullBrightness() { return sp.getBoolean("bright", true); }
    void setFullBrightness(boolean v) { sp.edit().putBoolean("bright", v).apply(); }
}
