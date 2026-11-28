package local.rbk;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the barcode out of an SVG file without rendering it. Understands the usual generator styles:
 * one rect per bar (optionally inside translated groups), stroked vertical lines (bwip-js), filled
 * rectangular sub-paths, and an embedded PNG (handed back for the caller to scan).
 */
final class SvgBarcode {
    private SvgBarcode() {}

    static final class Result {
        /** 13 digits if this is a valid EAN-13, else null. */
        final String digits;
        /** Module pattern without quiet zones ("1" bar, "0" space); "" if only an image was found. */
        final String modules;
        /** Base64 of an embedded raster image, when the SVG has no vector bars; else null. */
        final String imageBase64;

        Result(String digits, String modules, String imageBase64) {
            this.digits = digits;
            this.modules = modules;
            this.imageBase64 = imageBase64;
        }
    }

    private static final Pattern TAG = Pattern.compile("<(/?)([a-zA-Z][\\w:.-]*)((?:[^>\"']|\"[^\"]*\"|'[^']*')*)>");
    private static final Pattern ATTR = Pattern.compile("([\\w:.-]+)\\s*=\\s*(\"([^\"]*)\"|'([^']*)')");
    private static final Pattern NUM = Pattern.compile("[-+]?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?");
    private static final Pattern TEXT = Pattern.compile("<text\\b[^>]*>(.*?)</text>", Pattern.DOTALL);
    private static final Pattern IMAGE = Pattern.compile("data:image/(?:png|jpeg|jpg|gif|webp);base64,([A-Za-z0-9+/=\\s]+)");

    /** Inherited state of an element: x-only affine transform and paint. */
    private static final class State {
        double a = 1, b = 0;           // x' = a*x + b
        String fill = "#000000";
        String stroke = "none";
        double strokeWidth = 1;
        boolean hidden;

        State copy() {
            State s = new State();
            s.a = a;
            s.b = b;
            s.fill = fill;
            s.stroke = stroke;
            s.strokeWidth = strokeWidth;
            s.hidden = hidden;
            return s;
        }

        double x(double x) { return a * x + b; }
    }

    static Result parse(String svg) {
        List<Bars.Bar> bars = new ArrayList<>();
        Deque<State> stack = new ArrayDeque<>();
        stack.push(new State());
        Matcher m = TAG.matcher(svg);
        while (m.find()) {
            boolean closing = !m.group(1).isEmpty();
            String name = localName(m.group(2));
            String rest = m.group(3);
            boolean selfClosing = rest.trim().endsWith("/");
            if (closing) {
                if (isContainer(name) && stack.size() > 1) stack.pop();
                continue;
            }
            Map<String, String> at = attrs(rest);
            State st = stack.peek().copy();
            apply(st, at);
            if (isContainer(name) && !selfClosing) {
                stack.push(st);
                continue;
            }
            if (st.hidden) continue;
            switch (name) {
                case "rect":
                    rect(st, at, bars);
                    break;
                case "line":
                    line(st, at, bars);
                    break;
                case "path":
                    path(st, at.get("d"), bars);
                    break;
                case "polygon":
                    String pts = at.get("points");
                    if (pts != null) path(st, "M" + pts + "Z", bars);
                    break;
                default:
                    break;
            }
        }

        String modules = Bars.toModules(bars);
        String digits = Ean13.decode(modules);
        if (digits == null) digits = digitsFromText(svg);
        if (digits != null) return new Result(digits, Ean13.encode(digits), null);
        if (!modules.isEmpty() && modules.length() >= 20) return new Result(null, Ean13.trim(modules), null);
        Matcher im = IMAGE.matcher(svg);
        if (im.find()) return new Result(null, "", im.group(1).replaceAll("\\s", ""));
        return null;
    }

    /** A valid EAN-13 spelled out in the SVG's text elements (JsBarcode splits it over several). */
    static String digitsFromText(String svg) {
        StringBuilder all = new StringBuilder();
        Matcher t = TEXT.matcher(svg);
        while (t.find()) all.append(t.group(1).replaceAll("<[^>]*>", "").replaceAll("\\D", ""));
        String s = all.toString();
        for (int i = 0; i + 13 <= s.length(); i++) {
            String c = s.substring(i, i + 13);
            if (Ean13.valid(c)) return c;
        }
        return null;
    }

    private static boolean isContainer(String name) {
        return name.equals("g") || name.equals("svg") || name.equals("a") || name.equals("symbol");
    }

    private static String localName(String n) {
        int i = n.indexOf(':');
        return (i >= 0 ? n.substring(i + 1) : n).toLowerCase(Locale.ROOT);
    }

    private static Map<String, String> attrs(String s) {
        Map<String, String> out = new HashMap<>();
        Matcher m = ATTR.matcher(s);
        while (m.find()) out.put(localName(m.group(1)), m.group(3) != null ? m.group(3) : m.group(4));
        String style = out.get("style");
        if (style != null) {
            for (String decl : style.split(";")) {
                int c = decl.indexOf(':');
                if (c > 0) out.put(decl.substring(0, c).trim().toLowerCase(Locale.ROOT), decl.substring(c + 1).trim());
            }
        }
        return out;
    }

    private static void apply(State st, Map<String, String> at) {
        if (at.containsKey("fill")) st.fill = at.get("fill");
        if (at.containsKey("stroke")) st.stroke = at.get("stroke");
        if (at.containsKey("stroke-width")) {
            double w = num(at.get("stroke-width"), Double.NaN);
            if (!Double.isNaN(w)) st.strokeWidth = w;
        }
        if ("0".equals(at.get("fill-opacity"))) st.fill = "none";
        if ("0".equals(at.get("opacity")) || "none".equals(at.get("display"))
                || "hidden".equals(at.get("visibility"))) st.hidden = true;
        String tr = at.get("transform");
        if (tr != null) transform(st, tr);
    }

    /** Applies translate/scale/matrix in order; anything that rotates makes the element unreadable. */
    private static void transform(State st, String tr) {
        Matcher m = Pattern.compile("(\\w+)\\s*\\(([^)]*)\\)").matcher(tr);
        while (m.find()) {
            List<Double> n = nums(m.group(2));
            double oa = 1, ob = 0;
            switch (m.group(1)) {
                case "translate":
                    if (!n.isEmpty()) ob = n.get(0);
                    break;
                case "scale":
                    if (!n.isEmpty()) oa = n.get(0);
                    break;
                case "matrix":
                    if (n.size() == 6) {
                        if (Math.abs(n.get(1)) > 1e-9 || Math.abs(n.get(2)) > 1e-9) st.hidden = true;
                        oa = n.get(0);
                        ob = n.get(4);
                    }
                    break;
                default:
                    st.hidden = true;   // rotate/skew: not a horizontal barcode we can read this way
                    break;
            }
            st.b = st.a * ob + st.b;
            st.a = st.a * oa;
        }
    }

    static boolean dark(String paint) {
        if (paint == null) return true;
        String p = paint.trim().toLowerCase(Locale.ROOT).replace(" ", "");
        if (p.isEmpty() || p.equals("none") || p.equals("transparent")) return false;
        if (p.equals("white") || p.equals("#fff") || p.equals("#ffffff") || p.equals("#ffff") || p.equals("#ffffffff")) return false;
        if (p.startsWith("rgb(255,255,255") || p.startsWith("rgba(255,255,255")) return false;
        if (p.startsWith("#") && (p.length() == 7 || p.length() == 4)) {
            String h = p.length() == 4 ? "" + p.charAt(1) + p.charAt(1) + p.charAt(2) + p.charAt(2) + p.charAt(3) + p.charAt(3) : p.substring(1);
            try {
                int v = Integer.parseInt(h, 16);
                int lum = (299 * ((v >> 16) & 255) + 587 * ((v >> 8) & 255) + 114 * (v & 255)) / 1000;
                return lum < 128;
            } catch (NumberFormatException e) {
                return true;
            }
        }
        return true;
    }

    private static void rect(State st, Map<String, String> at, List<Bars.Bar> bars) {
        if (!dark(st.fill)) return;
        String ws = at.get("width"), hs = at.get("height");
        if (ws == null || hs == null || ws.contains("%") || hs.contains("%")) return;
        double x = num(at.get("x"), 0), w = num(ws, 0), h = num(hs, 0);
        if (w <= 0 || h <= 0) return;
        bars.add(new Bars.Bar(st.x(x), st.x(x + w), h));
    }

    private static void line(State st, Map<String, String> at, List<Bars.Bar> bars) {
        if (!dark(st.stroke) || st.strokeWidth <= 0) return;
        double x1 = num(at.get("x1"), 0), x2 = num(at.get("x2"), 0);
        double y1 = num(at.get("y1"), 0), y2 = num(at.get("y2"), 0);
        if (Math.abs(x1 - x2) > 1e-6) return;
        double half = st.strokeWidth / 2;
        bars.add(new Bars.Bar(st.x(x1 - half), st.x(x1 + half), Math.abs(y2 - y1)));
    }

    /** Vertical stroked segments become bars of stroke width; filled sub-paths that are plain rectangles become bars. */
    private static void path(State st, String d, List<Bars.Bar> bars) {
        if (d == null) return;
        boolean stroked = dark(st.stroke) && st.strokeWidth > 0;
        boolean filled = dark(st.fill);
        if (!stroked && !filled) return;

        Matcher tok = Pattern.compile("[MmLlHhVvZzCcSsQqTtAa]|" + NUM.pattern()).matcher(d);
        List<String> t = new ArrayList<>();
        while (tok.find()) t.add(tok.group());

        double cx = 0, cy = 0, sx = 0, sy = 0;
        List<double[]> sub = new ArrayList<>();
        boolean curved = false;
        char cmd = 'M';
        int i = 0;
        while (i < t.size()) {
            String s = t.get(i);
            if (Character.isLetter(s.charAt(0))) {
                cmd = s.charAt(0);
                i++;
                if (cmd == 'Z' || cmd == 'z') {
                    if (filled) addRect(st, sub, curved, bars);
                    cx = sx;
                    cy = sy;
                    sub = new ArrayList<>();
                    curved = false;
                    continue;
                }
            }
            boolean rel = Character.isLowerCase(cmd);
            char c = Character.toUpperCase(cmd);
            int need = c == 'H' || c == 'V' ? 1 : c == 'C' ? 6 : c == 'S' || c == 'Q' ? 4 : c == 'A' ? 7 : 2;
            if (i + need > t.size()) break;
            double[] v = new double[need];
            boolean ok = true;
            for (int k = 0; k < need; k++) {
                String n = t.get(i + k);
                if (Character.isLetter(n.charAt(0))) {
                    ok = false;
                    break;
                }
                v[k] = Double.parseDouble(n);
            }
            if (!ok) break;
            i += need;
            double nx = cx, ny = cy;
            switch (c) {
                case 'M':
                    if (filled) addRect(st, sub, curved, bars);
                    sub = new ArrayList<>();
                    curved = false;
                    nx = rel ? cx + v[0] : v[0];
                    ny = rel ? cy + v[1] : v[1];
                    sx = nx;
                    sy = ny;
                    sub.add(new double[]{nx, ny});
                    cx = nx;
                    cy = ny;
                    cmd = rel ? 'l' : 'L';   // further pairs after M are line-tos
                    continue;
                case 'L':
                    nx = rel ? cx + v[0] : v[0];
                    ny = rel ? cy + v[1] : v[1];
                    break;
                case 'H':
                    nx = rel ? cx + v[0] : v[0];
                    break;
                case 'V':
                    ny = rel ? cy + v[0] : v[0];
                    break;
                default:   // curves and arcs: never part of a bar
                    curved = true;
                    nx = rel ? cx + v[need - 2] : v[need - 2];
                    ny = rel ? cy + v[need - 1] : v[need - 1];
                    break;
            }
            if (stroked && (c == 'L' || c == 'V') && Math.abs(nx - cx) < 1e-6 && Math.abs(ny - cy) > 0) {
                double half = st.strokeWidth / 2;
                bars.add(new Bars.Bar(st.x(cx - half), st.x(cx + half), Math.abs(ny - cy)));
            }
            sub.add(new double[]{nx, ny});
            cx = nx;
            cy = ny;
        }
        if (filled) addRect(st, sub, curved, bars);
    }

    private static void addRect(State st, List<double[]> pts, boolean curved, List<Bars.Bar> bars) {
        if (curved || pts.size() < 4) return;
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (double[] p : pts) {
            minX = Math.min(minX, p[0]);
            maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]);
            maxY = Math.max(maxY, p[1]);
        }
        for (double[] p : pts) {
            boolean onX = Math.abs(p[0] - minX) < 1e-6 || Math.abs(p[0] - maxX) < 1e-6;
            boolean onY = Math.abs(p[1] - minY) < 1e-6 || Math.abs(p[1] - maxY) < 1e-6;
            if (!onX || !onY) return;   // not an axis-aligned rectangle
        }
        if (maxX - minX <= 0 || maxY - minY <= 0) return;
        bars.add(new Bars.Bar(st.x(minX), st.x(maxX), maxY - minY));
    }

    private static double num(String s, double def) {
        if (s == null) return def;
        Matcher m = NUM.matcher(s);
        return m.find() ? Double.parseDouble(m.group()) : def;
    }

    private static List<Double> nums(String s) {
        List<Double> out = new ArrayList<>();
        Matcher m = NUM.matcher(s);
        while (m.find()) out.add(Double.parseDouble(m.group()));
        return out;
    }
}
