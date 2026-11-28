package local.rbk;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowToast;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 34})
public class AppTest {
    /** Made-up EAN-13 numbers with valid check digits; none is a real card. */
    static final String[] NUMBERS = {"2620000123455", "2620000234565", "2620000345676", "2620000456787"};

    private Application app;
    private Prefs p;
    private FakeSite site;

    /** Serves a fake randombonuskaart.nl and records every request. */
    static final class FakeSite implements Net.Http {
        final Map<String, String> pages = new HashMap<>();
        final List<String> requests = new ArrayList<>();
        IOException fail;

        FakeSite(String... numbers) {
            pages.put(RandomBonuskaart.BASE + "/config.js",
                    "window.KAART = {\n  aantal: 2556,\n  codes: " + numbers.length + ",\n  feitjes: []\n};");
            for (int i = 0; i < numbers.length; i++)
                pages.put(RandomBonuskaart.BASE + "/codes/" + i + ".svg", svgFor(numbers[i]));
        }

        @Override
        public String get(String url) throws IOException {
            requests.add(url);
            if (fail != null) throw fail;
            String s = pages.get(url);
            if (s == null) throw new IOException("HTTP 404 for " + url);
            return s;
        }
    }

    /** One rect per bar run inside a translated group, like php-barcode-generator and JsBarcode do. */
    static String svgFor(String digits) {
        String m = Ean13.encode(digits);
        StringBuilder b = new StringBuilder("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 230 100\">"
                + "<rect width=\"230\" height=\"100\" fill=\"#ffffff\"/><g transform=\"translate(20, 5)\" fill=\"#000\">");
        int i = 0;
        while (i < m.length()) {
            int j = i;
            while (j < m.length() && m.charAt(j) == m.charAt(i)) j++;
            if (m.charAt(i) == '1') b.append("<rect x=\"").append(i * 2).append("\" y=\"0\" width=\"").append((j - i) * 2).append("\" height=\"80\"/>");
            i = j;
        }
        return b.append("</g></svg>").toString();
    }

    static String file(String name) throws IOException {
        return new String(Files.readAllBytes(Paths.get("svg", name)), StandardCharsets.UTF_8);
    }

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        p = new Prefs(app);
        site = new FakeSite(NUMBERS);
        Net.http = site;
        Net.background = Runnable::run;
        MainActivity.random = new Random(42);
    }

    @After
    public void tearDown() {
        MainActivity.random = new Random();
    }

    private ActivityController<MainActivity> launch() {
        ActivityController<MainActivity> ac = Robolectric.buildActivity(MainActivity.class).setup();
        ShadowLooper.idleMainLooper();
        return ac;
    }

    private static String text(MainActivity a, int id) {
        return ((TextView) a.findViewById(id)).getText().toString();
    }

    private static String summary(MainActivity a, int row) {
        return ((TextView) a.findViewById(row).findViewById(R.id.row_summary)).getText().toString();
    }

    private static void click(MainActivity a, int id) {
        assertTrue(a.findViewById(id).performClick());
        ShadowLooper.idleMainLooper();
    }

    private void cache(String... numbers) {
        List<Card> cards = new ArrayList<>();
        for (int i = 0; i < numbers.length; i++) cards.add(Card.ofDigits(RandomBonuskaart.ID, "#" + i, numbers[i]));
        p.setCards(Card.serialize(cards));
    }

    private String shown(MainActivity a) {
        return ((BarcodeView) a.findViewById(R.id.barcode)).modules();
    }

    // ---- EAN-13 ----

    @Test
    public void ean13RoundTrip() {
        for (String n : NUMBERS) {
            assertTrue(n, Ean13.valid(n));
            String m = Ean13.encode(n);
            assertEquals(95, m.length());
            assertEquals(n, Ean13.decode(m));
            assertEquals("quiet zones are allowed", n, Ean13.decode("0000000" + m + "000"));
        }
        assertEquals("4006381333931", Ean13.decode(Ean13.encode("4006381333931")));
    }

    @Test
    public void ean13RejectsBadInput() {
        assertFalse(Ean13.valid("2620000123456"));          // wrong check digit
        assertFalse(Ean13.valid("262000012345"));
        assertNull(Ean13.decode("1010101"));
        String m = Ean13.encode(NUMBERS[0]);
        char[] broken = m.toCharArray();
        broken[10] = broken[10] == '1' ? '0' : '1';
        assertNull(Ean13.decode(new String(broken)));
    }

    // ---- reading SVG barcodes ----

    @Test
    public void readsCommonSvgStyles() throws IOException {
        for (String f : new String[]{"bwip.svg", "bwip_text_glyphs.svg", "jsbarcode_groups.svg",
                "jsbarcode_flat.svg", "php.svg", "path.svg", "pybarcode.svg"}) {
            SvgBarcode.Result r = SvgBarcode.parse(file(f));
            assertNotNull(f, r);
            assertEquals(f, "2620000123455", r.digits);
            assertEquals(f, Ean13.encode("2620000123455"), r.modules);
        }
    }

    @Test
    public void barsAloneAreEnough() throws IOException {
        // The fixtures (except jsbarcode_groups and bwip_text_glyphs) have no digits as text.
        assertNull(SvgBarcode.digitsFromText(file("php.svg")));
        assertNull(SvgBarcode.digitsFromText(file("path.svg")));
        assertEquals("2620000123455", SvgBarcode.parse(file("php.svg")).digits);
    }

    @Test
    public void digitsInTextAreAFallback() {
        String svg = "<svg><rect width=\"10\" height=\"10\" fill=\"black\"/><text>2 620000</text><text>123455</text></svg>";
        assertEquals("2620000123455", SvgBarcode.parse(svg).digits);
    }

    @Test
    public void unreadableSvgGivesNull() {
        assertNull(SvgBarcode.parse("<svg><circle r=\"4\"/></svg>"));
        assertNull(SvgBarcode.parse("not svg at all"));
    }

    @Test
    public void whiteAndTransformedBarsAreHandled() {
        assertFalse(SvgBarcode.dark("#FFFFFF"));
        assertFalse(SvgBarcode.dark("white"));
        assertFalse(SvgBarcode.dark("none"));
        assertTrue(SvgBarcode.dark("#000"));
        assertTrue(SvgBarcode.dark("#222222"));
        String m = Ean13.encode(NUMBERS[1]);
        StringBuilder b = new StringBuilder("<svg><g transform=\"translate(7) scale(3)\">");
        for (int i = 0; i < m.length(); i++)
            b.append("<rect x=\"").append(i).append("\" width=\"1\" height=\"40\" fill=\"")
                    .append(m.charAt(i) == '1' ? "black" : "white").append("\"/>");
        assertEquals(NUMBERS[1], SvgBarcode.parse(b.append("</g></svg>").toString()).digits);
    }

    @Test
    public void readsBarsFromAPixelRow() {
        String m = Ean13.encode(NUMBERS[2]);
        int[] row = new int[(m.length() + 20) * 3];
        Arrays.fill(row, 250);
        for (int i = 0; i < m.length(); i++)
            if (m.charAt(i) == '1') for (int k = 0; k < 3; k++) row[(10 + i) * 3 + k] = 10;
        assertEquals(NUMBERS[2], Ean13.decode(Bars.toModules(Bars.fromRow(row))));
    }

    // ---- the randombonuskaart.nl source ----

    @Test
    public void sourceFetchesConfigAndEachCodeOnce() throws IOException {
        List<Card> cards = new RandomBonuskaart().fetch(site);
        assertEquals(5, site.requests.size());
        assertEquals(RandomBonuskaart.BASE + "/config.js", site.requests.get(0));
        assertEquals(RandomBonuskaart.BASE + "/codes/3.svg", site.requests.get(4));
        assertEquals(4, cards.size());
        for (int i = 0; i < 4; i++) {
            assertEquals(NUMBERS[i], cards.get(i).digits);
            assertEquals("#" + i, cards.get(i).ref);
        }
    }

    @Test
    public void sourceCopesWithAChangedSite() {
        site.pages.put(RandomBonuskaart.BASE + "/config.js", "window.KAART = {};");
        try {
            new RandomBonuskaart().fetch(site);
            fail("expected an error");
        } catch (IOException e) {
            assertTrue(e.getMessage(), e.getMessage().contains("config.js"));
        }
    }

    @Test
    public void sourceSkipsOneBrokenFile() throws IOException {
        site.pages.put(RandomBonuskaart.BASE + "/codes/1.svg", "<svg/>");
        site.pages.remove(RandomBonuskaart.BASE + "/codes/2.svg");
        List<Card> cards = new RandomBonuskaart().fetch(site);
        assertEquals(2, cards.size());
        assertEquals(NUMBERS[0], cards.get(0).digits);
        assertEquals(NUMBERS[3], cards.get(1).digits);
    }

    @Test
    public void cardCountIsCapped() throws IOException {
        assertEquals(4, RandomBonuskaart.codeCount("codes: 4,"));
        assertEquals(CardStore.MAX, RandomBonuskaart.codeCount("codes: 9999"));
    }

    // ---- the cache ----

    @Test
    public void cardsSurviveSerialization() {
        Card c = new Card("x", "#1", null, "1011001");
        assertEquals(c.key(), Card.parse(c.serialize()).key());
        assertNull(Card.parse("garbage"));
        assertEquals("2 620000 123455", Card.ofDigits("x", "", NUMBERS[0]).spaced());
    }

    @Test
    public void mergeDedupesAndRemovedCardsStayOut() {
        CardStore s = new CardStore(p, new Random(1));
        List<Card> fetched = new ArrayList<>();
        for (String n : NUMBERS) fetched.add(Card.ofDigits("a", "", n));
        assertEquals(4, s.merge(fetched));
        assertEquals(0, s.merge(fetched));
        s.pickRandom();
        String gone = s.current().key();
        s.removeCurrent();
        assertEquals(3, s.cards().size());
        assertNotEquals(gone, s.current().key());
        assertEquals(0, s.merge(fetched));
        assertEquals("a refill does not bring a removed card back", 3, s.cards().size());
        s.restoreRemoved();
        assertEquals(4, s.cards().size());
        assertTrue(s.removed().isEmpty());
    }

    @Test
    public void pickRandomChangesCardAndUsesAll() {
        cache(NUMBERS);
        CardStore s = new CardStore(p, new Random(7));
        Set<String> seen = new HashSet<>();
        String last = s.pickRandom().key();
        seen.add(last);
        for (int i = 0; i < 60; i++) {
            String k = s.pickRandom().key();
            assertNotEquals(last, k);
            seen.add(k);
            last = k;
        }
        assertEquals(4, seen.size());
    }

    @Test
    public void singleCardAndEmptyCache() {
        CardStore s = new CardStore(p, new Random(1));
        assertNull(s.pickRandom());
        assertNull(s.removeCurrent());
        cache(NUMBERS[0]);
        assertEquals(NUMBERS[0], s.pickRandom().digits);
        assertEquals(NUMBERS[0], s.pickRandom().digits);
        assertNull(s.removeCurrent());
        assertNull(s.current());
    }

    // ---- the app ----

    @Test
    public void manifestOnlyAsksForInternet() throws Exception {
        PackageInfo pi = app.getPackageManager().getPackageInfo(app.getPackageName(), PackageManager.GET_PERMISSIONS);
        assertArrayEquals(new String[]{"android.permission.INTERNET"}, pi.requestedPermissions);
    }

    @Test
    public void noNetworkWithoutTheButton() {
        cache(NUMBERS);
        ActivityController<MainActivity> ac = launch();
        ac.pause().stop().restart().start().resume();
        ShadowLooper.idleMainLooper();
        click(ac.get(), R.id.btn_other);
        click(ac.get(), R.id.btn_bad);
        click(ac.get(), R.id.row_removed);
        ac.pause().stop().destroy();
        assertTrue("requests: " + site.requests, site.requests.isEmpty());
    }

    @Test
    public void emptyAppGetsCardsOnTap() {
        MainActivity a = launch().get();
        assertEquals("No cards on this phone", text(a, R.id.tv_count));
        assertEquals(View.VISIBLE, a.findViewById(R.id.tv_empty).getVisibility());
        assertEquals(View.GONE, a.findViewById(R.id.barcode).getVisibility());
        assertFalse(a.findViewById(R.id.btn_bad).isEnabled());

        click(a, R.id.row_refill);
        assertEquals(5, site.requests.size());
        assertEquals("4 cards on this phone", text(a, R.id.tv_count));
        assertEquals(View.VISIBLE, a.findViewById(R.id.barcode).getVisibility());
        assertTrue(summary(a, R.id.row_refill), summary(a, R.id.row_refill).contains("4 cards from randombonuskaart.nl, 4 new"));
        assertTrue(Arrays.asList(NUMBERS).contains(Ean13.decode(shown(a))));
        assertTrue(text(a, R.id.tv_ref).startsWith("randombonuskaart.nl #"));
        assertEquals("Cards updated", ShadowToast.getTextOfLatestToast());
    }

    @Test
    public void failedRefillKeepsCache() {
        cache(NUMBERS[0], NUMBERS[1]);
        site.fail = new IOException("Unable to resolve host");
        MainActivity a = launch().get();
        click(a, R.id.row_refill);
        assertEquals("2 cards on this phone", text(a, R.id.tv_count));
        assertTrue(summary(a, R.id.row_refill), summary(a, R.id.row_refill).contains("failed (Unable to resolve host)"));
        assertEquals("Could not get cards", ShadowToast.getTextOfLatestToast());
        assertEquals(View.VISIBLE, a.findViewById(R.id.barcode).getVisibility());
    }

    @Test
    public void eachOpenShowsARandomOtherCard() {
        cache(NUMBERS);
        ActivityController<MainActivity> ac = launch();
        Set<String> seen = new HashSet<>();
        String last = shown(ac.get());
        seen.add(last);
        for (int i = 0; i < 30; i++) {
            ac.pause().stop().restart().start().resume();
            ShadowLooper.idleMainLooper();
            String now = shown(ac.get());
            assertNotEquals(last, now);
            seen.add(now);
            last = now;
        }
        assertEquals(4, seen.size());
    }

    @Test
    public void rotationKeepsTheCard() {
        cache(NUMBERS);
        ActivityController<MainActivity> ac = launch();
        String before = shown(ac.get());
        ac.recreate();
        ShadowLooper.idleMainLooper();
        assertEquals(before, shown(ac.get()));
    }

    @Test
    public void otherCardButton() {
        cache(NUMBERS);
        MainActivity a = launch().get();
        String before = shown(a);
        click(a, R.id.btn_other);
        assertNotEquals(before, shown(a));
    }

    @Test
    public void didntWorkRemovesAndCanBeUndone() {
        cache(NUMBERS);
        MainActivity a = launch().get();
        String bad = shown(a);
        click(a, R.id.btn_bad);
        assertEquals("3 cards on this phone", text(a, R.id.tv_count));
        assertNotEquals(bad, shown(a));
        assertEquals("Removed. 3 cards left.", ShadowToast.getTextOfLatestToast());
        assertEquals("1 card. Tap to put back.", summary(a, R.id.row_removed));

        // A refill leaves it out.
        click(a, R.id.row_refill);
        assertEquals("3 cards on this phone", text(a, R.id.tv_count));

        click(a, R.id.row_removed);
        assertEquals("4 cards on this phone", text(a, R.id.tv_count));
        assertTrue(summary(a, R.id.row_removed).startsWith("None"));
    }

    @Test
    public void removingTheLastCard() {
        cache(NUMBERS[0]);
        MainActivity a = launch().get();
        assertFalse("one card: nothing to switch to", a.findViewById(R.id.btn_other).isEnabled());
        click(a, R.id.btn_bad);
        assertEquals("No cards on this phone", text(a, R.id.tv_count));
        assertEquals(View.VISIBLE, a.findViewById(R.id.tv_empty).getVisibility());
        assertEquals("Removed. No cards left: tap Get cards.", ShadowToast.getTextOfLatestToast());
    }

    @Test
    public void fullBrightnessWhileACardShows() {
        cache(NUMBERS);
        MainActivity a = launch().get();
        WindowManager.LayoutParams lp = a.getWindow().getAttributes();
        assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL, lp.screenBrightness, 0.001);
        assertTrue((lp.flags & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0);

        click(a, R.id.row_bright);
        assertFalse(p.fullBrightness());
        lp = a.getWindow().getAttributes();
        assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE, lp.screenBrightness, 0.001);
        assertEquals(0, lp.flags & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Test
    public void noBrightnessWithoutACard() {
        MainActivity a = launch().get();
        assertEquals(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
                a.getWindow().getAttributes().screenBrightness, 0.001);
    }

    @Test
    public void tapOpensFullScreenAndBackCloses() {
        cache(NUMBERS);
        ActivityController<MainActivity> ac = launch();
        MainActivity a = ac.get();
        click(a, R.id.card_barcode);
        assertEquals(View.VISIBLE, a.findViewById(R.id.overlay).getVisibility());
        assertEquals(shown(a), ((BarcodeView) a.findViewById(R.id.barcode_big)).modules());
        a.onBackPressed();
        assertEquals(View.GONE, a.findViewById(R.id.overlay).getVisibility());
        assertFalse(a.isFinishing());
        click(a, R.id.card_barcode);
        click(a, R.id.overlay);
        assertEquals(View.GONE, a.findViewById(R.id.overlay).getVisibility());
    }

    @Test
    public void barsAreWholePixels() {
        assertEquals(0, BarcodeView.moduleWidth(100, 95));
        assertEquals(8, BarcodeView.moduleWidth(1000, 95));      // 117 modules incl. quiet zones
        assertEquals(9, BarcodeView.moduleWidth(1080, 95));
    }
}
