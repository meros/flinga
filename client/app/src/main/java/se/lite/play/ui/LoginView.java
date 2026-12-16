package se.lite.play.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Full-screen device login: instructions and code on the left, QR card on the right, with a subtle ambient
 * radial backdrop glow, tactile code card with accent bar, status indicator dot, and bottom Back hint.
 * Shown before any video plays, so it sits on the opaque {@link Theme#BG}.
 */
public class LoginView extends FrameLayout {
    /** QR card content size in dp; generate the bitmap at {@link #qrSizePx}. */
    public static final int QR_DP = 280;
    private static final int COL_DP = 410;

    private final Paint glowP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ImageView qr;
    private final TextView url, code, status;
    private final GradientDrawable statusDot = new GradientDrawable();

    public LoginView(Context c) {
        super(c);
        setWillNotDraw(false);
        setBackgroundColor(Theme.BG);

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(Theme.dp(c, Theme.SAFE_X), Theme.dp(c, Theme.SAFE_Y),
                Theme.dp(c, Theme.SAFE_X), Theme.dp(c, Theme.SAFE_Y));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView eb = Ui.text(c, Theme.TEXT_CAPTION, Theme.BOLD, Theme.ACCENT_ON_DARK, "TELIA PLAY");
        eb.setLetterSpacing(0.10f);
        col.addView(eb);
        TextView h = Ui.text(c, Theme.TEXT_DISPLAY, Theme.MEDIUM, Theme.TEXT, "Logga in");
        h.setPadding(0, Theme.dp(c, Theme.SP_XS), 0, Theme.dp(c, Theme.SP_XL));
        col.addView(h);
        col.addView(Ui.text(c, Theme.TEXT_BODY, Theme.REGULAR, Theme.TEXT_2,
                "Skanna QR-koden med mobilen, eller gå till"));
        url = Ui.text(c, Theme.TEXT_BODY, Theme.MEDIUM, Theme.ACCENT_ON_DARK, "");
        url.setPadding(0, Theme.dp(c, Theme.SP_XS), 0, Theme.dp(c, Theme.SP_L));
        col.addView(url);
        col.addView(Ui.text(c, Theme.TEXT_BODY, Theme.REGULAR, Theme.TEXT_2, "och ange koden"));

        // Tactile elevated code box with a subtle vertical tonal gradient and purple accent bar
        LinearLayout codeWrap = new LinearLayout(c);
        codeWrap.setOrientation(LinearLayout.HORIZONTAL);
        codeWrap.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable box = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0xFF252533, 0xFF1A1A24});
        box.setCornerRadius(Theme.dp(c, Theme.R_L));
        box.setStroke(Theme.dp(c, 1), 0x33FFFFFF);
        codeWrap.setBackground(box);
        codeWrap.setPadding(Theme.dp(c, Theme.SP_M), Theme.dp(c, Theme.SP_M),
                Theme.dp(c, Theme.SP_XL), Theme.dp(c, Theme.SP_M));

        android.view.View accentBar = new android.view.View(c);
        accentBar.setBackground(Ui.rounded(Theme.ACCENT_ON_DARK, Theme.dp(c, 2)));
        LinearLayout.LayoutParams abp = new LinearLayout.LayoutParams(Theme.dp(c, 4), Theme.dp(c, 44));
        abp.rightMargin = Theme.dp(c, Theme.SP_L);
        codeWrap.addView(accentBar, abp);

        code = Ui.text(c, Theme.TEXT_CODE, Theme.MONO, Theme.TEXT, "");
        code.setLetterSpacing(0.12f);
        codeWrap.addView(code);

        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cp.topMargin = Theme.dp(c, Theme.SP_M);
        col.addView(codeWrap, cp);

        status = Ui.text(c, Theme.TEXT_LABEL, Theme.REGULAR, Theme.TEXT_2, "Väntar på inloggning …");
        status.setPadding(0, Theme.dp(c, Theme.SP_XL), 0, 0);
        status.setGravity(Gravity.CENTER_VERTICAL);
        int dotSz = Theme.dp(c, 8);
        statusDot.setShape(GradientDrawable.OVAL);
        statusDot.setColor(Theme.ACCENT_ON_DARK);
        statusDot.setBounds(0, 0, dotSz, dotSz);
        status.setCompoundDrawables(statusDot, null, null, null);
        status.setCompoundDrawablePadding(Theme.dp(c, 10));
        col.addView(status);

        // Fixed column width: with WRAP_CONTENT the instructions wrapped and their last line was cut.
        row.addView(col, new LinearLayout.LayoutParams(Theme.dp(c, COL_DP), LinearLayout.LayoutParams.WRAP_CONTENT));

        FrameLayout card = new FrameLayout(c);
        GradientDrawable qrBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0xFFFFFFFF, 0xFFF2F0F7});
        qrBg.setCornerRadius(Theme.dp(c, Theme.R_XL));
        qrBg.setStroke(Theme.dp(c, 1), 0x44FFFFFF);
        card.setBackground(qrBg);
        int pad = Theme.dp(c, Theme.SP_L);
        card.setPadding(pad, pad, pad, pad);
        qr = new ImageView(c);
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int q = Theme.dp(c, QR_DP);
        card.addView(qr, new FrameLayout.LayoutParams(q, q));
        LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        kp.leftMargin = Theme.dp(c, 88);
        row.addView(card, kp);

        addView(row, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // Clean bottom key hint matching U6 across every screen
        TextView hint = Ui.text(c, Theme.TEXT_CAPTION, Theme.REGULAR, Theme.TEXT_2,
                Ui.hints(Theme.BACK, "Avsluta"));
        LayoutParams hp = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.START);
        hp.leftMargin = Theme.dp(c, Theme.SAFE_X);
        hp.bottomMargin = Theme.dp(c, Theme.SAFE_Y);
        addView(hint, hp);

        setVisibility(GONE);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        if (w > 0 && h > 0) {
            glowP.setShader(new RadialGradient(w * 0.68f, h * 0.50f, Math.max(w, h) * 0.52f,
                    new int[] {0x24990AE6, 0x0C6A1B9A, 0x000B0B10},
                    new float[] {0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (glowP.getShader() != null) canvas.drawRect(0, 0, getWidth(), getHeight(), glowP);
    }

    /** Pixel size to generate the QR bitmap at, so it is drawn 1:1 without scaling. */
    public static int qrSizePx(Context c) {
        return Theme.dp(c, QR_DP);
    }

    /** Sets the QR bitmap, drawn without filtering so module edges stay sharp. */
    public void setQr(Bitmap b) {
        qr.setImageBitmap(b);
        Drawable d = qr.getDrawable();
        if (d instanceof BitmapDrawable) ((BitmapDrawable) d).setFilterBitmap(false);
    }

    /** Shows the address to type by hand: host only ("login.teliaplay.se"); the QR carries the full link. */
    public void setUrl(String verificationUri) {
        String u = verificationUri == null ? "" : verificationUri.replaceFirst("^https?://", "");
        int slash = u.indexOf('/');
        url.setText(slash > 0 ? u.substring(0, slash) : u);
    }

    /** The code, grouped in threes for reading aloud and typing ("766 162"). */
    public void setCode(String userCode) {
        String s = userCode == null ? "" : userCode;
        code.setText(s.length() == 6 && s.indexOf(' ') < 0 ? s.substring(0, 3) + " " + s.substring(3) : s);
    }

    /** Status line under the code, e.g. "Väntar på inloggning …", "Inloggad", an error. */
    public void setStatus(String text, boolean error) {
        status.setText(text);
        status.setTextColor(error ? Theme.ERROR : Theme.TEXT_2);
        statusDot.setColor(error ? Theme.ERROR : Theme.ACCENT_ON_DARK);
        status.invalidate();
    }
}
