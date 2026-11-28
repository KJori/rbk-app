package local.rbk;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

/**
 * Renders the screen in a few states to PNG files (README, F-Droid listing, review), plus the
 * launcher icon at 512 px for the F-Droid repo. Demo cards are made-up numbers, not real cards.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w393dp-h851dp-xxhdpi")
public class ScreenshotTest {
    private Prefs p;

    @Before
    public void setUp() {
        Application app = RuntimeEnvironment.getApplication();
        p = new Prefs(app);
        MainActivity.random = new Random(3);
        Net.background = Runnable::run;
    }

    private void cards(int n) {
        List<Card> cards = new ArrayList<>();
        for (int i = 0; i < n; i++) cards.add(Card.ofDigits(RandomBonuskaart.ID, "#" + i, AppTest.NUMBERS[i]));
        p.setCards(Card.serialize(cards));
        p.setLastRefill("28 Nov 2026, 14:02: 4 cards from randombonuskaart.nl, 4 new");
    }

    private static File out(String name) {
        File dir = new File(System.getProperty("screenshots.dir", "screenshots"));
        dir.mkdirs();
        return new File(dir, name + ".png");
    }

    private static void save(Bitmap b, String name) throws Exception {
        try (FileOutputStream o = new FileOutputStream(out(name))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    /** Whole scrolling content, or with full = true the visible window (for the full-screen card). */
    private void shoot(String name, boolean full, boolean tapCard) throws Exception {
        ActivityController<MainActivity> ac = Robolectric.buildActivity(MainActivity.class).setup();
        ShadowLooper.idleMainLooper();
        MainActivity a = ac.get();
        if (tapCard) {
            a.findViewById(R.id.card_barcode).performClick();
            ShadowLooper.idleMainLooper();
        }
        View v = full ? a.getWindow().getDecorView() : a.findViewById(R.id.content);
        int w = a.getResources().getDisplayMetrics().widthPixels;
        int h = a.getResources().getDisplayMetrics().heightPixels;
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                full ? View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
                        : View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        v.layout(0, 0, w, v.getMeasuredHeight());
        Bitmap b = Bitmap.createBitmap(w, v.getMeasuredHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(a.getColor(R.color.bg));
        v.draw(c);
        save(b, name);
        ac.pause().stop().destroy();
    }

    @Test
    public void cardLight() throws Exception {
        cards(4);
        shoot("1-card-light", false, false);
    }

    @Test
    @Config(qualifiers = "+night")
    public void cardDark() throws Exception {
        cards(4);
        shoot("2-card-dark", false, false);
    }

    @Test
    public void fullScreen() throws Exception {
        cards(4);
        shoot("3-fullscreen", true, true);
    }

    @Test
    @Config(qualifiers = "+night")
    public void emptyDark() throws Exception {
        shoot("4-empty-dark", false, false);
    }

    @Test
    public void icon() throws Exception {
        Drawable d = RuntimeEnvironment.getApplication().getDrawable(R.drawable.ic_launcher);
        Bitmap b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, 512, 512);
        d.draw(new Canvas(b));
        save(b, "icon");
    }
}
