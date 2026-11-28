package local.rbk;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * randombonuskaart.nl. Its config.js says how many distinct barcodes there are ("codes: 4"); every card
 * ID on the site maps to /codes/(ID % codes).svg. So one refill fetches the config and each SVG once.
 */
final class RandomBonuskaart implements CardSource {
    static final String ID = "randombonuskaart.nl";
    static final String BASE = "https://randombonuskaart.nl";
    private static final Pattern CODES = Pattern.compile("\\bcodes\\s*:\\s*(\\d+)");

    /** Decodes an embedded raster image to one row of luminance; set by the app (needs Android's BitmapFactory). */
    interface RowReader {
        int[] middleRow(byte[] image);
    }

    static RowReader rowReader = null;

    @Override public String id() { return ID; }

    @Override public String name() { return "randombonuskaart.nl"; }

    @Override public String about() { return "A few bonuskaarten shared by everyone who uses the site"; }

    static int codeCount(String configJs) throws IOException {
        Matcher m = CODES.matcher(configJs);
        if (!m.find()) throw new IOException("randombonuskaart.nl changed: no card count in config.js");
        int n = Integer.parseInt(m.group(1));
        if (n < 1) throw new IOException("randombonuskaart.nl lists no cards");
        return Math.min(n, CardStore.MAX);
    }

    @Override
    public List<Card> fetch(Net.Http http) throws IOException {
        int n = codeCount(http.get(BASE + "/config.js"));
        List<Card> out = new ArrayList<>();
        int unreadable = 0;
        IOException firstError = null;
        for (int i = 0; i < n; i++) {
            String svg;
            try {
                svg = http.get(BASE + "/codes/" + i + ".svg");
            } catch (IOException e) {
                if (firstError == null) firstError = e;
                continue;
            }
            Card c = fromSvg(svg, "#" + i);
            if (c == null) unreadable++;
            else out.add(c);
        }
        if (out.isEmpty()) {
            if (firstError != null) throw firstError;
            throw new IOException("Could not read the barcode in " + unreadable + " of " + n + " files");
        }
        return out;
    }

    static Card fromSvg(String svg, String ref) {
        SvgBarcode.Result r = SvgBarcode.parse(svg);
        if (r == null) return null;
        if (r.imageBase64 != null) {
            if (rowReader == null) return null;
            byte[] img;
            try {
                img = android.util.Base64.decode(r.imageBase64, android.util.Base64.DEFAULT);
            } catch (IllegalArgumentException e) {
                return null;
            }
            int[] row = rowReader.middleRow(img);
            if (row == null) return null;
            String modules = Bars.toModules(Bars.fromRow(row));
            String digits = Ean13.decode(modules);
            if (digits != null) return Card.ofDigits(ID, ref, digits);
            return modules.length() >= 20 ? new Card(ID, ref, null, Ean13.trim(modules)) : null;
        }
        return new Card(ID, ref, r.digits, r.modules);
    }
}
