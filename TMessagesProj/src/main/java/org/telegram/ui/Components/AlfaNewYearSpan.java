package org.telegram.ui.Components;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.style.ReplacementSpan;

import java.util.Calendar;

/**
 * AlfaGram: Yangi yil bezagi — asosiy sarlavhadagi «AlfaGram» yozuvi: «A» harfida Qorbobo shapkasi,
 * harflar tagida qor uyumi. Faqat 15-dekabr – 14-yanvar oralig'ida (isSeason), Sozlamalar → AlfaGram'dan o'chiriladi.
 * Sarlavha ko'rinishi (SimpleTextView) 8dp yuqori padding'ga ega, ActionBar clipChildren=false — shapka kesilmaydi.
 */
public class AlfaNewYearSpan extends ReplacementSpan {

    public static boolean isSeason() {
        Calendar c = Calendar.getInstance();
        int m = c.get(Calendar.MONTH), d = c.get(Calendar.DAY_OF_MONTH);
        return (m == Calendar.DECEMBER && d >= 15) || (m == Calendar.JANUARY && d <= 14);
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Rect aBounds = new Rect();
    private final RectF rect = new RectF();

    public AlfaNewYearSpan() {
        stroke.setStyle(Paint.Style.STROKE);
    }

    @Override
    public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
        if (fm != null) {
            paint.getFontMetricsInt(fm);
        }
        return (int) Math.ceil(paint.measureText(text, start, end));
    }

    @Override
    public void draw(Canvas canvas, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint paint) {
        canvas.drawText(text, start, end, x, y, paint);
        try {
            drawDecor(canvas, text, start, end, x, y, paint);
        } catch (Throwable ignore) {
        }
    }

    /** Bezakni (shapka + qor) matn bo'yicha chizadi; matnning o'zi chizilmaydi. paint — matn o'lchami, shrifti va rangi. */
    public void drawDecor(Canvas canvas, CharSequence text, int start, int end, float x, int y, Paint paint) {
        final float w = paint.measureText(text, start, end);
        final float u = paint.getTextSize() / 64f; // namuna 64px shriftda chizilgan — hammasi shunga nisbatan
        final int tc = paint.getColor();
        final boolean darkBg = (Color.red(tc) * 299 + Color.green(tc) * 587 + Color.blue(tc) * 114) / 1000 > 140; // oq matn → qorong'i fon
        final int alpha = paint.getAlpha();

        // ── qor uyumi (harflar tagida, biroz ichiga botgan) ──
        float base = y + u;
        float x0 = x - 14 * u, x1 = x + w + 16 * u;
        path.reset();
        final int n = 48;
        for (int i = 0; i <= n; i++) {
            float f = i / (float) n;
            float bump = (float) (3.5 * Math.sin(f * Math.PI * 6.3 + 0.6) + 2 * Math.sin(f * Math.PI * 13 + 1.3));
            float edge = Math.min(1f, Math.min(f * 7f, (1f - f) * 7f));
            float px = x0 + (x1 - x0) * f, py = base - (4 + bump) * u * edge;
            if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
        }
        path.lineTo(x1, base + 16 * u);
        path.lineTo(x0, base + 16 * u);
        path.close();
        fill.setColor(darkBg ? 0xFFECF3FA : 0xFFFFFFFF);
        fill.setAlpha(alpha);
        canvas.drawPath(path, fill);
        fill.setColor(darkBg ? 0xFFCDDCEA : 0xFFE1EAF3);
        fill.setAlpha(alpha);
        canvas.drawRect(x0 + 10 * u, base + 9 * u, x1 - 10 * u, base + 16 * u, fill);
        if (!darkBg) {
            // oq fonda qor ko'rinishi uchun yupqa kontur (faqat yuqori qirrasi)
            path.reset();
            for (int i = 0; i <= n; i++) {
                float f = i / (float) n;
                float bump = (float) (3.5 * Math.sin(f * Math.PI * 6.3 + 0.6) + 2 * Math.sin(f * Math.PI * 13 + 1.3));
                float edge = Math.min(1f, Math.min(f * 7f, (1f - f) * 7f));
                float px = x0 + (x1 - x0) * f, py = base - (4 + bump) * u * edge;
                if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
            }
            stroke.setColor(0xFFB8C7D6);
            stroke.setAlpha(alpha);
            stroke.setStrokeWidth(Math.max(1f, 3 * u));
            canvas.drawPath(path, stroke);
        }

        // ── Qorbobo shapkasi («A» harfining uchida) ──
        if (end - start < 1 || text.charAt(start) != 'A') return;
        paint.getTextBounds("A", 0, 1, aBounds);
        final float aw = aBounds.width();
        final float hw = aw * 1.32f, hh = hw * 1.05f;
        final float acx = x + aBounds.left + aw / 2f;
        final float aTop = y + aBounds.top;
        // shapka koordinatalari: (0..hw, 0..hh); burilish nuqtasi — mo'yna markazi
        final float pivX = hw * 0.5f, pivY = hh * 0.78f;
        canvas.save();
        canvas.translate(acx + hw * 0.04f - pivX, aTop + hh * 0.10f - pivY);
        canvas.rotate(-16, pivX, pivY);

        path.reset();
        path.moveTo(hw * 0.05f, hh * 0.78f);
        path.lineTo(hw * 0.20f, hh * 0.30f);
        path.lineTo(hw * 0.55f, hh * 0.02f);
        path.lineTo(hw * 1.05f, hh * 0.10f);
        path.lineTo(hw * 1.12f, hh * 0.30f);
        path.lineTo(hw * 0.80f, hh * 0.30f);
        path.lineTo(hw * 0.95f, hh * 0.78f);
        path.close();
        fill.setColor(0xFFE53935);
        fill.setAlpha(alpha);
        canvas.drawPath(path, fill);

        path.reset();
        path.moveTo(hw * 0.55f, hh * 0.02f);
        path.lineTo(hw * 1.05f, hh * 0.10f);
        path.lineTo(hw * 0.80f, hh * 0.30f);
        path.lineTo(hw * 0.62f, hh * 0.40f);
        path.close();
        fill.setColor(0xFFC62828);
        fill.setAlpha(alpha);
        canvas.drawPath(path, fill);

        stroke.setColor(0xFFD6DEE6);
        stroke.setAlpha(alpha);
        stroke.setStrokeWidth(Math.max(1f, 2 * u));
        fill.setColor(0xFFFFFFFF);
        fill.setAlpha(alpha);
        rect.set(-hw * 0.02f, hh * 0.67f, hw * 1.02f, hh * 0.91f);
        float r = hh * 0.12f;
        canvas.drawRoundRect(rect, r, r, fill);
        canvas.drawRoundRect(rect, r, r, stroke);

        float pr = hw * 0.13f;
        canvas.drawCircle(hw * 1.10f, hh * 0.33f, pr, fill);
        canvas.drawCircle(hw * 1.10f, hh * 0.33f, pr, stroke);
        canvas.restore();
    }
}
