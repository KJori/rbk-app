package local.rbk;

import java.util.ArrayList;
import java.util.List;

/** One loyalty card: where it came from and the barcode to show. */
final class Card {
    /** Source id (see {@link Sources}). */
    final String source;
    /** Where in the source it was found, for display (for example "#2"). */
    final String ref;
    /** 13 digits when the barcode is an EAN-13, else null. */
    final String digits;
    /** Bar pattern without quiet zones, "1" bar and "0" space. */
    final String modules;

    Card(String source, String ref, String digits, String modules) {
        this.source = source;
        this.ref = ref;
        this.digits = digits;
        this.modules = modules;
    }

    static Card ofDigits(String source, String ref, String digits) {
        return new Card(source, ref, digits, Ean13.encode(digits));
    }

    /** Identity: the same barcode is the same card, whichever source or position it came from. */
    String key() { return digits != null ? digits : modules; }

    /** "2 620000 123455" for an EAN-13. */
    String spaced() {
        if (digits == null || digits.length() != 13) return digits;
        return digits.charAt(0) + " " + digits.substring(1, 7) + " " + digits.substring(7);
    }

    String serialize() {
        return clean(source) + "\t" + clean(ref) + "\t" + (digits == null ? "" : digits) + "\t" + modules;
    }

    static Card parse(String line) {
        String[] f = line.split("\t", -1);
        if (f.length != 4 || !f[3].matches("[01]+")) return null;
        return new Card(f[0], f[1], f[2].isEmpty() ? null : f[2], f[3]);
    }

    static String serialize(List<Card> cards) {
        StringBuilder b = new StringBuilder();
        for (Card c : cards) b.append(c.serialize()).append('\n');
        return b.toString();
    }

    static List<Card> parseAll(String s) {
        List<Card> out = new ArrayList<>();
        if (s == null) return out;
        for (String line : s.split("\n")) {
            Card c = line.isEmpty() ? null : parse(line);
            if (c != null) out.add(c);
        }
        return out;
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ');
    }
}
