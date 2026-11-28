package local.rbk;

/** EAN-13: check digit, encoding to a 95-module bar pattern, and decoding a pattern back to digits. */
final class Ean13 {
    private Ean13() {}

    static final int MODULES = 95;

    // Left-hand odd (L), left-hand even (G) and right-hand (R) patterns, 1 = bar.
    private static final String[] L = {"0001101", "0011001", "0010011", "0111101", "0100011",
            "0110001", "0101111", "0111011", "0110111", "0001011"};
    private static final String[] G = {"0100111", "0110011", "0011011", "0100001", "0011101",
            "0111001", "0000101", "0010001", "0001001", "0010111"};
    private static final String[] R = {"1110010", "1100110", "1101100", "1000010", "1011100",
            "1001110", "1010000", "1000100", "1001000", "1110100"};
    /** Which of the six left digits use G, per first digit. */
    private static final String[] PARITY = {"LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG",
            "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL"};

    static int checkDigit(String first12) {
        int sum = 0;
        for (int i = 0; i < 12; i++) {
            int d = first12.charAt(i) - '0';
            sum += (i % 2 == 0) ? d : 3 * d;
        }
        return (10 - sum % 10) % 10;
    }

    static boolean valid(String s) {
        if (s == null || !s.matches("\\d{13}")) return false;
        return checkDigit(s.substring(0, 12)) == s.charAt(12) - '0';
    }

    /** 95 modules ("1" bar, "0" space), without quiet zones. */
    static String encode(String digits) {
        if (!valid(digits)) throw new IllegalArgumentException("not a valid EAN-13: " + digits);
        String parity = PARITY[digits.charAt(0) - '0'];
        StringBuilder b = new StringBuilder("101");
        for (int i = 1; i <= 6; i++) {
            int d = digits.charAt(i) - '0';
            b.append(parity.charAt(i - 1) == 'L' ? L[d] : G[d]);
        }
        b.append("01010");
        for (int i = 7; i <= 12; i++) b.append(R[digits.charAt(i) - '0']);
        b.append("101");
        return b.toString();
    }

    /** Digits for a 95-module pattern (leading/trailing spaces allowed), or null if it is not valid EAN-13. */
    static String decode(String modules) {
        String m = trim(modules);
        if (m.length() != MODULES) return null;
        if (!m.startsWith("101") || !m.endsWith("101") || !m.substring(45, 50).equals("01010")) return null;
        StringBuilder digits = new StringBuilder("?");
        StringBuilder parity = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            String sym = m.substring(3 + 7 * i, 10 + 7 * i);
            int d = indexOf(L, sym);
            if (d >= 0) {
                parity.append('L');
            } else {
                d = indexOf(G, sym);
                if (d < 0) return null;
                parity.append('G');
            }
            digits.append((char) ('0' + d));
        }
        int first = indexOf(PARITY, parity.toString());
        if (first < 0) return null;
        digits.setCharAt(0, (char) ('0' + first));
        for (int i = 0; i < 6; i++) {
            int d = indexOf(R, m.substring(50 + 7 * i, 57 + 7 * i));
            if (d < 0) return null;
            digits.append((char) ('0' + d));
        }
        String s = digits.toString();
        return valid(s) ? s : null;
    }

    /** Strips leading and trailing spaces ("0") from a module pattern. */
    static String trim(String modules) {
        int a = modules.indexOf('1');
        int b = modules.lastIndexOf('1');
        return a < 0 ? "" : modules.substring(a, b + 1);
    }

    private static int indexOf(String[] table, String s) {
        for (int i = 0; i < table.length; i++) if (table[i].equals(s)) return i;
        return -1;
    }
}
