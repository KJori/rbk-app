package local.rbk;

import java.util.ArrayList;
import java.util.List;

/** One bonuskaart: its EAN-13 number and where it came from. */
final class Card {
    /** Source name, e.g. "randombonuskaart.nl". */
    final String source;
    /** Where in the source it was found, e.g. "#2". */
    final String ref;
    /** 13 digits, always a valid EAN-13. */
    final String digits;

    Card(String source, String ref, String digits) {
        if (!Ean13.valid(digits)) throw new IllegalArgumentException("not a valid EAN-13: " + digits);
        this.source = source;
        this.ref = ref;
        this.digits = digits;
    }

    /** "2 620000 123455" */
    String spaced() {
        return digits.charAt(0) + " " + digits.substring(1, 7) + " " + digits.substring(7);
    }

    static String serialize(List<Card> cards) {
        StringBuilder b = new StringBuilder();
        for (Card c : cards) b.append(c.source).append('\t').append(c.ref).append('\t').append(c.digits).append('\n');
        return b.toString();
    }

    static List<Card> parseAll(String s) {
        List<Card> out = new ArrayList<>();
        for (String line : s.split("\n")) {
            String[] f = line.split("\t", -1);
            // 1.0 stored a fourth column (the bars); only the digits matter.
            if (f.length >= 3 && Ean13.valid(f[2])) out.add(new Card(f[0], f[1], f[2]));
        }
        return out;
    }
}
