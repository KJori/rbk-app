package local.rbk;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Random;

public class MainActivity extends Activity {
    /** Where "Get cards" fetches from. Tests replace {@link #random} for repeatable picks. */
    static CardSource source = new RandomBonuskaart();
    static Random random = new Random();

    private Prefs p;
    private CardStore store;
    private BarcodeView barcode;
    private TextView tvCount, tvRef, tvEmpty;
    private View rowRefill, rowBad;
    private Button btnOther;
    private boolean refilling;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        p = new Prefs(this);
        store = new CardStore(p, random);

        barcode = findViewById(R.id.barcode);
        tvCount = findViewById(R.id.tv_count);
        tvRef = findViewById(R.id.tv_ref);
        tvEmpty = findViewById(R.id.tv_empty);
        btnOther = findViewById(R.id.btn_other);
        btnOther.setOnClickListener(v -> {
            store.pickRandom();
            refresh();
        });
        rowRefill = row(R.id.row_refill, R.drawable.ic_download, "Get cards");
        rowRefill.setOnClickListener(v -> refill());
        rowBad = row(R.id.row_bad, R.drawable.ic_block, "Remove this card");
        rowBad.setOnClickListener(v -> {
            store.removeCurrent();
            int left = store.cards().size();
            toast(left == 0 ? "Removed. No cards left: tap Get cards."
                    : "Removed. " + left + (left == 1 ? " card left." : " cards left."));
            refresh();
        });

        // A different random card each time the app is opened (not on rotation).
        if (state == null) store.pickRandom();
        refresh();
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        store.pickRandom();
        refresh();
    }

    void refresh() {
        Card c = store.current();
        int n = store.cards().size();
        boolean has = c != null;
        tvCount.setText(n == 0 ? "No cards on this phone" : n == 1 ? "1 card on this phone" : n + " cards on this phone");
        barcode.show(c);
        barcode.setVisibility(has ? View.VISIBLE : View.GONE);
        tvEmpty.setVisibility(has ? View.GONE : View.VISIBLE);
        tvRef.setText(has ? c.source + " " + c.ref : "");
        enable(btnOther, n > 1);
        enable(rowBad, has);
        enable(rowRefill, !refilling);
        summary(rowRefill, refilling ? "Fetching from " + source.name() + "…"
                : p.lastRefill().isEmpty() ? "From " + source.name() + "; needs internet once" : p.lastRefill());
        summary(rowBad, has ? "Didn't scan? Takes " + c.ref + " off this phone until the next Get cards"
                : "No card on screen");

        // Full brightness and screen on while a card shows, so the scanner reads it at once.
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = has ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
                : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        if (has) lp.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        else lp.flags &= ~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        getWindow().setAttributes(lp);
    }

    /** The only path to the network. */
    private void refill() {
        if (refilling) return;
        refilling = true;
        refresh();
        CardSource from = source;
        Net.background.execute(() -> {
            String result;
            boolean ok;
            String when = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date());
            try {
                List<Card> cards = from.fetch(Net.http);
                int added = store.merge(cards);
                result = when + ": " + cards.size() + (cards.size() == 1 ? " card" : " cards")
                        + " from " + from.name() + ", " + added + " new";
                ok = true;
            } catch (IOException | RuntimeException e) {
                String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                result = when + ": failed (" + msg + "). Cached cards still work.";
                ok = false;
            }
            p.setLastRefill(result);
            boolean success = ok;
            main.post(() -> {
                refilling = false;
                if (isDestroyed()) return;
                if (success && p.current().isEmpty()) store.pickRandom();
                toast(success ? "Cards updated" : "Could not get cards");
                refresh();
            });
        });
    }

    private View row(int id, int icon, String title) {
        View r = findViewById(id);
        ((ImageView) r.findViewById(R.id.row_icon)).setImageResource(icon);
        ((TextView) r.findViewById(R.id.row_title)).setText(title);
        return r;
    }

    private static void summary(View row, String s) {
        ((TextView) row.findViewById(R.id.row_summary)).setText(s);
    }

    private static void enable(View v, boolean on) {
        v.setEnabled(on);
        v.setAlpha(on ? 1f : 0.4f);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
