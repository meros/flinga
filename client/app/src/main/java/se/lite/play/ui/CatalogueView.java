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

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The catalogue lens (Surface 2, "Katalog & Sök"): the search field and shelves of fixed 16:9 cards.
 *
 * Geometry is fixed (E6): every card of a layout has one size, every shelf row one stride, and a title is
 * ellipsized inside its reserved lines. Poster bitmaps are clipped to rounded corners, cards carry subtle
 * machined-glass rim highlights and a bottom vignette under progress bars, scrolled edges fade smoothly
 * into {@link Theme#BG}, and the footer renders bold key glyphs matching the rest of the app.
 */
public final class CatalogueView extends View {
    /** One poster: a title, a secondary line and the image key (null: the placeholder). */
    public static final class Card {
        public final String title, sub, imageKey;
        public final String key;
        public final float progress;
        /** A programme on air: its slot (epoch ms), so the lane follows the clock as it is drawn (U16); 0 otherwise. */
        public final long startMs, endMs;

        public Card(String key, String title, String sub, String imageKey, float progress) {
            this(key, title, sub, imageKey, progress, 0, 0);
        }

        private Card(String key, String title, String sub, String imageKey, float progress, long startMs, long endMs) {
            this.key = key;
            this.title = title;
            this.sub = sub;
            this.imageKey = imageKey;
            this.progress = progress;
            this.startMs = startMs;
            this.endMs = endMs;
        }

        /** A channel's programme on air: the lane is the share of its slot that has passed, at every draw. */
        public static Card onAir(String key, String title, String sub, String imageKey, long startMs, long endMs) {
            return new Card(key, title, sub, imageKey, -1f, startMs, endMs);
        }

        /** The lane's fill at {@code t}: clamped to the slot, never past it; -1 for none. */
        public float progressAt(long t) {
            return endMs > startMs ? Progress.fraction(startMs, endMs, t) : progress;
        }
    }

    /** One shelf: an eyebrow and its cards. */
    public static final class Shelf {
        public final String title;
        public final java.util.List<Card> cards;

        public Shelf(String title, java.util.List<Card> cards) {
            this.title = title;
            this.cards = cards;
        }
    }

    private static final int BG_TRANSPARENT = Theme.BG & 0x00FFFFFF;

    private final Surface surf = new Surface();
    private final TextPaint shelfP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint titleP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint subP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint fieldP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint keyP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint hintP = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint fadeP = new Paint();
    private final Path clipPath = new Path();
    private final Path iconPath = new Path();
    private final RectF rect = new RectF();
    private final RectF dst = new RectF();
    private final Map<String, RectF> drawn = new LinkedHashMap<>();
    private final int bigW, bigH, bigCap, smallW, smallH, smallCap, gap, shelfGap, radius, pad, fieldH,
            safeX, safeY, spS, spL, fadeH, stroke1, stroke3;

    private java.util.List<Shelf> shelves = new java.util.ArrayList<>();
    private String query = "";
    private CharSequence hint = "";
    private String[] hintPairs = new String[0];
    private boolean fieldFocused, keyboardFocused;
    private boolean active = true;
    /** The focus: a shelf index and a card index inside it; -1 = the search field. */
    private int shelf = 0, card = 0;

    /** Suppresses the focus ring while a sheet covers the lens (C2). */
    public void setActive(boolean on) {
        if (active == on) return;
        active = on;
        invalidate();
    }
    /** The search layout: the keyboard's column at the left, the results as compact cards at the right. */
    private boolean searchLayout;
    /** The shelves' scroll offset, so the focused row stays whole in the content area. */
    private int scrollY;
    /** Browse: each shelf is one row that scrolls sideways; this is how far each has. Search: unused (a wrapping grid). */
    private int[] shelfScrollX = new int[0];

    public CatalogueView(Context c) {
        super(c);
        bigW = Theme.dp(c, Theme.POSTER_W);
        bigH = Theme.dp(c, Theme.POSTER_H);
        bigCap = Theme.dp(c, Theme.POSTER_CAPTION);
        smallW = Theme.dp(c, Theme.SEARCH_POSTER_W);
        smallH = Theme.dp(c, Theme.SEARCH_POSTER_H);
        smallCap = Theme.dp(c, Theme.SEARCH_POSTER_CAPTION);
        gap = Theme.dp(c, Theme.POSTER_GAP);
        shelfGap = Theme.dp(c, Theme.SP_L);
        radius = Theme.dp(c, Theme.R_M);
        pad = Theme.dp(c, Theme.SP_L);
        fieldH = Theme.dp(c, Theme.FIELD_H);
        safeX = Theme.dp(c, Theme.SAFE_X);
        safeY = Theme.dp(c, Theme.SAFE_Y);
        spS = Theme.dp(c, Theme.SP_S);
        spL = Theme.dp(c, Theme.SP_L);
        fadeH = Theme.dp(c, 26);
        stroke1 = Math.max(1, Theme.dp(c, 1));
        stroke3 = Theme.dp(c, 3);
        shelfP.setTextSize(Theme.sp(c, Theme.TEXT_TITLE));
        shelfP.setTypeface(Theme.MEDIUM);
        titleP.setTextSize(Theme.sp(c, Theme.TEXT_LABEL));
        titleP.setTypeface(Theme.MEDIUM);
        subP.setTextSize(Theme.sp(c, Theme.TEXT_CAPTION));
        subP.setTypeface(Theme.REGULAR);
        fieldP.setTextSize(Theme.sp(c, Theme.TEXT_BODY));
        fieldP.setTypeface(Theme.REGULAR);
        keyP.setTextSize(Theme.sp(c, Theme.TEXT_CAPTION));
        keyP.setTypeface(Theme.BOLD);
        hintP.setTextSize(Theme.sp(c, Theme.TEXT_CAPTION));
        hintP.setTypeface(Theme.REGULAR);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(stroke1);
        iconStroke.setStyle(Paint.Style.STROKE);
        iconStroke.setStrokeWidth(Theme.dp(c, 2));
        iconStroke.setStrokeCap(Paint.Cap.ROUND);
        iconStroke.setStrokeJoin(Paint.Join.ROUND);
        setFocusable(true); // the shelves and the field take the D-pad; the keyboard is a separate view
        setContentDescription("Katalog");
    }

    // ---- Binding ------------------------------------------------------------------------

    public void setShelves(java.util.List<Shelf> s) {
        shelves = s == null ? new java.util.ArrayList<>() : s;
        if (shelfScrollX.length != shelves.size()) shelfScrollX = new int[shelves.size()];
        clamp();
        invalidate();
    }

    public void setQuery(String q) {
        query = q == null ? "" : q;
        invalidate();
    }

    /** The footer line under the lens (plain text or Spannable fallback). */
    public void setHint(CharSequence h) {
        hint = h == null ? "" : h;
        hintPairs = new String[0];
        invalidate();
    }

    /** Structured key-action pairs for bold-key rendering in the footer. */
    public void setHintPairs(String[] pairs) {
        hintPairs = pairs == null ? new String[0] : pairs.clone();
        hint = Ui.hints(hintPairs);
        invalidate();
    }

    /** The hint as drawn last (harness). */
    public CharSequence shownHint() {
        return hint;
    }

    public void setFocus(int shelfIndex, int cardIndex) {
        shelf = shelfIndex;
        card = cardIndex;
        clamp();
        invalidate();
    }

    /** ↑ from the top shelf: the focus is on the tab row above (the activity draws it); -1 = the search field. */
    public void focusField(boolean on) {
        fieldFocused = on;
        if (on) {
            shelf = -1;
            card = -1;
        }
        invalidate();
    }

    public void setKeyboardFocus(boolean on) {
        keyboardFocused = on;
        invalidate();
    }

    public int shelfIndex() {
        return shelf;
    }

    public int cardIndex() {
        return card;
    }

    public boolean fieldHasFocus() {
        return fieldFocused && !keyboardFocused;
    }

    public boolean keyboardHasFocus() {
        return keyboardFocused;
    }

    /** The card at a position in a shelf, or null. */
    public Card cardAt(int shelfIndex, int cardIndex) {
        if (shelfIndex < 0 || shelfIndex >= shelves.size()) return null;
        java.util.List<Card> cs = shelves.get(shelfIndex).cards;
        return cardIndex >= 0 && cardIndex < cs.size() ? cs.get(cardIndex) : null;
    }

    /** The card with this key anywhere in the lens, or null. */
    public Card cardByKey(String key) {
        for (Shelf sh : shelves) for (Card c : sh.cards) if (c.key.equals(key)) return c;
        return null;
    }

    /** The focused card, or null on the field or an empty lens. */
    public Card focusedCard() {
        if (shelf < 0 || shelf >= shelves.size()) return null;
        java.util.List<Card> cs = shelves.get(shelf).cards;
        return card >= 0 && card < cs.size() ? cs.get(card) : null;
    }

    public int shelfCount() {
        return shelves.size();
    }

    public int cardCount(int i) {
        return i >= 0 && i < shelves.size() ? shelves.get(i).cards.size() : 0;
    }

    public String shelfTitle(int i) {
        return i >= 0 && i < shelves.size() ? shelves.get(i).title : "";
    }

    /** The rects drawn last (posters, shelves, the field), for the geometry replay and the harness. */
    public Map<String, RectF> debugRects() {
        Map<String, RectF> out = new LinkedHashMap<>();
        for (Map.Entry<String, RectF> e : drawn.entrySet()) out.put(e.getKey(), new RectF(e.getValue()));
        return out;
    }

    /** The first card rect of every shelf, for the harness: "poster:<key>" to its rect. */
    public RectF rectOf(String key) {
        RectF r = drawn.get(key);
        return r == null ? null : new RectF(r);
    }

    private void clamp() {
        if (shelves.isEmpty()) return; // the first shelf and card when they arrive
        shelf = Math.max(0, shelf);
        card = Math.max(0, card);
        shelf = Math.min(shelf, shelves.size() - 1);
        int n = shelves.get(shelf).cards.size();
        card = n == 0 ? -1 : Math.max(0, Math.min(n - 1, card));
    }

    // ---- Layout --------------------------------------------------------------------------

    /** The keyboard is up (or not): the search layout puts the field and the keys at the left, the cards at the right. */
    public void setSearchLayout(boolean on) {
        if (searchLayout == on) return;
        searchLayout = on;
        scrollY = 0;
        invalidate();
    }

    public boolean searchLayout() {
        return searchLayout;
    }

    private int cardW() {
        return searchLayout ? smallW : bigW;
    }

    private int cardH() {
        return searchLayout ? smallH : bigH;
    }

    private int capH() {
        return searchLayout ? smallCap : bigCap;
    }

    private int kbW() {
        return Theme.dp(getContext(), 6 * Theme.KEY_W);
    }

    private int top0() {
        return Theme.dp(getContext(), Theme.SP_S);
    }

    private int hintH() {
        return Theme.dp(getContext(), 22);
    }

    private int fieldRight() {
        return searchLayout ? safeX + kbW() : getWidth() - safeX;
    }

    private int contentLeft() {
        return searchLayout ? safeX + kbW() + Theme.dp(getContext(), Theme.SP_XL) : safeX;
    }

    private int contentRight() {
        return getWidth() - safeX;
    }

    /** The cards start under the field in the browse layout, and at the top beside the keyboard in the search layout. */
    private int contentTop() {
        return searchLayout ? top0() : top0() + fieldH + Theme.dp(getContext(), Theme.SP_M);
    }

    private int hintTop() {
        return getHeight() - safeY - hintH();
    }

    private int contentBottom() {
        return hintTop() - Theme.dp(getContext(), Theme.SP_M);
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        int h = MeasureSpec.getMode(hSpec) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(hSpec)
                : getResources().getDisplayMetrics().heightPixels;
        setMeasuredDimension(w, h);
    }

    private int perRow() {
        if (!searchLayout) return 1_000_000;
        return Math.max(1, (contentRight() - contentLeft() + gap) / (cardW() + gap));
    }

    private int headerH() {
        return Theme.dp(getContext(), Theme.SP_XXL);
    }

    private int rowStride() {
        return cardH() + capH() + gap;
    }

    private int shelfHeight(int i) {
        int n = i >= 0 && i < shelves.size() ? shelves.get(i).cards.size() : 0;
        int rows = Math.max(1, (n + perRow() - 1) / perRow());
        return headerH() + rows * rowStride();
    }

    private int shelfTop(int i) {
        int y = 0;
        for (int k = 0; k < i; k++) y += shelfHeight(k) + shelfGap;
        return y;
    }

    private int totalContentHeight() {
        int n = shelves.size();
        return n == 0 ? 0 : shelfTop(n - 1) + shelfHeight(n - 1);
    }

    /** Scrolls so the focused card's whole row sits cleanly clear of top/bottom fade zones. */
    private void keepFocusVisible() {
        if (shelf < 0 || shelf >= shelves.size() || card < 0) return;
        int row = card / perRow();
        int top = shelfTop(shelf) + (row == 0 ? 0 : headerH() + row * rowStride());
        int bottom = shelfTop(shelf) + headerH() + row * rowStride() + cardH() + capH();
        int view = contentBottom() - contentTop();
        int total = totalContentHeight();
        int padTop = top > 0 ? Theme.dp(getContext(), 6) : 0;
        int padBot = Theme.dp(getContext(), 6);
        if (top - scrollY < padTop) scrollY = Math.max(0, top - padTop);
        else if (bottom - scrollY > view - padBot) scrollY = bottom - view + padBot;
        scrollY = Math.max(0, Math.min(Math.max(0, total - view), scrollY));
        if (!searchLayout && shelf < shelfScrollX.length) { // a browse row scrolls sideways to keep its card whole
            int x0 = card * (cardW() + gap), viewW = contentRight() - contentLeft();
            if (x0 < shelfScrollX[shelf]) shelfScrollX[shelf] = x0;
            else if (x0 + cardW() > shelfScrollX[shelf] + viewW) shelfScrollX[shelf] = x0 + cardW() - viewW;
            shelfScrollX[shelf] = Math.max(0, shelfScrollX[shelf]);
        }
    }

    /** What {@link #move} says: the focus moved, or the step ran into an edge the activity decides about. */
    public static final int MOVED = 0, EDGE_UP = 1, EDGE_DOWN = 2, EDGE_LEFT = 3, EDGE_RIGHT = 4;

    public int move(int dx, int dy) {
        if (shelves.isEmpty() || shelf < 0 || shelf >= shelves.size()) {
            return dy < 0 ? EDGE_UP : dy > 0 ? EDGE_DOWN : dx < 0 ? EDGE_LEFT : EDGE_RIGHT;
        }
        int n = shelves.get(shelf).cards.size();
        int pr = perRow();
        int r = Math.max(0, card) / pr, c = Math.max(0, card) % pr;
        if (dx < 0) {
            if (c == 0) return EDGE_LEFT;
            card--;
        } else if (dx > 0) {
            if (c >= pr - 1 || card >= n - 1) return EDGE_RIGHT;
            card++;
        } else if (dy > 0) {
            if (card + pr < n) card += pr;
            else if (r < (n - 1) / pr) card = n - 1;
            else {
                int s2 = shelf + 1;
                while (s2 < shelves.size() && cardCount(s2) == 0) s2++;
                if (s2 >= shelves.size()) return EDGE_DOWN;
                shelf = s2;
                card = Math.min(c, cardCount(s2) - 1);
            }
        } else if (dy < 0) {
            if (r > 0) card -= pr;
            else {
                int s2 = shelf - 1;
                while (s2 >= 0 && cardCount(s2) == 0) s2--;
                if (s2 < 0) return EDGE_UP;
                int n2 = cardCount(s2);
                shelf = s2;
                card = Math.min(((n2 - 1) / pr) * pr + c, n2 - 1);
            }
        }
        invalidate();
        return MOVED;
    }

    @Override
    protected void onDraw(Canvas c) {
        drawn.clear();
        removeCallbacks(redraw);
        now = se.lite.play.Clock.now();
        redrawIn = Progress.MAX_REDRAW_MS;
        int w = getWidth();
        c.drawColor(Theme.BG); // opaque: the video must not show between the elements
        keepFocusVisible();
        int left = contentLeft(), right = contentRight();
        int cTop = contentTop(), cBot = contentBottom();
        int clipPad = Theme.dp(getContext(), 6);
        c.save();
        // A browse row bleeds to the screen's right edge (it scrolls sideways); the search grid ends at the margin.
        c.clipRect(left - clipPad, cTop, searchLayout ? right + clipPad : w, cBot);
        shelfP.setTextSize(Theme.sp(getContext(), searchLayout ? Theme.TEXT_BODY : Theme.TEXT_TITLE));
        float y = cTop - scrollY;
        Paint.FontMetrics sm = shelfP.getFontMetrics();
        int pr = perRow();
        for (int i = 0; i < shelves.size(); i++) {
            Shelf sh = shelves.get(i);
            float shelfBottom = y + shelfHeight(i);
            if (shelfBottom >= cTop && y <= cBot) { // only what shows (nothing allocated off screen)
                boolean activeShelf = active && i == shelf && !fieldFocused && !keyboardFocused && isFocused();
                shelfP.setColor(activeShelf ? Theme.TEXT : Theme.TEXT_2);
                c.drawText(sh.title, left, y + headerH() - sm.descent - Theme.dp(getContext(), 6), shelfP);
                drawn.put("shelf" + i, new RectF(left, y, right, y + headerH()));
                for (int k = 0; k < sh.cards.size(); k++) {
                    int rIdx = k / pr, col = k % pr;
                    float cl = left + col * (cardW() + gap) - (searchLayout || i >= shelfScrollX.length ? 0 : shelfScrollX[i]);
                    float ct = y + headerH() + rIdx * rowStride();
                    if (ct + cardH() + capH() < cTop || ct > cBot) continue;
                    if (cl + cardW() < left - gap || cl > (searchLayout ? right : w) + gap) continue;
                    drawCard(c, sh.cards.get(k), cl, ct, activeShelf && k == card, i, k);
                }
            }
            y = shelfBottom + shelfGap;
        }
        // Smooth top/bottom fade masks when scrolled so cut rows or captions never look harshly sliced
        if (scrollY > 1) {
            fadeP.setShader(new LinearGradient(0, cTop, 0, cTop + fadeH,
                    Theme.BG, BG_TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawRect(left - clipPad, cTop, searchLayout ? right + clipPad : w, cTop + fadeH, fadeP);
        }
        if (totalContentHeight() - scrollY > (cBot - cTop) + 1) {
            fadeP.setShader(new LinearGradient(0, cBot - fadeH, 0, cBot,
                    BG_TRANSPARENT, Theme.BG, Shader.TileMode.CLAMP));
            c.drawRect(left - clipPad, cBot - fadeH, searchLayout ? right + clipPad : w, cBot, fadeP);
        }
        // Subtle right-edge fade on browse shelves so overflowing horizontal rows read as scrollable
        if (!searchLayout && !shelves.isEmpty()) {
            float rf = Theme.dp(getContext(), 36);
            fadeP.setShader(new LinearGradient(w - rf, 0, w, 0,
                    BG_TRANSPARENT, Theme.BG, Shader.TileMode.CLAMP));
            c.drawRect(w - rf, cTop, w, cBot, fadeP);
        }
        c.restore();
        drawField(c, top0(), w);
        drawHint(c, hintTop(), w);
        if (redrawIn < Progress.MAX_REDRAW_MS && getVisibility() == VISIBLE) postDelayed(redraw, redrawIn);
    }

    private final Runnable redraw = this::invalidate;
    private long now, redrawIn;

    /** The footer line: bold key glyphs and secondary action text, matching Tablå, Picker and Strip. */
    private void drawHint(Canvas c, float top, int w) {
        Paint.FontMetrics fm = keyP.getFontMetrics();
        float b = top + hintH() / 2f - (fm.ascent + fm.descent) / 2f;
        float right = w - safeX;
        if (hintPairs.length >= 2) {
            float hx = safeX;
            for (int i = 0; i + 1 < hintPairs.length && hx < right; i += 2) {
                if (!hintPairs[i].isEmpty()) {
                    keyP.setColor(Theme.TEXT);
                    c.drawText(hintPairs[i], hx, b, keyP);
                    hx += keyP.measureText(hintPairs[i]) + spS;
                }
                hintP.setColor(Theme.TEXT_2);
                CharSequence t = Ui.ellipsize(hintPairs[i + 1], hintP, Math.max(0, right - hx));
                c.drawText(t, 0, t.length(), hx, b, hintP);
                hx += hintP.measureText(t, 0, t.length()) + Theme.dp(getContext(), Theme.SP_XL);
            }
        } else {
            CharSequence t = Ui.ellipsize(hint, hintP, w - 2 * safeX);
            hintP.setColor(Theme.TEXT_2);
            c.drawText(t, 0, t.length(), safeX, b, hintP);
        }
        drawn.put("hint", new RectF(safeX, top, right, top + hintH()));
    }

    private void drawCard(Canvas c, Card cd, float left, float top, boolean focused, int si, int ki) {
        int cw = cardW(), ch = cardH();
        rect.set(left, top, left + cw, top + ch);
        surf.drawCard(c, rect, radius, focused, stroke1);

        android.graphics.Bitmap bmp = cd.imageKey == null ? null : images.get(cd.imageKey);
        if (bmp != null && bmp.getWidth() > 0) {
            c.save();
            clipPath.reset();
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
            c.clipPath(clipPath);
            dst.set(rect);
            float bAspect = bmp.getWidth() / (float) bmp.getHeight(), sAspect = cw / (float) ch;
            boolean logo = cd.imageKey.startsWith("logo:"); // a channel's logo sits in its card, not edge to edge
            if (logo || Math.abs(bAspect / sAspect - 1f) > 0.05f) {
                float scale = Math.min(cw / (float) bmp.getWidth(), ch / (float) bmp.getHeight()) * (logo ? 0.58f : 0.82f);
                float bw = bmp.getWidth() * scale, bh = bmp.getHeight() * scale;
                dst.set(left + (cw - bw) / 2f, top + (ch - bh) / 2f, left + (cw + bw) / 2f, top + (ch + bh) / 2f);
            }
            c.drawBitmap(bmp, null, dst, bmpP);
            c.restore();
        } else {
            // Subtle tasteful placeholder emblem so cards without artwork (recent searches, missing posters) feel finished
            drawCardPlaceholder(c, cd, rect, focused);
        }

        float progress = cd.progressAt(now);
        if (cd.endMs > cd.startMs) redrawIn = Math.min(redrawIn, Progress.redrawDelay(cd.startMs, cd.endMs, cw - 2 * radius, now));
        if (progress >= 0) {
            // Subtle bottom inner vignette so the progress lane always reads cleanly over bright scenes
            c.save();
            clipPath.reset();
            clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
            c.clipPath(clipPath);
            float vh = Theme.dp(getContext(), 22);
            fadeP.setShader(new LinearGradient(0, top + ch - vh, 0, top + ch, 0x00000000, 0xB3000000, Shader.TileMode.CLAMP));
            c.drawRect(left, top + ch - vh, left + cw, top + ch, fadeP);
            float lh = Theme.dp(getContext(), Theme.PROGRESS_ROW + 1);
            float padX = Theme.dp(getContext(), 8);
            float py = top + ch - lh - Theme.dp(getContext(), 6);
            rect.set(left + padX, py, left + cw - padX, py + lh);
            fill.setColor(Theme.TRACK);
            c.drawRoundRect(rect, lh / 2f, lh / 2f, fill);
            float fw = (cw - 2 * padX) * Math.max(0f, Math.min(1f, progress));
            if (fw > 0) {
                rect.set(left + padX, py, left + padX + Math.max(lh, fw), py + lh);
                surf.drawProgress(c, rect, lh / 2f, false);
            }
            c.restore();
        }

        rect.set(left, top, left + cw, top + ch);
        if (focused) { // luminous focus ring with a soft inner sheen; art stays unobstructed
            float half = stroke3 / 2f;
            dst.set(left - stroke1, top - stroke1, left + cw + stroke1, top + ch + stroke1);
            stroke.setColor(0x33FFFFFF);
            stroke.setStrokeWidth(Theme.dp(getContext(), 4));
            c.drawRoundRect(dst, radius + stroke1, radius + stroke1, stroke);
            dst.set(left + half, top + half, left + cw - half, top + ch - half);
            stroke.setColor(Theme.FOCUS);
            stroke.setStrokeWidth(stroke3);
            c.drawRoundRect(dst, Math.max(0, radius - half), Math.max(0, radius - half), stroke);
            stroke.setStrokeWidth(stroke1);
        } else if (bmp != null) {
            // Subtle crisp hairline over full-bleed posters so dark scenes separate cleanly from Theme.BG
            dst.set(left + stroke1 / 2f, top + stroke1 / 2f, left + cw - stroke1 / 2f, top + ch - stroke1 / 2f);
            stroke.setColor(0x22FFFFFF);
            stroke.setStrokeWidth(stroke1);
            c.drawRoundRect(dst, radius, radius, stroke);
        }
        drawn.put("poster:" + cd.key, new RectF(rect));

        titleP.setTextSize(Theme.sp(getContext(), searchLayout ? Theme.TEXT_CAPTION : Theme.TEXT_LABEL));
        subP.setTextSize(Theme.sp(getContext(), searchLayout ? 12f : Theme.TEXT_CAPTION));
        Paint.FontMetrics tm = titleP.getFontMetrics();
        Paint.FontMetrics sm = subP.getFontMetrics();
        float tx = left, tr = left + cw;
        float tb = top + ch + Theme.dp(getContext(), searchLayout ? 5 : 7) - tm.ascent;
        titleP.setColor(focused ? Theme.FOCUS : Theme.TEXT);
        drawCut(c, cd.title, titleP, tx, tr, tb);
        if (cd.sub != null && !cd.sub.isEmpty()) {
            subP.setColor(focused ? Theme.TEXT : Theme.TEXT_2);
            float sb = tb + tm.descent + Theme.dp(getContext(), 2) - sm.ascent;
            drawCut(c, cd.sub, subP, tx, tr, sb);
        }
    }

    /** Tasteful centered vector emblem for cards without poster artwork (recent search, error, missing art). */
    private void drawCardPlaceholder(Canvas c, Card cd, RectF r, boolean focused) {
        float cx = r.centerX(), cy = r.centerY();
        int col = focused ? Theme.ACCENT_ON_DARK : Theme.TEXT_3;
        if (cd.key.startsWith("rec:") || cd.key.equals("none") || cd.key.equals("short")) {
            float rad = Theme.dp(getContext(), 9);
            iconStroke.setColor(col);
            c.drawCircle(cx - rad * 0.25f, cy - rad * 0.25f, rad, iconStroke);
            c.drawLine(cx + rad * 0.45f, cy + rad * 0.45f, cx + rad * 1.15f, cy + rad * 1.15f, iconStroke);
        } else if (cd.key.equals("error")) {
            float s = Theme.dp(getContext(), 10);
            iconStroke.setColor(Theme.ERROR);
            c.drawCircle(cx, cy, s, iconStroke);
            c.drawLine(cx, cy - s * 0.45f, cx, cy + s * 0.1f, iconStroke);
            fill.setColor(Theme.ERROR);
            c.drawCircle(cx, cy + s * 0.48f, Theme.dp(getContext(), 1.5f), fill);
        } else {
            // Subtle rounded play triangle emblem inside a soft circle
            float rad = Theme.dp(getContext(), 16);
            fill.setColor(focused ? 0x26C27CF5 : 0x14FFFFFF);
            c.drawCircle(cx, cy, rad, fill);
            float s = Theme.dp(getContext(), 10);
            iconPath.reset();
            iconPath.moveTo(cx - s * 0.32f, cy - s * 0.5f);
            iconPath.lineTo(cx + s * 0.56f, cy);
            iconPath.lineTo(cx - s * 0.32f, cy + s * 0.5f);
            iconPath.close();
            fill.setColor(col);
            c.drawPath(iconPath, fill);
        }
    }

    /** The search field: tactile surface, crisp search icon, accent caret when typing, luminous ring when focused. */
    private void drawField(Canvas c, float y, int w) {
        int top = (int) y;
        rect.set(safeX, top, fieldRight(), top + fieldH);
        int fr = Theme.dp(getContext(), Theme.R_M);
        boolean active = fieldFocused || keyboardFocused;
        surf.drawCard(c, rect, fr, active, stroke1);
        boolean fieldRing = active && fieldFocused && isFocused();
        if (fieldRing) {
            float sw = Theme.dp(getContext(), 2.5f);
            dst.set(rect.left + sw / 2f, rect.top + sw / 2f, rect.right - sw / 2f, rect.bottom - sw / 2f);
            stroke.setColor(Theme.FOCUS);
            stroke.setStrokeWidth(sw);
            c.drawRoundRect(dst, Math.max(0, fr - sw / 2f), Math.max(0, fr - sw / 2f), stroke);
            stroke.setStrokeWidth(stroke1);
        } else if (keyboardFocused) {
            float sw = Theme.dp(getContext(), 1.5f);
            dst.set(rect.left + sw / 2f, rect.top + sw / 2f, rect.right - sw / 2f, rect.bottom - sw / 2f);
            stroke.setColor(Theme.ACCENT_ON_DARK);
            stroke.setStrokeWidth(sw);
            c.drawRoundRect(dst, Math.max(0, fr - sw / 2f), Math.max(0, fr - sw / 2f), stroke);
            stroke.setStrokeWidth(stroke1);
        }

        // Crisp magnifying glass icon on the left
        float iconR = Theme.dp(getContext(), 6.5f);
        float icx = rect.left + pad + iconR;
        float icy = rect.centerY() - Theme.dp(getContext(), 1);
        iconStroke.setColor(fieldRing ? Theme.FOCUS : keyboardFocused ? Theme.ACCENT_ON_DARK : Theme.TEXT_3);
        c.drawCircle(icx, icy, iconR, iconStroke);
        c.drawLine(icx + iconR * 0.72f, icy + iconR * 0.72f, icx + iconR * 1.38f, icy + iconR * 1.38f, iconStroke);

        float textLeft = rect.left + pad + iconR * 2 + Theme.dp(getContext(), 12);
        float textRight = rect.right - pad;
        Paint.FontMetrics fm = fieldP.getFontMetrics();
        float b = rect.centerY() - (fm.ascent + fm.descent) / 2f;
        boolean empty = query.isEmpty();
        fieldP.setColor(empty ? Theme.TEXT_3 : Theme.TEXT);
        String s = empty ? (searchLayout ? "Sök titel eller kanal" : "Sök serier, filmer, program eller kanaler") : query;
        float caretW = Theme.dp(getContext(), 2);
        float avail = Math.max(0, textRight - textLeft - (keyboardFocused ? caretW + Theme.dp(getContext(), 4) : 0));
        CharSequence cut = TextUtils.ellipsize(s, fieldP, avail, empty ? TextUtils.TruncateAt.END : TextUtils.TruncateAt.START);
        c.drawText(cut, 0, cut.length(), textLeft, b, fieldP);
        if (keyboardFocused) { // crisp ACCENT_ON_DARK vertical caret bar (DESIGN.md)
            float cx = empty ? textLeft : textLeft + fieldP.measureText(cut, 0, cut.length()) + Theme.dp(getContext(), 2);
            float ch = fm.descent - fm.ascent;
            fill.setColor(Theme.ACCENT_ON_DARK);
            c.drawRoundRect(cx, rect.centerY() - ch * 0.48f, cx + caretW, rect.centerY() + ch * 0.48f,
                    caretW / 2f, caretW / 2f, fill);
        }
        drawn.put("field", new RectF(rect));
    }

    private void drawCut(Canvas c, String s, TextPaint p, float l, float r, float b) {
        if (s == null || s.isEmpty() || r <= l) return;
        CharSequence t = Ui.ellipsize(s, p, r - l);
        c.drawText(t, 0, t.length(), l, b, p);
    }

    /** Where a poster's decoded bitmap comes from; null while it loads (the placeholder stays). */
    public interface Bitmaps {
        android.graphics.Bitmap get(String key);
    }

    private Bitmaps images = key -> null;

    /** The decoded images by key (the activity's cache). */
    public void setImages(Bitmaps provider) {
        images = provider == null ? key -> null : provider;
    }
}
