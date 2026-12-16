package se.lite.play.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.View;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The browser's two lenses (Surface 2): one row of tabs at the top, {@link Theme#TAB_H} high, with a
 * fixed-slot focused-programme readout beside the tabs when browsing Tablå and a PiP frame at the right.
 *
 * The active lens is drawn with the focus fill while the tab row has the focus, and raised with a subtle
 * accent underline (not the focus look) while the focus is in the lens below it, so the active lens never
 * reads as focused by accident. ← → change the lens in place and keep the focus here; ↓ enters the lens;
 * Back from the lens comes here first (the one-press way up from any row). Drawn on one View, nothing
 * allocated per frame.
 */
public final class TabsView extends View {
    public static final int TABLA = 0, KATALOG = 1;
    private static final String[] LABELS = {"Tablå", "Katalog & Sök"};

    private final Surface surf = new Surface();
    private final TextPaint labelP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint infoTitleP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint infoMetaP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Map<String, RectF> drawn = new LinkedHashMap<>();
    private final int h, pad, radius, gap, safeX, safeY, pillH, pipW, pipGap, spXL, spS, barH;
    private int active = TABLA;
    private Runnable onLens;
    private String infoTitle = "", infoMeta = "", infoBadge = "";
    private boolean infoLive;

    public TabsView(Context c) {
        super(c);
        h = Theme.dp(c, Theme.TAB_H);
        pad = Theme.dp(c, Theme.TAB_PAD);
        gap = Theme.dp(c, Theme.SP_S);
        radius = Theme.dp(c, Theme.R_M);
        safeX = Theme.dp(c, Theme.SAFE_X);
        safeY = Theme.dp(c, Theme.SAFE_Y);
        pillH = Theme.dp(c, Theme.TAB_PILL_H);
        pipW = Theme.dp(c, Theme.PIP_W);
        pipGap = Theme.dp(c, Theme.SP_XL);
        spXL = Theme.dp(c, Theme.SP_XL);
        spS = Theme.dp(c, Theme.SP_S);
        barH = Theme.dp(c, 3);
        labelP.setTextSize(Theme.sp(c, Theme.TEXT_LABEL));
        labelP.setTypeface(Theme.MEDIUM);
        infoTitleP.setTextSize(Theme.sp(c, Theme.TEXT_BODY));
        infoTitleP.setTypeface(Theme.MEDIUM);
        infoTitleP.setFontFeatureSettings("tnum");
        infoMetaP.setTextSize(Theme.sp(c, Theme.TEXT_CAPTION));
        infoMetaP.setTypeface(Theme.REGULAR);
        infoMetaP.setFontFeatureSettings("tnum");
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(Theme.dp(c, 1));
        setFocusable(true); // ↑ from the top shelf reaches it; ↓ returns to the shelves
        setContentDescription("Tablå");
    }

    /** Sets the fixed-slot context readout beside the tabs (e.g. the focused Tablå block's full title and time). */
    public void setContextInfo(String title, String meta, String badge, boolean live) {
        String t = title == null ? "" : title;
        String m = meta == null ? "" : meta;
        String b = badge == null ? "" : badge;
        if (t.equals(infoTitle) && m.equals(infoMeta) && b.equals(infoBadge) && live == infoLive) return;
        infoTitle = t;
        infoMeta = m;
        infoBadge = b;
        infoLive = live;
        invalidate();
    }

    /** The D-pad moves between the lenses in place (← Tablå, → Katalog & Sök), as the key map says. */
    @Override
    public boolean onKeyDown(int code, android.view.KeyEvent e) {
        if (code == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
            setActive(TABLA);
            return true;
        }
        if (code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
            setActive(KATALOG);
            return true;
        }
        return super.onKeyDown(code, e);
    }

    /** The lens changed: the browser shows the other one (the activity owns the two views). */
    public void setOnLensChange(Runnable r) {
        onLens = r;
    }

    public void setActive(int lens) {
        int a = lens == KATALOG ? KATALOG : TABLA;
        if (active != a) {
            active = a;
            setContentDescription(LABELS[a]);
            invalidate();
            if (onLens != null) onLens.run();
        }
    }

    public int active() {
        return active;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), h);
    }

    /** The rects drawn last (the two tabs), for the geometry replay. */
    public Map<String, RectF> debugRects() {
        Map<String, RectF> out = new LinkedHashMap<>();
        for (Map.Entry<String, RectF> e : drawn.entrySet()) out.put(e.getKey(), new RectF(e.getValue()));
        return out;
    }

    private RectF pip;

    /** The chip's hole in the strip's background (px, in this view's coordinates), or null while no picture plays. */
    public void setPip(RectF r) {
        pip = r == null ? null : new RectF(r);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        drawn.clear();
        Ui.fillExcept(c, getWidth(), getHeight(), pip, Theme.BG);
        if (pip != null) { // a crisp hairline round the live PiP picture
            stroke.setColor(0x38FFFFFF);
            c.drawRect(pip.left - stroke.getStrokeWidth(), pip.top - stroke.getStrokeWidth(),
                    pip.right + stroke.getStrokeWidth(), pip.bottom + stroke.getStrokeWidth(), stroke);
        }
        float x = safeX;
        Paint.FontMetrics fm = labelP.getFontMetrics();
        for (int i = 0; i < LABELS.length; i++) {
            float w = labelP.measureText(LABELS[i]) + 2 * pad;
            rect.set(x, safeY, x + w, safeY + pillH);
            boolean on = i == active;
            float st1 = Math.max(1f, Theme.dp(getContext(), 1));
            if (on && isFocused()) { // the lens has the focus: the focus look (the focus is unmistakable)
                surf.drawFocus(c, rect, radius, st1);
                labelP.setColor(Theme.ON_FOCUS);
            } else if (on) { // the lens is shown but the focus is elsewhere: raised + subtle accent bar
                surf.drawCard(c, rect, radius, true, st1);
                fill.setColor(Theme.ACCENT_ON_DARK);
                float bx = x + pad;
                float br = x + w - pad;
                c.drawRoundRect(bx, rect.bottom - barH, br, rect.bottom, barH / 2f, barH / 2f, fill);
                labelP.setColor(Theme.TEXT);
            } else {
                surf.drawCard(c, rect, radius, false, st1);
                labelP.setColor(Theme.TEXT_2);
            }
            c.drawText(LABELS[i], x + pad, rect.centerY() - (fm.ascent + fm.descent) / 2f, labelP);
            drawn.put(i == TABLA ? "tabla" : "katalog", new RectF(rect));
            x += w + gap;
        }

        // Fixed-slot context readout for Tablå (full title + channel/time of the focused block, clear of the PiP slot).
        if (active == TABLA && !isFocused() && !infoTitle.isEmpty()) {
            float infoL = x + spXL;
            float infoR = getWidth() - safeX - pipW - pipGap;
            if (infoR - infoL > Theme.dp(getContext(), 140)) {
                Paint.FontMetrics itm = infoTitleP.getFontMetrics();
                Paint.FontMetrics imm = infoMetaP.getFontMetrics();
                float titleH = itm.descent - itm.ascent;
                float metaH = imm.descent - imm.ascent;
                float blockTop = safeY + (pillH - (titleH + metaH + Theme.dp(getContext(), 3))) / 2f;
                // Subtle vertical separator between tabs and context info
                fill.setColor(Theme.HAIRLINE);
                c.drawRect(infoL - spXL / 2f, safeY + spS, infoL - spXL / 2f + Theme.dp(getContext(), 1), safeY + pillH - spS, fill);
                infoTitleP.setColor(Theme.TEXT);
                CharSequence t = Ui.ellipsize(infoTitle, infoTitleP, infoR - infoL);
                float tb = blockTop - itm.ascent;
                c.drawText(t, 0, t.length(), infoL, tb, infoTitleP);
                float mb = blockTop + titleH + Theme.dp(getContext(), 3) - imm.ascent;
                float mx = infoL;
                if (!infoBadge.isEmpty()) {
                    infoMetaP.setTypeface(Theme.BOLD);
                    infoMetaP.setColor(infoLive ? Theme.ACCENT_ON_DARK : Theme.TEXT_2);
                    if (infoLive) {
                        float dr = Theme.dp(getContext(), 2.5f);
                        float dcy = mb + (imm.ascent + imm.descent) / 2f;
                        fill.setColor(Theme.ACCENT_ON_DARK);
                        c.drawCircle(mx + dr, dcy, dr, fill);
                        mx += dr * 2 + Theme.dp(getContext(), 5);
                    }
                    c.drawText(infoBadge, mx, mb, infoMetaP);
                    mx += infoMetaP.measureText(infoBadge) + Theme.dp(getContext(), 10);
                    infoMetaP.setTypeface(Theme.REGULAR);
                }
                if (!infoMeta.isEmpty() && mx < infoR) {
                    infoMetaP.setColor(Theme.TEXT_2);
                    CharSequence m = Ui.ellipsize(infoMeta, infoMetaP, infoR - mx);
                    c.drawText(m, 0, m.length(), mx, mb, infoMetaP);
                }
            }
        }
    }
}
