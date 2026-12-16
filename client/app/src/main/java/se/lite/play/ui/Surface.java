package se.lite.play.ui;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * Lightweight, zero-allocation dimensional surface primitives for Flinga's custom-drawn Canvas views.
 * Uses unit {@link LinearGradient} shaders mapped via a reusable {@link Matrix} so every focused pill,
 * card, key, and progress bar gets subtle machined-glass depth (vertical tonal sheen, top specular
 * highlight, soft drop elevation) with zero per-frame object allocation and zero running animations.
 */
public final class Surface {
    private static final LinearGradient FOCUS_SHEEN = new LinearGradient(
            0, 0, 0, 1, 0xFFFFFFFF, 0xFFE8E4F0, Shader.TileMode.CLAMP);
    private static final LinearGradient SURFACE_SHEEN = new LinearGradient(
            0, 0, 0, 1, 0xFF23232F, 0xFF1A1A23, Shader.TileMode.CLAMP);
    private static final LinearGradient RAISED_SHEEN = new LinearGradient(
            0, 0, 0, 1, 0xFF30303E, 0xFF23232E, Shader.TileMode.CLAMP);
    private static final LinearGradient GLASS_SHEEN = new LinearGradient(
            0, 0, 0, 1, 0xD62D2D3B, 0xC21F1F29, Shader.TileMode.CLAMP);
    private static final LinearGradient DIM_GLASS_SHEEN = new LinearGradient(
            0, 0, 0, 1, 0x8523232F, 0x6E181822, Shader.TileMode.CLAMP);
    private static final LinearGradient RIM_LIGHT = new LinearGradient(
            0, 0, 0, 1, 0x38FFFFFF, 0x10FFFFFF, Shader.TileMode.CLAMP);
    private static final LinearGradient RIM_SUBTLE = new LinearGradient(
            0, 0, 0, 1, 0x24FFFFFF, 0x0AFFFFFF, Shader.TileMode.CLAMP);
    private static final LinearGradient PROG_DARK = new LinearGradient(
            0, 0, 1, 0, 0xFF990AE6, 0xFFD094FA, Shader.TileMode.CLAMP);
    private static final LinearGradient PROG_FOCUS = new LinearGradient(
            0, 0, 1, 0, 0xFF7D06C2, 0xFFA824F5, Shader.TileMode.CLAMP);

    private final Matrix matrix = new Matrix();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF tmp = new RectF();

    public Surface() {
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        shadow.setStyle(Paint.Style.FILL);
    }

    /** Luminous focused card/pill/key: subtle soft shadow, top-to-bottom white-lilac sheen, crisp specular edge. */
    public void drawFocus(Canvas c, RectF r, float radius, float strokePx) {
        if (r.width() <= 0 || r.height() <= 0) return;
        // Soft downward elevation shadow (stays inside typical 2 dp inset / margin)
        float sh = Math.max(1f, strokePx * 1.5f);
        tmp.set(r.left, r.top + sh, r.right, r.bottom + sh);
        shadow.setColor(0x36000000);
        c.drawRoundRect(tmp, radius, radius, shadow);

        mapVertical(FOCUS_SHEEN, r);
        fill.setShader(FOCUS_SHEEN);
        c.drawRoundRect(r, radius, radius, fill);
        fill.setShader(null);

        // Subtle crisp inner highlight at top
        stroke.setStrokeWidth(strokePx);
        stroke.setShader(null);
        stroke.setColor(0x99FFFFFF);
        tmp.set(r.left + strokePx / 2f, r.top + strokePx / 2f, r.right - strokePx / 2f, r.bottom - strokePx / 2f);
        c.drawRoundRect(tmp, Math.max(0, radius - strokePx / 2f), Math.max(0, radius - strokePx / 2f), stroke);
    }

    /** Resting card/key/block with vertical tonal sheen and top-lit hairline rim. */
    public void drawCard(Canvas c, RectF r, float radius, boolean raised, float strokePx) {
        if (r.width() <= 0 || r.height() <= 0) return;
        LinearGradient g = raised ? RAISED_SHEEN : SURFACE_SHEEN;
        mapVertical(g, r);
        fill.setShader(g);
        c.drawRoundRect(r, radius, radius, fill);
        fill.setShader(null);

        LinearGradient rim = raised ? RIM_LIGHT : RIM_SUBTLE;
        mapVertical(rim, r);
        stroke.setStrokeWidth(strokePx);
        stroke.setShader(rim);
        tmp.set(r.left + strokePx / 2f, r.top + strokePx / 2f, r.right - strokePx / 2f, r.bottom - strokePx / 2f);
        c.drawRoundRect(tmp, Math.max(0, radius - strokePx / 2f), Math.max(0, radius - strokePx / 2f), stroke);
        stroke.setShader(null);
    }

    /** Translucent glass pill over video or hero artwork (stronger when interactive, quieter when passive). */
    public void drawGlass(Canvas c, RectF r, float radius, boolean interactive, float strokePx) {
        if (r.width() <= 0 || r.height() <= 0) return;
        LinearGradient g = interactive ? GLASS_SHEEN : DIM_GLASS_SHEEN;
        mapVertical(g, r);
        fill.setShader(g);
        c.drawRoundRect(r, radius, radius, fill);
        fill.setShader(null);

        LinearGradient rim = interactive ? RIM_LIGHT : RIM_SUBTLE;
        mapVertical(rim, r);
        stroke.setStrokeWidth(strokePx);
        stroke.setShader(rim);
        tmp.set(r.left + strokePx / 2f, r.top + strokePx / 2f, r.right - strokePx / 2f, r.bottom - strokePx / 2f);
        c.drawRoundRect(tmp, Math.max(0, radius - strokePx / 2f), Math.max(0, radius - strokePx / 2f), stroke);
        stroke.setShader(null);
    }

    /** Floating elevated sheet/toast backdrop: soft drop shadow, subtle surface sheen, top-lit rim. */
    public void drawSheet(Canvas c, RectF r, float radius, float strokePx, float shadowPx) {
        if (r.width() <= 0 || r.height() <= 0) return;
        tmp.set(r.left - shadowPx * 0.25f, r.top + shadowPx * 0.5f, r.right + shadowPx * 0.25f, r.bottom + shadowPx);
        shadow.setColor(0x52000000);
        c.drawRoundRect(tmp, radius + shadowPx * 0.25f, radius + shadowPx * 0.25f, shadow);

        mapVertical(SURFACE_SHEEN, r);
        fill.setShader(SURFACE_SHEEN);
        c.drawRoundRect(r, radius, radius, fill);
        fill.setShader(null);

        mapVertical(RIM_LIGHT, r);
        stroke.setStrokeWidth(strokePx);
        stroke.setShader(RIM_LIGHT);
        tmp.set(r.left + strokePx / 2f, r.top + strokePx / 2f, r.right - strokePx / 2f, r.bottom - strokePx / 2f);
        c.drawRoundRect(tmp, Math.max(0, radius - strokePx / 2f), Math.max(0, radius - strokePx / 2f), stroke);
        stroke.setShader(null);
    }

    /** Luminous horizontal purple progress fill. */
    public void drawProgress(Canvas c, RectF r, float radius, boolean onFocus) {
        if (r.width() <= 0 || r.height() <= 0) return;
        LinearGradient g = onFocus ? PROG_FOCUS : PROG_DARK;
        matrix.setScale(Math.max(1f, r.width()), 1f);
        matrix.postTranslate(r.left, 0f);
        g.setLocalMatrix(matrix);
        fill.setShader(g);
        c.drawRoundRect(r, radius, radius, fill);
        fill.setShader(null);
    }

    private void mapVertical(Shader s, RectF r) {
        matrix.setScale(1f, Math.max(1f, r.height()));
        matrix.postTranslate(0f, r.top);
        s.setLocalMatrix(matrix);
    }
}
