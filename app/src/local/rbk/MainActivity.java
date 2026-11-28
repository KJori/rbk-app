package local.rbk;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.security.SecureRandom;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Random;

public class MainActivity extends Activity {
    /** Tests replace this for repeatable picks. */
    static Random random = new SecureRandom();

    private Prefs p;
    private CardStore store;
    private BarcodeView barcode, barcodeBig;
    private TextView tvCount, tvRef, tvEmpty, tvHint;
    private View overlay, rowRefill, rowSource, rowBad, rowRemoved;
    private Button btnOther;
    private Switch swBright;
    private boolean refilling;
    private final Handler main = new Handler(Looper.getMainLooper());

    static {
        RandomBonuskaart.rowReader = MainActivity::middleRow;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        p = new Prefs(this);
        store = new CardStore(p, random);

        barcode = findViewById(R.id.barcode);
        barcodeBig = findViewById(R.id.barcode_big);
        tvCount = findViewById(R.id.tv_count);
        tvRef = findViewById(R.id.tv_ref);
        tvEmpty = findViewById(R.id.tv_empty);
        tvHint = findViewById(R.id.tv_hint);
        overlay = findViewById(R.id.overlay);
        btnOther = findViewById(R.id.btn_other);

        findViewById(R.id.card_barcode).setOnClickListener(v -> {
            if (store.current() != null) setOverlay(true);
        });
        overlay.setOnClickListener(v -> setOverlay(false));
        btnOther.setOnClickListener(v -> {
            store.pickRandom();
            refresh();
        });

        rowRefill = row(R.id.row_refill, R.drawable.ic_download, "Get cards");
        rowRefill.setOnClickListener(v -> refill());
        rowSource = row(R.id.row_source, R.drawable.ic_link, "Source");
        rowSource.setOnClickListener(v -> chooseSource());
        rowBad = row(R.id.row_bad, R.drawable.ic_block, "Remove this card");
        rowBad.setOnClickListener(v -> {
            int before = store.cards().size();
            store.removeCurrent();
            int left = before - 1;
            toast(left == 0 ? "Removed. No cards left: tap Get cards."
                    : "Removed. " + left + (left == 1 ? " card left." : " cards left."));
            refresh();
        });
        rowRemoved = row(R.id.row_removed, R.drawable.ic_undo, "Removed cards");
        rowRemoved.setOnClickListener(v -> restore());
        View bright = row(R.id.row_bright, R.drawable.ic_brightness, "Full brightness");
        ((TextView) bright.findViewById(R.id.row_summary)).setText("While a card is on screen, so the scanner reads it at once");
        swBright = bright.findViewById(R.id.row_switch);
        swBright.setVisibility(View.VISIBLE);
        swBright.setChecked(p.fullBrightness());
        swBright.setOnCheckedChangeListener((v, on) -> {
            p.setFullBrightness(on);
            applyBrightness();
        });
        bright.setOnClickListener(v -> swBright.toggle());

        // A different random card each time the app is opened (not on rotation).
        if (state == null) store.pickRandom();
        else setOverlay(state.getBoolean("overlay"));
        refresh();
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        store.pickRandom();
        refresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("overlay", overlay.getVisibility() == View.VISIBLE);
    }

    @Override
    public void onBackPressed() {
        if (overlay.getVisibility() == View.VISIBLE) setOverlay(false);
        else super.onBackPressed();
    }

    private void setOverlay(boolean on) {
        overlay.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    void refresh() {
        Card c = store.current();
        List<Card> all = store.cards();
        int n = all.size();
        tvCount.setText(n == 0 ? "No cards on this phone" : n == 1 ? "1 card on this phone" : n + " cards on this phone");
        boolean has = c != null;
        barcode.setVisibility(has ? View.VISIBLE : View.GONE);
        tvEmpty.setVisibility(has ? View.GONE : View.VISIBLE);
        tvHint.setVisibility(has ? View.VISIBLE : View.INVISIBLE);
        if (has) {
            barcode.show(c.modules, c.spaced());
            barcodeBig.show(c.modules, c.spaced());
            tvRef.setText(Sources.byId(c.source).name() + " " + c.ref);
        } else {
            tvRef.setText("");
            setOverlay(false);
        }
        btnOther.setEnabled(n > 1);
        btnOther.setAlpha(n > 1 ? 1f : 0.4f);
        rowBad.setEnabled(has);
        rowBad.setAlpha(has ? 1f : 0.4f);

        summary(rowRefill, refilling ? "Fetching from " + Sources.byId(p.source()).name() + "…"
                : p.lastRefill().isEmpty() ? "Fetches the cards once; needs internet" : p.lastRefill());
        rowRefill.setEnabled(!refilling);
        CardSource s = Sources.byId(p.source());
        summary(rowSource, s.name() + ". " + s.about() + ".");
        int r = store.removed().size();
        summary(rowBad, has ? "Didn't scan? Takes " + c.ref + " off this phone; later downloads leave it out"
                : "No card on screen");
        summary(rowRemoved, r == 0 ? "None"
                : (r == 1 ? "1 card" : r + " cards") + ". Tap to put back.");
        rowRemoved.setEnabled(r > 0);
        applyBrightness();
    }

    private void applyBrightness() {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        boolean bright = p.fullBrightness() && store.current() != null;
        lp.screenBrightness = bright ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
                : WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(lp);
        if (bright) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    /** The only path to the network. */
    private void refill() {
        if (refilling) return;
        refilling = true;
        refresh();
        CardSource source = Sources.byId(p.source());
        Net.background.execute(() -> {
            String msg;
            int got = 0, added = 0;
            try {
                List<Card> cards = source.fetch(Net.http);
                got = cards.size();
                added = store.merge(cards);
                msg = null;
            } catch (IOException | RuntimeException e) {
                msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            String when = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date());
            String result = msg == null
                    ? when + ": " + got + (got == 1 ? " card" : " cards") + " from " + source.name() + ", " + added + " new"
                    : when + ": failed (" + msg + "). Cached cards still work.";
            p.setLastRefill(result);
            final boolean ok = msg == null;
            main.post(() -> {
                refilling = false;
                if (isDestroyed()) return;
                if (ok && store.current() == null) store.pickRandom();
                toast(ok ? "Cards updated" : "Could not get cards");
                refresh();
            });
        });
    }

    private void chooseSource() {
        List<CardSource> all = Sources.ALL;
        String[] names = new String[all.size()];
        int checked = 0;
        for (int i = 0; i < all.size(); i++) {
            names[i] = all.get(i).name();
            if (all.get(i).id().equals(p.source())) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("Get cards from")
                .setSingleChoiceItems(names, checked, (d, which) -> {
                    p.setSource(all.get(which).id());
                    d.dismiss();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void restore() {
        if (store.removed().isEmpty()) return;
        store.restoreRemoved();
        if (store.current() == null) store.pickRandom();
        toast("Put back");
        refresh();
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

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    /** Luminance of the middle pixel row of an image (for SVGs that only wrap a PNG). */
    static int[] middleRow(byte[] image) {
        Bitmap b = BitmapFactory.decodeByteArray(image, 0, image.length);
        if (b == null) return null;
        int[] px = new int[b.getWidth()];
        b.getPixels(px, 0, b.getWidth(), 0, b.getHeight() / 2, b.getWidth(), 1);
        int[] lum = new int[px.length];
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            int a = Color.alpha(c);
            // Transparent pixels count as white paper.
            int r = (Color.red(c) * a + 255 * (255 - a)) / 255;
            int g = (Color.green(c) * a + 255 * (255 - a)) / 255;
            int bl = (Color.blue(c) * a + 255 * (255 - a)) / 255;
            lum[i] = (299 * r + 587 * g + 114 * bl) / 1000;
        }
        return lum;
    }
}
