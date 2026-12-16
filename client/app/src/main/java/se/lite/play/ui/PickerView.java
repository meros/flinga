package se.lite.play.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The universal picker (Surface 3): one floating right-aligned sheet, {@link Theme#PICKER_W} wide, inset
 * cleanly inside the screen's safe area, over the video or the browser, for every contextual question the
 * app asks.
 *
 * Long sheets clip and scroll cleanly inside the card so the focused row and pinned footer hint are always
 * visible (never spilling onto the video). Value rows cycle inline with OK or ← → (drawn with subtle ‹ ›
 * affordances when focused), checked options carry an accent checkmark, and the footer hint adapts to the
 * focused row with bold key glyphs.
 */
public final class PickerView extends View {
    /** One row: a cycleable value, an action/option (optionally checked), a note, or a group header. */
    public static final class Row {
        public static final int VALUE = 0, ACTION = 1, NOTE = 2, HEADER = 3;
        public final String label, value;
        public final int kind;
        public final Object key;
        public final boolean dim;
        public final boolean checked;

        public Row(String label, String value, int kind, Object key, boolean dim) {
            this(label, value, kind, key, dim, false);
        }

        public Row(String label, String value, int kind, Object key, boolean dim, boolean checked) {
            this.label = label;
            this.value = value;
            this.kind = kind;
            this.key = key;
            this.dim = dim;
            this.checked = checked;
        }

        public static Row value(String label, String value, Object key) {
            return new Row(label, value, VALUE, key, false, false);
        }

        public static Row action(String label, Object key) {
            return new Row(label, null, ACTION, key, false, false);
        }

        public static Row option(String label, String value, boolean checked, Object key) {
            return new Row(label, value, ACTION, key, false, checked);
        }

        public static Row note(String label) {
            return new Row(label, null, NOTE, null, false, false);
        }

        public static Row header(String label) {
            return new Row(label, null, HEADER, null, false, false);
        }
    }

    private static final int SURFACE_TRANSPARENT = Theme.SURFACE & 0x00FFFFFF;

    private final Surface surf = new Surface();
    private final TextPaint eyebrowP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titleP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint rowP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint valueP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint keyP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint hintP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint scrim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint checkP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fadeP = new Paint();
    private final Path checkPath = new Path();
    private final RectF rect = new RectF();
    private final Map<String, RectF> drawn = new LinkedHashMap<>();
    private final int sheetW, pad, rowH, headerRowH, noteRowH, radius, cardRadius, eyebrowH, titleH, hintH,
            safeX, safeY, spS, spM, spL, fadeH, checkSz;

    private String eyebrow = "Alternativ", title = "";
    private List<Row> rows = new ArrayList<>();
    private int focus;
    private float scrollY;
    private Runnable onClose;

    public PickerView(Context c) {
        super(c);
        sheetW = Theme.dp(c, Theme.PICKER_W);
        pad = Theme.dp(c, Theme.PICKER_PAD);
        rowH = Theme.dp(c, Theme.PICKER_ROW_H);
        headerRowH = Theme.dp(c, 34);
        noteRowH = Theme.dp(c, 56);
        radius = Theme.dp(c, Theme.R_M);
        cardRadius = Theme.dp(c, Theme.R_L);
        safeX = Theme.dp(c, Theme.SAFE_X);
        safeY = Theme.dp(c, Theme.SAFE_Y);
        spS = Theme.dp(c, Theme.SP_S);
        spM = Theme.dp(c, Theme.SP_M);
        spL = Theme.dp(c, Theme.SP_L);
        eyebrowH = Theme.dp(c, 22);
        titleH = Theme.dp(c, 36);
        hintH = Theme.dp(c, 28);
        fadeH = Theme.dp(c, 24);
        checkSz = Theme.dp(c, 14);
        eyebrowP.setTextSize(Theme.sp(c, Theme.TEXT_CAPTION));
        eyebrowP.setTypeface(Theme.BOLD);
        eyebrowP.setLetterSpacing(0.08f);
        titleP.setTextSize(Theme.sp(c, Theme.TEXT_TITLE));
        titleP.setTypeface(Theme.MEDIUM);
        rowP.setTextSize(Theme.sp(c, Theme.TEXT_BODY));
        rowP.setTypeface(Theme.REGULAR);
        rowP.setFontFeatureSettings("tnum");
        valueP.setTextSize(Theme.sp(c, Theme.TEXT_LABEL));
        valueP.setTypeface(Theme.MEDIUM);
        valueP.setFontFeatureSettings("tnum");
        keyP.setTextSize(Theme.sp(c, Theme.TEXT_CAPTION));
        keyP.setTypeface(Theme.BOLD);
        hintP.setTextSize(Theme.sp(c, Theme.TEXT_CAPTION));
        hintP.setTypeface(Theme.REGULAR);
        scrim.setColor(0xB3000000);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(Theme.dp(c, 1));
        border.setColor(0x29FFFFFF);
        checkP.setStyle(Paint.Style.STROKE);
        checkP.setStrokeWidth(Theme.dp(c, 2.2f));
        checkP.setStrokeCap(Paint.Cap.ROUND);
        checkP.setStrokeJoin(Paint.Join.ROUND);
        setContentDescription("Alternativ");
    }

    // ---- Binding ------------------------------------------------------------------------

    public void setContent(String eyebrow, String title, List<Row> rows, int focus) {
        this.eyebrow = eyebrow == null ? "Alternativ" : eyebrow;
        this.title = title == null ? "" : title;
        this.rows = rows == null ? new ArrayList<>() : rows;
        this.focus = focus;
        this.scrollY = 0;
        clamp();
        setContentDescription(this.eyebrow);
        invalidate();
    }

    public void setFocus(int f) {
        focus = f;
        clamp();
        invalidate();
    }

    /** Runs after the picker closes (the focus returns to what opened it: the grid, the strip's pill). */
    public void setOnClose(Runnable r) {
        onClose = r;
    }

    public Runnable onClose() {
        return onClose;
    }

    /** The eyebrow as set last (harness: one sheet convention, Y7). */
    public String eyebrowForTest() {
        return eyebrow;
    }

    /** The eyebrow changes in place (the Nästa avsnitt countdown: text only, no re-layout). */
    public void setEyebrow(String e) {
        eyebrow = e == null ? "Alternativ" : e;
        invalidate();
    }

    public int focus() {
        return focus;
    }

    public int rowCount() {
        return rows.size();
    }

    public Row row(int i) {
        return i >= 0 && i < rows.size() ? rows.get(i) : null;
    }

    /** The first row that can take the focus, or -1. */
    public int firstSelectable() {
        for (int i = 0; i < rows.size(); i++) {
            int k = rows.get(i).kind;
            if (k == Row.VALUE || k == Row.ACTION) return i;
        }
        return -1;
    }

    /** The next selectable row in direction {@code d}, clamped; -1 when there is none. */
    public int move(int d) {
        int i = focus;
        for (int n = 0; n < rows.size(); n++) {
            i += d;
            if (i < 0 || i >= rows.size()) break;
            int k = rows.get(i).kind;
            if (k == Row.VALUE || k == Row.ACTION) return i;
        }
        return focus >= 0 && focus < rows.size() ? focus : firstSelectable();
    }

    private void clamp() {
        int k = focus >= 0 && focus < rows.size() ? rows.get(focus).kind : -1;
        if (k != Row.VALUE && k != Row.ACTION) focus = firstSelectable();
    }

    /** The rects drawn last (sheet, rows, focus), for the geometry replay. */
    public Map<String, RectF> debugRects() {
        Map<String, RectF> out = new LinkedHashMap<>();
        for (Map.Entry<String, RectF> e : drawn.entrySet()) out.put(e.getKey(), new RectF(e.getValue()));
        return out;
    }

    // ---- Layout -------------------------------------------------------------------------

    private int heightOf(Row r) {
        return r.kind == Row.HEADER ? headerRowH : r.kind == Row.NOTE ? noteRowH : rowH;
    }

    private int rowsTotalHeight() {
        int h = 0;
        for (Row r : rows) h += heightOf(r);
        return h;
    }

    private int chromeHeight() {
        return pad + eyebrowH + titleH + spM + spM + spM + hintH + pad;
    }

    private int sheetHeight() {
        return chromeHeight() + rowsTotalHeight();
    }

    /** Keeps the focused row (and any group header immediately above it) inside the scrollable rows band. */
    private void keepFocusVisible(float viewH, float totalH) {
        if (totalH <= viewH) {
            scrollY = 0;
            return;
        }
        float rowTop = 0, rowBottom = 0, blockTop = 0;
        float y = 0;
        for (int i = 0; i < rows.size(); i++) {
            int rh = heightOf(rows.get(i));
            if (i == focus) {
                rowTop = y;
                rowBottom = y + rh;
                blockTop = i > 0 && rows.get(i - 1).kind == Row.HEADER ? y - headerRowH : rowTop;
                break;
            }
            y += rh;
        }
        float margin = Math.min(fadeH, Math.max(0, (viewH - (rowBottom - rowTop)) / 2f));
        if (blockTop - scrollY < (blockTop > 0 ? margin : 0)) {
            scrollY = Math.max(0, blockTop - (blockTop > 0 ? margin : 0));
        } else if (rowBottom - scrollY > viewH - (rowBottom < totalH ? margin : 0)) {
            scrollY = rowBottom - viewH + (rowBottom < totalH ? margin : 0);
        }
        scrollY = Math.max(0, Math.min(totalH - viewH, scrollY));
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getMode(wSpec) == MeasureSpec.UNSPECIFIED ? sheetW : MeasureSpec.getSize(wSpec);
        int h = MeasureSpec.getMode(hSpec) == MeasureSpec.UNSPECIFIED ? sheetHeight() + 2 * safeY
                : MeasureSpec.getSize(hSpec);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas c) {
        drawn.clear();
        int w = getWidth(), h = getHeight();
        c.drawRect(0, 0, w, h, scrim);
        int sw = Math.min(sheetW, w - 2 * safeX);
        int maxH = h - 2 * safeY;
        int sh = Math.min(sheetHeight(), maxH);
        float rightEdge = w - safeX;
        float left = rightEdge - sw;
        float top = Math.max(safeY, (h - sh) / 2f);
        rect.set(left, top, rightEdge, top + sh);
        float st1 = Math.max(1f, Theme.dp(getContext(), 1));
        surf.drawSheet(c, rect, cardRadius, st1, Theme.dp(getContext(), 6));
        drawn.put("sheet", new RectF(rect));

        float x = left + pad, right = rightEdge - pad;
        float y = top + pad;

        // Pinned header: eyebrow + title + subtle hairline divider
        Paint.FontMetrics em = eyebrowP.getFontMetrics(), tm = titleP.getFontMetrics();
        eyebrowP.setColor(Theme.ACCENT_ON_DARK);
        drawCut(c, eyebrow.toUpperCase(Locale.forLanguageTag("sv-SE")), eyebrowP, x, right,
                y + eyebrowH / 2f - (em.ascent + em.descent) / 2f);
        y += eyebrowH;
        titleP.setColor(Theme.TEXT);
        drawCut(c, title, titleP, x, right, y + titleH / 2f - (tm.ascent + tm.descent) / 2f);
        y += titleH + spM;
        float dividerY = y;
        fill.setColor(Theme.HAIRLINE);
        c.drawRect(x, dividerY, right, dividerY + Math.max(1, Theme.dp(getContext(), 1)), fill);

        float contentTop = dividerY + spM;
        float footerTop = top + sh - pad - hintH;
        float footerDividerY = footerTop - spM;
        float contentBottom = footerDividerY;
        float viewH = Math.max(1, contentBottom - contentTop);
        float totalH = rowsTotalHeight();
        keepFocusVisible(viewH, totalH);

        // Scrollable rows area (clipped cleanly inside the sheet)
        c.save();
        c.clipRect(left, contentTop, rightEdge, contentBottom);
        Paint.FontMetrics rm = rowP.getFontMetrics(), vm = valueP.getFontMetrics();
        float ry = contentTop - scrollY;
        float innerW = right - x;
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            int rh = heightOf(r);
            if (ry + rh > contentTop && ry < contentBottom) {
                if (r.kind == Row.HEADER) {
                    eyebrowP.setColor(Theme.TEXT_3);
                    drawCut(c, r.label.toUpperCase(Locale.forLanguageTag("sv-SE")), eyebrowP, x + spS, right,
                            ry + rh - spS - em.descent);
                    drawn.put("row" + i, new RectF(x, ry, right, ry + rh));
                } else if (r.kind == Row.NOTE) {
                    rowP.setColor(Theme.TEXT_2);
                    CharSequence t = TextUtils.ellipsize(r.label, rowP, right - x, TextUtils.TruncateAt.END);
                    c.drawText(t, 0, t.length(), x, ry + rh / 2f - (rm.ascent + rm.descent) / 2f, rowP);
                    drawn.put("row" + i, new RectF(x, ry, right, ry + rh));
                } else {
                    rect.set(x, ry + Theme.dp(getContext(), 2), right, ry + rh - Theme.dp(getContext(), 2));
                    boolean f = i == focus;
                    if (f) {
                        surf.drawFocus(c, rect, radius, st1);
                        drawn.put("focus", new RectF(rect));
                    }
                    drawn.put("row" + i, new RectF(rect));

                    float padIn = spM;
                    float rightCursor = right - padIn;
                    float textCy = rect.centerY();

                    // Right side: optional checkmark (checked option), and optional value (with ‹ › on focused VALUE rows)
                    if (r.checked) {
                        drawCheck(c, rightCursor - checkSz, textCy, f ? Theme.ACCENT : Theme.ACCENT_ON_DARK);
                        rightCursor -= checkSz + spS;
                    }
                    if (r.value != null && !r.value.isEmpty()) {
                        boolean cycleCue = f && r.kind == Row.VALUE;
                        float maxValW = innerW * 0.54f;
                        String valText = cycleCue ? "‹  " + r.value + "  ›" : r.value;
                        CharSequence v = Ui.ellipsize(valText, valueP, maxValW);
                        float vw = valueP.measureText(v, 0, v.length());
                        valueP.setColor(f ? Theme.ON_FOCUS_2 : r.checked ? Theme.ACCENT_ON_DARK : Theme.TEXT_2);
                        c.drawText(v, 0, v.length(), rightCursor - vw, textCy - (vm.ascent + vm.descent) / 2f, valueP);
                        rightCursor -= vw + spM;
                    }

                    // Left side: label gets all remaining width up to rightCursor
                    rowP.setTypeface(f || r.checked ? Theme.MEDIUM : Theme.REGULAR);
                    rowP.setColor(f ? Theme.ON_FOCUS : r.dim ? Theme.TEXT_3 : r.checked ? Theme.TEXT : Theme.TEXT);
                    drawCut(c, r.label, rowP, x + padIn, Math.max(x + padIn, rightCursor),
                            textCy - (rm.ascent + rm.descent) / 2f);
                    rowP.setTypeface(Theme.REGULAR);
                }
            }
            ry += rh;
        }
        // Subtle top/bottom fade masks when rows scroll past the edge
        if (scrollY > 1) {
            fadeP.setShader(new LinearGradient(0, contentTop, 0, contentTop + fadeH,
                    Theme.SURFACE, SURFACE_TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawRect(left + Theme.dp(getContext(), 2), contentTop, rightEdge - Theme.dp(getContext(), 2), contentTop + fadeH, fadeP);
        }
        if (totalH - scrollY > viewH + 1) {
            fadeP.setShader(new LinearGradient(0, contentBottom - fadeH, 0, contentBottom,
                    SURFACE_TRANSPARENT, Theme.SURFACE, Shader.TileMode.CLAMP));
            c.drawRect(left + Theme.dp(getContext(), 2), contentBottom - fadeH, rightEdge - Theme.dp(getContext(), 2), contentBottom, fadeP);
        }
        c.restore();

        // Pinned footer divider + contextual bold-key hints
        fill.setColor(Theme.HAIRLINE);
        c.drawRect(x, footerDividerY, right, footerDividerY + Math.max(1, Theme.dp(getContext(), 1)), fill);
        Row cur = row(focus);
        String[] pairs = cur != null && cur.kind == Row.VALUE
                ? new String[] {"OK", "Välj", "← →", "Ändra", Theme.BACK, "Stäng"}
                : new String[] {"OK", "Välj", Theme.BACK, "Stäng"};
        drawFooterPairs(c, pairs, x, right, footerTop);
        drawn.put("hint", new RectF(x, footerTop, right, footerTop + hintH));
    }

    private void drawCheck(Canvas c, float left, float cy, int color) {
        float s = checkSz;
        checkPath.reset();
        checkPath.moveTo(left + s * 0.12f, cy + s * 0.04f);
        checkPath.lineTo(left + s * 0.42f, cy + s * 0.34f);
        checkPath.lineTo(left + s * 0.90f, cy - s * 0.30f);
        checkP.setColor(color);
        c.drawPath(checkPath, checkP);
    }

    private void drawFooterPairs(Canvas c, String[] pairs, float x, float right, float top) {
        Paint.FontMetrics fm = keyP.getFontMetrics();
        float b = top + hintH / 2f - (fm.ascent + fm.descent) / 2f;
        float hx = x;
        for (int i = 0; i + 1 < pairs.length && hx < right; i += 2) {
            if (!pairs[i].isEmpty()) {
                keyP.setColor(Theme.TEXT);
                c.drawText(pairs[i], hx, b, keyP);
                hx += keyP.measureText(pairs[i]) + spS;
            }
            hintP.setColor(Theme.TEXT_2);
            CharSequence t = Ui.ellipsize(pairs[i + 1], hintP, Math.max(0, right - hx));
            c.drawText(t, 0, t.length(), hx, b, hintP);
            hx += hintP.measureText(t, 0, t.length()) + spL;
        }
    }

    private void drawCut(Canvas c, String s, TextPaint p, float l, float r, float b) {
        if (s == null || s.isEmpty() || r <= l) return;
        CharSequence t = Ui.ellipsize(s, p, r - l);
        c.drawText(t, 0, t.length(), l, b, p);
    }
}
