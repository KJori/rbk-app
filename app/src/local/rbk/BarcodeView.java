package local.rbk;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/**
 * Draws a barcode as black bars on white, with every module a whole number of pixels wide
 * (blurred edges make scanners slow) and a quiet zone left and right.
 */
public class BarcodeView extends View {
    /** EAN-13 asks for 11 modules left and 7 right; 11 on both sides keeps it centred. */
    static final int QUIET = 11;

    private String modules = "";
    private String text;
    private final Paint bar = new Paint();
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);

    public BarcodeView(Context c, AttributeSet a) {
        super(c, a);
        bar.setColor(Color.BLACK);
        bar.setStyle(Paint.Style.FILL);
        label.setColor(Color.BLACK);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.MONOSPACE);
    }

    /** Shows an EAN-13 card; null clears. */
    void show(Card c) {
        modules = c == null ? "" : Ean13.encode(c.digits);
        text = c == null ? null : c.spaced();
        setContentDescription(text == null ? "No barcode" : "Barcode " + text);
        invalidate();
    }

    String modules() { return modules; }

    /** Pixels per module for a given view width; 0 if the barcode does not fit. */
    static int moduleWidth(int width, int modules) {
        if (modules <= 0) return 0;
        return width / (modules + 2 * QUIET);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth() - getPaddingLeft() - getPaddingRight();
        int h = getHeight() - getPaddingTop() - getPaddingBottom();
        c.drawColor(Color.WHITE);
        int mw = Math.max(1, moduleWidth(w, modules.length()));
        if (modules.isEmpty()) return;
        int total = mw * modules.length();
        int left = getPaddingLeft() + (w - total) / 2;
        float textSize = text == null ? 0 : Math.min(h * 0.16f, total / 15f * 1.6f);
        label.setTextSize(textSize);
        int barBottom = getPaddingTop() + h - (text == null ? 0 : Math.round(textSize * 1.25f));
        int i = 0;
        while (i < modules.length()) {
            if (modules.charAt(i) == '1') {
                int j = i;
                while (j < modules.length() && modules.charAt(j) == '1') j++;
                c.drawRect(left + i * mw, getPaddingTop(), left + j * mw, barBottom, bar);
                i = j;
            } else {
                i++;
            }
        }
        if (text != null) c.drawText(text, left + total / 2f, getPaddingTop() + h - textSize * 0.2f, label);
    }
}
