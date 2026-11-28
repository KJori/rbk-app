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
    static final String NAME = "randombonuskaart.nl";
    static final String BASE = "https://randombonuskaart.nl";
    /** Far more than the site has; guards against a broken config asking for thousands of files. */
    static final int MAX = 50;
    private static final Pattern CODES = Pattern.compile("\\bcodes\\s*:\\s*(\\d+)");

    @Override public String name() { return NAME; }

    static int codeCount(String configJs) throws IOException {
        Matcher m = CODES.matcher(configJs);
        if (!m.find()) throw new IOException("randombonuskaart.nl changed: no card count in config.js");
        int n = Integer.parseInt(m.group(1));
        if (n < 1) throw new IOException("randombonuskaart.nl lists no cards");
        return Math.min(n, MAX);
    }

    @Override
    public List<Card> fetch(Net.Http http) throws IOException {
        int n = codeCount(http.get(BASE + "/config.js"));
        List<Card> out = new ArrayList<>();
        IOException firstError = null;
        for (int i = 0; i < n; i++) {
            try {
                String digits = SvgBarcode.parse(http.get(BASE + "/codes/" + i + ".svg"));
                if (digits != null) out.add(new Card(NAME, "#" + i, digits));
            } catch (IOException e) {
                if (firstError == null) firstError = e;
            }
        }
        if (out.isEmpty()) {
            if (firstError != null) throw firstError;
            throw new IOException("could not read the barcode in any of the " + n + " files");
        }
        return out;
    }
}
