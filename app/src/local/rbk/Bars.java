package local.rbk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Turns the dark bars of a 1D barcode (x intervals in any unit) into a module pattern ("1" bar, "0" space). */
final class Bars {
    private Bars() {}

    /** A dark bar from x0 to x1 that is h tall (h is only used to drop short marks such as text). */
    static final class Bar {
        final double x0, x1, h;

        Bar(double a, double b, double h) {
            this.x0 = Math.min(a, b);
            this.x1 = Math.max(a, b);
            this.h = h;
        }

        double w() { return x1 - x0; }
    }

    /** Module pattern for the bars, or "" if there are none. */
    static String toModules(List<Bar> input) {
        List<Bar> bars = new ArrayList<>();
        double maxH = 0;
        for (Bar b : input) {
            if (b.w() > 0) {
                bars.add(b);
                maxH = Math.max(maxH, b.h);
            }
        }
        // Drop short marks (digits drawn as boxes, underlines); bars are all at least ~75 % of the guard height.
        List<Bar> tall = new ArrayList<>();
        for (Bar b : bars) if (maxH <= 0 || b.h >= 0.4 * maxH) tall.add(b);
        bars = tall;
        // Drop background boxes: a box that spans all other bars is not a bar.
        boolean dropped = true;
        while (dropped && bars.size() > 1) {
            dropped = false;
            Bar widest = Collections.max(bars, (a, b) -> Double.compare(a.w(), b.w()));
            double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
            for (Bar b : bars) {
                if (b == widest) continue;
                lo = Math.min(lo, b.x0);
                hi = Math.max(hi, b.x1);
            }
            if (widest.x0 <= lo && widest.x1 >= hi) {
                bars.remove(widest);
                dropped = true;
            }
        }
        if (bars.isEmpty()) return "";
        Collections.sort(bars, (a, b) -> Double.compare(a.x0, b.x0));

        // Merge touching or overlapping bars (some generators draw a wide bar as several thin ones).
        double minW = Double.MAX_VALUE;
        for (Bar b : bars) minW = Math.min(minW, b.w());
        double eps = 0.2 * minW;
        List<double[]> runs = new ArrayList<>();
        double s = bars.get(0).x0, e = bars.get(0).x1;
        for (int i = 1; i < bars.size(); i++) {
            Bar b = bars.get(i);
            if (b.x0 <= e + eps) {
                e = Math.max(e, b.x1);
            } else {
                runs.add(new double[]{s, e});
                s = b.x0;
                e = b.x1;
            }
        }
        runs.add(new double[]{s, e});

        // Alternating widths: bar, space, bar, ..., bar.
        List<Double> widths = new ArrayList<>();
        for (int i = 0; i < runs.size(); i++) {
            if (i > 0) widths.add(runs.get(i)[0] - runs.get(i - 1)[1]);
            widths.add(runs.get(i)[1] - runs.get(i)[0]);
        }
        double span = runs.get(runs.size() - 1)[1] - runs.get(0)[0];

        double unit = span / Ean13.MODULES;   // EAN-13: exactly 95 modules from first to last bar
        if (!fits(widths, unit)) {
            unit = Double.MAX_VALUE;
            for (double w : widths) unit = Math.min(unit, w);
        }
        StringBuilder m = new StringBuilder();
        for (int i = 0; i < widths.size(); i++) {
            int n = Math.max(1, (int) Math.round(widths.get(i) / unit));
            char c = (i % 2 == 0) ? '1' : '0';
            for (int k = 0; k < n; k++) m.append(c);
        }
        return m.toString();
    }

    private static boolean fits(List<Double> widths, double unit) {
        for (double w : widths) {
            double r = w / unit;
            if (r < 0.6 || Math.abs(r - Math.round(r)) > 0.3) return false;
        }
        return true;
    }

    /** Dark runs along one row of pixels (luminance 0..255), as bars of height 1. */
    static List<Bar> fromRow(int[] lum) {
        int lo = 255, hi = 0;
        for (int v : lum) {
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        List<Bar> out = new ArrayList<>();
        if (hi - lo < 64) return out;
        int t = (lo + hi) / 2;
        int start = -1;
        for (int i = 0; i <= lum.length; i++) {
            boolean dark = i < lum.length && lum[i] < t;
            if (dark && start < 0) start = i;
            if (!dark && start >= 0) {
                out.add(new Bar(start, i, 1));
                start = -1;
            }
        }
        return out;
    }
}
