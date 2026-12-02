package org.telegram.ui.Components;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;

/**
 * AlfaGram: kirish ekrani (IntroActivity) sahifalari ikonkalari.
 * Har sahifaga o'z matniga mos ikonka: 0 — AlfaGram logotipi, qolganlari — animatsiyali Lottie.
 * ViewPager surilganda chiqib ketayotgan ikonka kichrayib/aylanib so'nadi, keluvchisi kattalashib chiqadi;
 * sahifa to'xtaganda uning animatsiyasi boshidan o'ynaydi (takrorlanadi), ko'rinmaydiganlari to'xtatiladi.
 */
public class AlfaIntroIcons extends FrameLayout {

    public static final int SIZE_DP = 150;

    /** Sahifalar tartibi IntroActivity'dagi matnlar bilan bir xil bo'lishi SHART. */
    private static final int[] LOTTIE = {
            0,                        // 0: AlfaGram (logotip)
            R.raw.utyan_private,      // 1: Ghost rejim
            R.raw.utyan_saved_messages, // 2: O'chirilgan xabarlar qoladi
            R.raw.utyan_draw,         // 3: Tahrir tarixi
            R.raw.report_police,      // 4: Firibgarlikdan himoya
            R.raw.utyan_passcode,     // 5: Chat qulfi
    };

    private final View[] items = new View[LOTTIE.length];
    private final boolean[] playing = new boolean[LOTTIE.length];
    private final boolean animate;
    private ImageView logoView;
    private ValueAnimator breath;
    private int settledPage = -1;

    public AlfaIntroIcons(Context context) {
        super(context);
        setClipChildren(false);
        animate = AlfaAnim.enabled();
        for (int i = 0; i < LOTTIE.length; i++) {
            View v;
            if (LOTTIE[i] == 0) {
                // tashqi qobiq — surish transformi, ichki logoView — kirish/nafas animatsiyasi
                FrameLayout holder = new FrameLayout(context);
                holder.setClipChildren(false);
                logoView = new ImageView(context);
                logoView.setImageResource(R.drawable.alfa_logo);
                logoView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                holder.addView(logoView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
                v = holder;
            } else {
                RLottieImageView lottie = new RLottieImageView(context);
                lottie.setAutoRepeat(true);
                lottie.setAnimation(LOTTIE[i], SIZE_DP, SIZE_DP);
                v = lottie;
            }
            v.setVisibility(i == 0 ? VISIBLE : GONE);
            items[i] = v;
            addView(v, LayoutHelper.createFrame(SIZE_DP, SIZE_DP, Gravity.CENTER));
        }
        if (animate) {
            // birinchi ochilishda logotip "sakrab" chiqadi
            logoView.setAlpha(0f);
            logoView.setScaleX(0.6f);
            logoView.setScaleY(0.6f);
            logoView.post(() -> {
                try {
                    logoView.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(120).setDuration(550)
                            .setInterpolator(CubicBezierInterpolator.EASE_OUT_BACK)
                            .withEndAction(this::startBreath).start();
                } catch (Throwable e) {
                    logoView.setAlpha(1f);
                    logoView.setScaleX(1f);
                    logoView.setScaleY(1f);
                }
            });
        }
    }

    /** ViewPager.onPageScrolled'dan: position + offset (0..1). */
    public void setScroll(int position, float offset) {
        float pos = position + offset;
        int dpShift = AndroidUtilities.dp(70);
        for (int i = 0; i < items.length; i++) {
            View v = items[i];
            float d = i - pos;
            float ad = Math.abs(d);
            if (ad >= 1f) {
                if (v.getVisibility() != GONE) {
                    v.setVisibility(GONE);
                }
                setPlaying(i, false);
                continue;
            }
            if (v.getVisibility() != VISIBLE) {
                v.setVisibility(VISIBLE);
            }
            float k = 1f - ad;
            float s = 0.45f + 0.55f * CubicBezierInterpolator.EASE_OUT.getInterpolation(k);
            v.setScaleX(s);
            v.setScaleY(s);
            v.setAlpha(Math.max(0f, Math.min(1f, 1f - ad * 1.6f)));
            v.setTranslationX(d * dpShift);
            v.setRotation(d * 18f);
            setPlaying(i, ad < 0.5f);
        }
        int settled = offset == 0f ? position : -1;
        if (settled != settledPage) {
            if (settled >= 0 && settled < items.length && items[settled] instanceof RLottieImageView) {
                // sahifaga qaytib kelinganda animatsiya boshidan
                RLottieImageView l = (RLottieImageView) items[settled];
                if (l.getAnimatedDrawable() != null) {
                    l.getAnimatedDrawable().setCurrentFrame(0, false);
                }
                l.playAnimation();
                playing[settled] = true;
            }
            settledPage = settled;
        }
        if (breath != null) {
            if (pos < 1f) {
                if (!breath.isRunning()) breath.start();
            } else if (breath.isRunning()) {
                breath.cancel();
            }
        }
    }

    private void setPlaying(int i, boolean play) {
        if (!(items[i] instanceof RLottieImageView) || playing[i] == play) {
            return;
        }
        playing[i] = play;
        RLottieImageView l = (RLottieImageView) items[i];
        if (play) {
            l.playAnimation();
        } else {
            l.stopAnimation();
        }
    }

    /** logotip sekin "nafas oladi" (1 ↔ 1.04) — faqat 1-sahifada */
    private void startBreath() {
        if (!animate || breath != null) {
            return;
        }
        breath = ValueAnimator.ofFloat(0f, 1f);
        breath.setDuration(1800);
        breath.setRepeatMode(ValueAnimator.REVERSE);
        breath.setRepeatCount(ValueAnimator.INFINITE);
        breath.setInterpolator(CubicBezierInterpolator.EASE_BOTH);
        breath.addUpdateListener(a -> {
            float s = 1f + 0.04f * (float) a.getAnimatedValue();
            logoView.setScaleX(s);
            logoView.setScaleY(s);
        });
        breath.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (breath != null) {
            breath.cancel();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (breath != null && settledPage == 0) {
            breath.start();
        }
    }
}
