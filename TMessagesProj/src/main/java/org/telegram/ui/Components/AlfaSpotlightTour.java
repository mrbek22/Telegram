package org.telegram.ui.Components;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.AndroidUtilities;

import java.util.ArrayList;

import static org.telegram.messenger.AndroidUtilities.dp;

/**
 * AlfaGram: ekran bo'yicha qadam-baqadam tanishtiruv (spotlight / coach marks).
 * Ekran qoraytiriladi, ro'yxatdagi bir guruh qator (from..to adapter pozitsiyalari) yoritiladi,
 * yonida ko'k izoh pufakchasi. Tepada "1 / 6" va "O'tkazib yuborish". Istalgan joyga bosish — keyingi qadam.
 * Oyna (decor view) ustiga qo'yiladi — action bar ham qoraytiriladi.
 */
public class AlfaSpotlightTour extends FrameLayout {

    public static class Step {
        final int from, to;
        final String title, text;

        public Step(int from, int to, String title, String text) {
            this.from = from;
            this.to = to;
            this.title = title;
            this.text = text;
        }
    }

    private static final int DIM_COLOR = 0xB3000000;
    private static final int BUBBLE_COLOR = 0xFF1E88E5;

    private final RecyclerView listView;
    private final ArrayList<Step> steps;
    private final Runnable onFinish;

    private final Paint clearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrowPath = new Path();

    private final LinearLayout bubble;
    private final TextView titleView, textView, counterView, skipView;

    private int current = -1;
    private final RectF fromRect = new RectF();
    private final RectF hole = new RectF();
    private final RectF tmp = new RectF();
    private final int[] loc = new int[2];
    private final int[] myLoc = new int[2];
    private float progress = 1f;
    private float appear = 0f;
    private boolean finishing;
    private ValueAnimator stepAnimator;
    private final RecyclerView.OnScrollListener scrollListener = new RecyclerView.OnScrollListener() {
        @Override
        public void onScrolled(RecyclerView recyclerView, int dx, int dy) {
            invalidate();
        }
    };

    private AlfaSpotlightTour(Context context, RecyclerView listView, ArrayList<Step> steps, Runnable onFinish) {
        super(context);
        this.listView = listView;
        this.steps = steps;
        this.onFinish = onFinish;
        setWillNotDraw(false);
        setLayerType(LAYER_TYPE_HARDWARE, null);

        clearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(dp(2.5f));
        ringPaint.setColor(0xFF42A5F5);
        bubblePaint.setColor(BUBBLE_COLOR);

        bubble = new LinearLayout(context);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setPadding(dp(16), dp(12), dp(16), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(BUBBLE_COLOR);
        bg.setCornerRadius(dp(18));
        bubble.setBackground(bg);
        titleView = new TextView(context);
        titleView.setTextColor(0xFFFFFFFF);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        titleView.setTypeface(AndroidUtilities.bold());
        bubble.addView(titleView);
        textView = new TextView(context);
        textView.setTextColor(0xFFFFFFFF);
        textView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        textView.setLineSpacing(dp(1.5f), 1f);
        bubble.addView(textView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        addView(bubble, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.TOP, 0, 0, 0, 0));

        counterView = pill(context);
        addView(counterView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL | Gravity.TOP));
        skipView = pill(context);
        skipView.setText(AlfaCyrillic.ui("O'tkazib yuborish"));
        skipView.setOnClickListener(v -> finish());
        addView(skipView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.RIGHT | Gravity.TOP, 0, 0, 12, 0));

        setOnClickListener(v -> next());
    }

    private static TextView pill(Context context) {
        TextView t = new TextView(context);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        t.setTypeface(AndroidUtilities.bold());
        t.setPadding(dp(14), dp(7), dp(14), dp(7));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x59FFFFFF);
        bg.setCornerRadius(dp(18));
        t.setBackground(bg);
        return t;
    }

    /** Tanishtiruvni oyna ustida boshlaydi. Qaytaradi: ko'rsatilgan tour (yopish uchun) yoki null. */
    public static AlfaSpotlightTour show(Activity activity, RecyclerView listView, ArrayList<Step> steps, Runnable onFinish) {
        if (activity == null || listView == null || steps == null || steps.isEmpty()) {
            return null;
        }
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        AlfaSpotlightTour tour = new AlfaSpotlightTour(activity, listView, steps, onFinish);
        decor.addView(tour, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        listView.addOnScrollListener(tour.scrollListener);
        tour.setAlpha(0f);
        tour.animate().alpha(1f).setDuration(220).start();
        tour.goTo(0);
        return tour;
    }

    public boolean isShowing() {
        return getParent() != null && !finishing;
    }

    private void next() {
        if (current + 1 >= steps.size()) {
            finish();
        } else {
            goTo(current + 1);
        }
    }

    private void goTo(int index) {
        if (current >= 0) {
            fromRect.set(hole);
        }
        boolean first = current < 0;
        current = index;
        Step s = steps.get(index);
        titleView.setText(s.title);
        textView.setText(s.text);
        counterView.setText((index + 1) + " / " + steps.size());
        skipView.setVisibility(index == steps.size() - 1 ? INVISIBLE : VISIBLE);
        bubble.setAlpha(0f);
        scrollToStep(s);

        if (stepAnimator != null) {
            stepAnimator.cancel();
        }
        if (first) {
            progress = 1f;
            post(() -> {
                updateLayoutForStep();
                bubble.animate().alpha(1f).setDuration(200).start();
            });
            return;
        }
        progress = 0f;
        stepAnimator = ValueAnimator.ofFloat(0f, 1f);
        stepAnimator.setDuration(380);
        stepAnimator.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        stepAnimator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        stepAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                updateLayoutForStep();
                bubble.animate().alpha(1f).setDuration(180).start();
            }
        });
        stepAnimator.start();
    }

    /** Guruh ekranning ~uchdan biriga kelsin; ko'rinmayotgan bo'lsa — darhol o'sha joyga sakraydi. */
    private void scrollToStep(Step s) {
        RecyclerView.ViewHolder vh = listView.findViewHolderForAdapterPosition(s.from);
        int desiredTop = (int) (listView.getHeight() * 0.28f);
        if (vh != null) {
            int dy = vh.itemView.getTop() - desiredTop;
            if (Math.abs(dy) > dp(4)) {
                listView.smoothScrollBy(0, dy);
            }
        } else if (listView.getLayoutManager() instanceof LinearLayoutManager) {
            ((LinearLayoutManager) listView.getLayoutManager()).scrollToPositionWithOffset(s.from, desiredTop);
        }
    }

    /** Joriy qadam qatorlarining (ekrandagi) umumiy to'rtburchagi. */
    private boolean computeTarget(RectF out) {
        if (current < 0) {
            return false;
        }
        Step s = steps.get(current);
        getLocationInWindow(myLoc);
        boolean any = false;
        for (int p = s.from; p <= s.to; p++) {
            RecyclerView.ViewHolder vh = listView.findViewHolderForAdapterPosition(p);
            if (vh == null) {
                continue;
            }
            View v = vh.itemView;
            v.getLocationInWindow(loc);
            float l = loc[0] - myLoc[0], t = loc[1] - myLoc[1];
            tmp.set(l, t, l + v.getWidth(), t + v.getHeight());
            if (!any) {
                out.set(tmp);
                any = true;
            } else {
                out.union(tmp);
            }
        }
        if (any) {
            // ro'yxat chegarasidan chiqmasin
            listView.getLocationInWindow(loc);
            float top = loc[1] - myLoc[1], bottom = top + listView.getHeight();
            out.top = Math.max(out.top, top);
            out.bottom = Math.min(out.bottom, bottom);
            out.inset(dp(6), -dp(4));
        }
        return any;
    }

    private void updateLayoutForStep() {
        if (!computeTarget(hole)) {
            return;
        }
        int w = getWidth(), h = getHeight();
        int margin = dp(24);
        int maxW = Math.min(w - margin * 2, dp(340));
        bubble.measure(MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(h, MeasureSpec.AT_MOST));
        int bw = bubble.getMeasuredWidth(), bh = bubble.getMeasuredHeight();
        // ota FrameLayout keyin WRAP_CONTENT bilan butun eniga qayta o'lchaydi — matn ekrandan chiqib ketardi; enini qotiramiz
        ViewGroup.LayoutParams blp = bubble.getLayoutParams();
        if (blp != null && blp.width != bw) {
            blp.width = bw;
            bubble.setLayoutParams(blp);
        }
        float x = Math.max(margin, Math.min(w - margin - bw, hole.centerX() - bw / 2f));
        boolean below = hole.centerY() < h * 0.45f || hole.top - bh - dp(16) < dp(110);
        float y = below ? hole.bottom + dp(14) : hole.top - bh - dp(14);
        y = Math.max(dp(100), Math.min(h - bh - dp(24), y));
        bubble.setTranslationX(x);
        bubble.setTranslationY(y);
        bubble.setTag(below);
        invalidate();
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        // tepadagi tugmalar action bar balandligida
        int barTop = AndroidUtilities.statusBarHeight + (org.telegram.ui.ActionBar.ActionBar.getCurrentActionBarHeight() - counterView.getMeasuredHeight()) / 2;
        counterView.setTranslationY(barTop);
        skipView.setTranslationY(barTop);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        RectF target = tmp2;
        boolean has = computeTarget(target);
        if (has) {
            if (progress < 1f && fromRect.width() > 0) {
                hole.set(
                        AndroidUtilities.lerp(fromRect.left, target.left, progress),
                        AndroidUtilities.lerp(fromRect.top, target.top, progress),
                        AndroidUtilities.lerp(fromRect.right, target.right, progress),
                        AndroidUtilities.lerp(fromRect.bottom, target.bottom, progress));
            } else {
                hole.set(target);
            }
        }
        canvas.drawColor(DIM_COLOR);
        if (has) {
            float r = dp(22);
            canvas.drawRoundRect(hole, r, r, clearPaint);
            tmp.set(hole);
            tmp.inset(-dp(2), -dp(2));
            canvas.drawRoundRect(tmp, r + dp(2), r + dp(2), ringPaint);
            if (progress >= 1f && bubble.getAlpha() > 0f) {
                // pufakcha ko'rsatkichi (uchburchak) yoritilgan joy tomonga
                boolean below = Boolean.TRUE.equals(bubble.getTag());
                float ax = Math.max(bubble.getTranslationX() + dp(24), Math.min(bubble.getTranslationX() + bubble.getWidth() - dp(24), hole.centerX()));
                float ay = below ? bubble.getTranslationY() : bubble.getTranslationY() + bubble.getHeight();
                float d = dp(9);
                arrowPath.rewind();
                arrowPath.moveTo(ax - d, ay);
                arrowPath.lineTo(ax, below ? ay - d : ay + d);
                arrowPath.lineTo(ax + d, ay);
                arrowPath.close();
                bubblePaint.setAlpha((int) (255 * bubble.getAlpha()));
                canvas.drawPath(arrowPath, bubblePaint);
            }
        }
    }

    private final RectF tmp2 = new RectF();

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        super.onTouchEvent(event);
        return true; // ostidagi ekranga teginish o'tmaydi
    }

    public void finish() {
        if (finishing) {
            return;
        }
        finishing = true;
        if (stepAnimator != null) {
            stepAnimator.cancel();
        }
        listView.removeOnScrollListener(scrollListener);
        animate().alpha(0f).setDuration(200).withEndAction(this::removeNow).start();
        if (onFinish != null) {
            onFinish.run();
        }
    }

    /** Ekran yopilayotganda — animatsiyasiz olib tashlash. */
    public void removeNow() {
        finishing = true;
        listView.removeOnScrollListener(scrollListener);
        if (getParent() instanceof ViewGroup) {
            ((ViewGroup) getParent()).removeView(this);
        }
    }
}
