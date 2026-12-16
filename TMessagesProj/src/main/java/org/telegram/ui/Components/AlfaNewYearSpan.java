package org.telegram.ui.Components;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.style.ReplacementSpan;

import java.util.Calendar;

/**
 * AlfaGram: Yangi yil bezagi — asosiy sarlavhadagi «AlfaGram» yozuvi: «A» harfida Qorbobo shapkasi,
 * harflar tagida qor uyumi. Faqat 15-dekabr – 14-yanvar oralig'ida (isSeason), Sozlamalar → AlfaGram'dan o'chiriladi.
 * Sarlavha ko'rinishi (SimpleTextView) 8dp yuqori padding'ga ega, ActionBar clipChildren=false — shapka kesilmaydi.
 */
public class AlfaNewYearSpan extends ReplacementSpan {

    private static boolean seasonCached;
    private static long seasonCheckedAt;

    /** Har kadrda chaqiriladi — natija bir daqiqa keshlanadi (Calendar har safar yaratilmasin). */
    public static boolean isSeason() {
        final long now = System.currentTimeMillis();
        if (seasonCheckedAt == 0 || Math.abs(now - seasonCheckedAt) > 60_000) {
            Calendar c = Calendar.getInstance();
            int m = c.get(Calendar.MONTH), d = c.get(Calendar.DAY_OF_MONTH);
            seasonCached = (m == Calendar.DECEMBER && d >= 15) || (m == Calendar.JANUARY && d <= 14);
            seasonCheckedAt = now;
        }
        return seasonCached;
    }

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path top = new Path();
    private final Rect aBounds = new Rect();
    private final RectF rect = new RectF();

    /** Qor uyumi tepaliklari: (nisbiy x, balandlik u'da). */
    private static final float[] HILLS = {0f, 0.5f, 0.05f, 4f, 0.15f, 7.5f, 0.27f, 5f, 0.39f, 8.5f, 0.52f, 5.5f, 0.64f, 8f, 0.77f, 5f, 0.88f, 7f, 0.96f, 3.5f, 1f, 0.5f};
    /** Yaltiroqlar: (nisbiy x, y u'da, o'lcham u'da, rang). */
    private static final float[] SPARKS = {0.15f, -3f, 3.4f, 0.42f, 2f, 2.4f, 0.64f, -3.5f, 3.8f, 0.86f, 1.5f, 2.6f};
    private static final int[] SPARK_COLORS = {0xFF64B5F6, 0xFF90CAF9, 0xFF4FC3F7, 0xFF81D4FA};

    public AlfaNewYearSpan() {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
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

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private void solid(int color, int alpha) {
        fill.setShader(null);
        fill.setColor(color);
        fill.setAlpha(Color.alpha(color) * alpha / 255);
    }

    private void shaded(Shader shader, int alpha) {
        fill.setColor(0xFFFFFFFF);
        fill.setAlpha(alpha);
        fill.setShader(shader);
    }

    /** Bezakni (shapka + qor) matn bo'yicha chizadi; matnning o'zi chizilmaydi. paint — matn o'lchami, shrifti va rangi. */
    public void drawDecor(Canvas canvas, CharSequence text, int start, int end, float x, int y, Paint paint) {
        // xato bo'lsa ham canvas holati (translate/rotate) tiklanadi — keyingi chizilganlar qiyshaymasin
        final int sc = canvas.save();
        try {
            drawDecorImpl(canvas, text, start, end, x, y, paint);
        } finally {
            fill.setShader(null);
            canvas.restoreToCount(sc);
        }
    }

    private void drawDecorImpl(Canvas canvas, CharSequence text, int start, int end, float x, int y, Paint paint) {
        if (text == null || end <= start) {
            return;
        }
        final float w = paint.measureText(text, start, end);
        final float u = paint.getTextSize() / 64f; // namuna 64px shriftda chizilgan — hammasi shunga nisbatan
        if (!(u > 0) || !(w > 0) || Float.isInfinite(w)) {
            return;
        }
        final int tc = paint.getColor();
        final boolean darkBg = (Color.red(tc) * 299 + Color.green(tc) * 587 + Color.blue(tc) * 114) / 1000 > 140; // oq matn → qorong'i fon
        final int alpha = paint.getAlpha();

        // ── qor uyumi: silliq to'lqinli tepaliklar (Catmull-Rom → Bezier) ──
        final float base = y + 4 * u;
        final float x0 = x - 9 * u, x1 = x + w + 11 * u;
        final int n = HILLS.length / 2;
        final float[] px = new float[n], py = new float[n];
        for (int i = 0; i < n; i++) {
            px[i] = lerp(x0, x1, HILLS[i * 2]);
            py[i] = base - HILLS[i * 2 + 1] * u;
        }
        top.reset();
        top.moveTo(px[0], py[0]);
        for (int i = 0; i < n - 1; i++) {
            int i0 = Math.max(0, i - 1), i3 = Math.min(n - 1, i + 2);
            top.cubicTo(px[i] + (px[i + 1] - px[i0]) / 6f, py[i] + (py[i + 1] - py[i0]) / 6f,
                    px[i + 1] - (px[i3] - px[i]) / 6f, py[i + 1] - (py[i3] - py[i]) / 6f,
                    px[i + 1], py[i + 1]);
        }
        final float bot = base + 8 * u;
        path.set(top);
        path.cubicTo(x1 + 4 * u, base + 2 * u, x1 + u, bot, x1 - 7 * u, bot);
        path.lineTo(x0 + 7 * u, bot);
        path.cubicTo(x0 - u, bot, x0 - 4 * u, base + 2 * u, px[0], py[0]);
        path.close();

        solid(darkBg ? 0x4D000000 : 0x1A000000, alpha);
        canvas.save();
        canvas.translate(0, 1.8f * u);
        canvas.drawPath(path, fill);
        canvas.restore();
        shaded(new LinearGradient(0, base - 8 * u, 0, bot,
                new int[]{0xFFFFFFFF, 0xFFF1F6FB, darkBg ? 0xFFC2D4E6 : 0xFFD3E1EF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP), alpha);
        canvas.drawPath(path, fill);
        stroke.setShader(null);
        stroke.setColor(darkBg ? 0xFFA9C1D9 : 0xFFBFD0E1);
        stroke.setAlpha(alpha);
        stroke.setStrokeWidth(Math.max(1f, 1.3f * u));
        canvas.drawPath(top, stroke);

        // yaltiroqlar (to'rt uchli yulduzcha)
        for (int i = 0; i < SPARK_COLORS.length; i++) {
            float cx = lerp(x0, x1, SPARKS[i * 3]), cy = base + SPARKS[i * 3 + 1] * u, r = SPARKS[i * 3 + 2] * u;
            path.reset();
            path.moveTo(cx, cy - r);
            path.quadTo(cx, cy, cx + r, cy);
            path.quadTo(cx, cy, cx, cy + r);
            path.quadTo(cx, cy, cx - r, cy);
            path.quadTo(cx, cy, cx, cy - r);
            path.close();
            solid(SPARK_COLORS[i], alpha);
            canvas.drawPath(path, fill);
        }

        // ── Qorbobo shapkasi («A» harfining uchida) ──
        if (end - start < 1 || text.charAt(start) != 'A') {
            fill.setShader(null);
            return;
        }
        paint.getTextBounds("A", 0, 1, aBounds);
        final float aw = aBounds.width();
        if (!(aw > 0)) {
            return;
        }
        final float hw = aw * 1.30f, hh = hw;
        final float acx = x + aBounds.left + aw / 2f;
        final float aTop = y + aBounds.top;
        canvas.save();
        canvas.translate(acx - hw * 0.50f, aTop - hh * 0.80f);
        canvas.rotate(-12, hw * 0.5f, hh * 0.85f);

        // shapka tanasi — egilgan konus, uchi o'ngga osilgan
        path.reset();
        path.moveTo(hw * 0.06f, hh * 0.80f);
        path.cubicTo(hw * 0.10f, hh * 0.45f, hw * 0.30f, hh * 0.10f, hw * 0.62f, hh * 0.06f);
        path.cubicTo(hw * 0.86f, hh * 0.03f, hw * 1.04f, hh * 0.18f, hw * 1.12f, hh * 0.40f);
        path.cubicTo(hw * 1.02f, hh * 0.34f, hw * 0.88f, hh * 0.32f, hw * 0.80f, hh * 0.40f);
        path.cubicTo(hw * 0.84f, hh * 0.55f, hw * 0.90f, hh * 0.68f, hw * 0.94f, hh * 0.80f);
        path.close();
        shaded(new LinearGradient(hw * 0.1f, hh * 0.1f, hw * 0.9f, hh * 0.8f,
                new int[]{0xFFFF5A5A, 0xFFE53935, 0xFFB71C1C}, new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP), alpha);
        canvas.drawPath(path, fill);

        // chap tomonda yaltiroq chiziq
        path.reset();
        path.moveTo(hw * 0.20f, hh * 0.72f);
        path.cubicTo(hw * 0.22f, hh * 0.48f, hw * 0.34f, hh * 0.24f, hw * 0.54f, hh * 0.15f);
        stroke.setColor(0x40FFFFFF);
        stroke.setAlpha(0x40 * alpha / 255);
        stroke.setStrokeWidth(hw * 0.07f);
        canvas.drawPath(path, stroke);

        // burilish soyasi (uchi egilgan joy)
        path.reset();
        path.moveTo(hw * 0.80f, hh * 0.40f);
        path.cubicTo(hw * 0.88f, hh * 0.32f, hw * 1.02f, hh * 0.34f, hw * 1.12f, hh * 0.40f);
        path.cubicTo(hw * 1.00f, hh * 0.24f, hw * 0.86f, hh * 0.22f, hw * 0.74f, hh * 0.30f);
        path.close();
        solid(0x55000000, alpha);
        canvas.drawPath(path, fill);

        // mo'yna — do'mboq qirrali bant
        final float furTop = hh * 0.70f, furBot = hh * 0.94f, furMid = (furTop + furBot) / 2f;
        path.reset();
        path.setFillType(Path.FillType.WINDING);
        for (int i = 0; i <= 7; i++) {
            boolean odd = (i & 1) == 1;
            path.addCircle(lerp(-hw * 0.02f, hw * 1.02f, i / 7f), furMid + (odd ? 0.02f * hh : 0), (furBot - furTop) * (odd ? 0.56f : 0.62f), Path.Direction.CW);
        }
        rect.set(-hw * 0.02f, furTop + hh * 0.02f, hw * 1.02f, furBot - hh * 0.02f);
        path.addRoundRect(rect, hh * 0.06f, hh * 0.06f, Path.Direction.CW);
        solid(0x40000000, alpha);
        canvas.save();
        canvas.translate(0, hh * 0.04f);
        canvas.drawPath(path, fill);
        canvas.restore();
        shaded(new LinearGradient(0, furTop - hh * 0.06f, 0, furBot + hh * 0.06f,
                new int[]{0xFFFFFFFF, 0xFFF3F6F9, 0xFFC7D3DF}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP), alpha);
        canvas.drawPath(path, fill);

        // pompon — momiq shar
        final float pcx = hw * 1.13f, pcy = hh * 0.44f, pr = hw * 0.15f;
        solid(0x40000000, alpha);
        canvas.drawCircle(pcx + pr * 0.12f, pcy + pr * 0.22f, pr * 1.05f, fill);
        path.reset();
        for (int i = 0; i < 9; i++) {
            double a = i * 2 * Math.PI / 9;
            path.addCircle(pcx + (float) Math.cos(a) * pr * 0.62f, pcy + (float) Math.sin(a) * pr * 0.62f, pr * 0.45f, Path.Direction.CW);
        }
        path.addCircle(pcx, pcy, pr * 0.75f, Path.Direction.CW);
        shaded(new RadialGradient(pcx - pr * 0.35f, pcy - pr * 0.4f, pr * 1.5f,
                new int[]{0xFFFFFFFF, 0xFFEFF3F7, 0xFFC5D1DD}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP), alpha);
        canvas.drawPath(path, fill);
        fill.setShader(null);
        canvas.restore();
    }
}
