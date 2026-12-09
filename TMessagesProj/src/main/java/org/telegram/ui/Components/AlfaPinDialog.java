package org.telegram.ui.Components;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BotWebViewVibrationEffect;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;

import static org.telegram.messenger.AndroidUtilities.dp;

/**
 * AlfaGram — yashirin chatlar kodi uchun to'liq ekranli oyna (Telegram'ning ilova paroli uslubida):
 * qulf animatsiyasi, 4 ta nuqta, katta raqam tugmalari, xatoda silkinish va titrash,
 * ketma-ket xato urinishlarda vaqtincha bloklash. Harfli-raqamli parol uchun — maydon va tugma.
 */
public class AlfaPinDialog extends Dialog {

    public interface Checker {
        /** true — kod to'g'ri (oyna yopiladi). */
        boolean check(String code);
    }

    public interface SetListener {
        void onSet(String code);
    }

    private static final int PIN_LENGTH = 4;
    private static final int FREE_ATTEMPTS = 5;

    // ketma-ket xato urinishlar (ilova ishlab turguncha) — tanlab topishdan himoya
    private static int failCount;
    private static long lockedUntil;

    private final boolean numeric;
    private final boolean setupMode;
    private final Checker checker;
    private final SetListener setListener;
    private final String baseTitle;
    private final String baseSubtitle;
    private Runnable onCancel;
    private boolean succeeded;

    private String firstCode;
    private final StringBuilder digits = new StringBuilder();

    private final int textColor;
    private final int grayColor;
    private final int accentColor;
    private final int redColor;

    private RLottieImageView lockView;
    private TextView titleView;
    private TextView subtitleView;
    private LinearLayout dotsLayout;
    private final View[] dots = new View[PIN_LENGTH];
    private EditTextBoldCursor passwordField;
    private LinearLayout keypad;

    private final Runnable lockTicker = new Runnable() {
        @Override
        public void run() {
            updateLockState();
        }
    };

    /** Kodni so'rash (yashirin chatlarni ochish). To'g'ri bo'lsa oyna yopilib onSuccess ishlaydi. */
    public static AlfaPinDialog ask(Context context, String title, boolean numeric, Checker checker, Runnable onSuccess, Runnable onCancel) {
        AlfaPinDialog d = new AlfaPinDialog(context, title,
                AlfaCyrillic.ui(numeric ? "4 raqamli PIN kodni kiriting" : "Parolni kiriting"), numeric, false, checker, null);
        d.onCancel = onCancel;
        d.successAction = onSuccess;
        d.show();
        return d;
    }

    private Runnable successAction;
    private boolean showingLockText;

    /** Yangi kod o'rnatish: ikki marta kiritiladi. */
    public static AlfaPinDialog create(Context context, boolean numeric, SetListener listener) {
        AlfaPinDialog d = new AlfaPinDialog(context, AlfaCyrillic.ui(numeric ? "Yangi PIN kod" : "Yangi parol"),
                AlfaCyrillic.ui(numeric ? "4 ta raqam o'ylab toping. Uni unutmang: tiklab bo'lmaydi." : "Kamida 4 belgi. Uni unutmang: tiklab bo'lmaydi."),
                numeric, true, null, listener);
        d.show();
        return d;
    }

    private AlfaPinDialog(Context context, String title, String subtitle, boolean numeric, boolean setupMode, Checker checker, SetListener setListener) {
        super(context, android.R.style.Theme_DeviceDefault_NoActionBar);
        this.numeric = numeric;
        this.setupMode = setupMode;
        this.checker = checker;
        this.setListener = setListener;
        this.baseTitle = title;
        this.baseSubtitle = subtitle;

        final int bg = Theme.getColor(Theme.key_windowBackgroundWhite);
        textColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText);
        grayColor = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
        accentColor = Theme.getColor(Theme.key_featuredStickers_addButton);
        redColor = Theme.getColor(Theme.key_text_RedRegular);
        final boolean lightBackground = AndroidUtilities.computePerceivedBrightness(bg) > 0.721f;

        Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(bg));
            window.setStatusBarColor(bg);
            window.setNavigationBarColor(bg);
            int flags = 0;
            if (lightBackground) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (Build.VERSION.SDK_INT >= 26) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
            }
            window.getDecorView().setSystemUiVisibility(flags);
            // kod ekrani skrinshot / so'nggi ilovalarda ko'rinmasin
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            if (!numeric) {
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
            }
        }

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(bg);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });

        ImageView close = new ImageView(context);
        close.setImageResource(R.drawable.ic_close_white);
        close.setColorFilter(new android.graphics.PorterDuffColorFilter(textColor, android.graphics.PorterDuff.Mode.SRC_IN));
        close.setScaleType(ImageView.ScaleType.CENTER);
        close.setBackground(Theme.createSelectorDrawable(Theme.multAlpha(textColor, 0.12f), Theme.RIPPLE_MASK_CIRCLE_20DP));
        close.setContentDescription(AlfaCyrillic.ui("Bekor qilish"));
        close.setOnClickListener(v -> cancel());
        root.addView(close, LayoutHelper.createFrame(48, 48, Gravity.TOP | Gravity.LEFT, 6, 6, 0, 0));

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(column, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.TOP, 0, 56, 0, 0));

        // yuqori qism: qulf, sarlavha, izoh, nuqtalar (yoki parol maydoni)
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER);
        column.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        lockView = new RLottieImageView(context);
        lockView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        lockView.setAnimation(R.raw.passcode_lock, 82, 82);
        lockView.setColorFilter(new android.graphics.PorterDuffColorFilter(accentColor, android.graphics.PorterDuff.Mode.SRC_IN));
        header.addView(lockView, LayoutHelper.createLinear(82, 82, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 14));

        titleView = new TextView(context);
        titleView.setTextColor(textColor);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 21);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setGravity(Gravity.CENTER);
        header.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 32, 0, 32, 0));

        subtitleView = new TextView(context);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setLineSpacing(dp(2), 1f);
        header.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 36, 8, 36, 0));

        if (numeric) {
            dotsLayout = new LinearLayout(context);
            dotsLayout.setOrientation(LinearLayout.HORIZONTAL);
            dotsLayout.setGravity(Gravity.CENTER);
            for (int i = 0; i < PIN_LENGTH; i++) {
                View dot = new View(context);
                dots[i] = dot;
                dotsLayout.addView(dot, LayoutHelper.createLinear(14, 14, 11, 0, 11, 0));
            }
            header.addView(dotsLayout, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 40, Gravity.CENTER_HORIZONTAL, 0, 22, 0, 0));
            keypad = buildKeypad(context);
            column.addView(keypad, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 0, 0, 28));
        } else {
            passwordField = new EditTextBoldCursor(context);
            passwordField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            passwordField.setGravity(Gravity.CENTER);
            passwordField.setSingleLine(true);
            passwordField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            passwordField.setImeOptions(EditorInfo.IME_ACTION_DONE);
            passwordField.setTextColor(textColor);
            passwordField.setHintTextColor(grayColor);
            passwordField.setHint(AlfaCyrillic.ui("Parol"));
            passwordField.setCursorColor(textColor);
            passwordField.setCursorSize(dp(20));
            passwordField.setLineColors(Theme.getColor(Theme.key_windowBackgroundWhiteInputField), accentColor, redColor);
            passwordField.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_DONE || event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER) {
                    submit(passwordField.getText() == null ? "" : passwordField.getText().toString());
                    return true;
                }
                return false;
            });
            header.addView(passwordField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 48, 24, 48, 0));

            TextView button = new TextView(context);
            button.setText(AlfaCyrillic.ui(setupMode ? "Davom etish" : "Ochish"));
            button.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText));
            button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            button.setTypeface(AndroidUtilities.bold());
            button.setGravity(Gravity.CENTER);
            button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(12), accentColor, Theme.getColor(Theme.key_featuredStickers_addButtonPressed)));
            button.setOnClickListener(v -> submit(passwordField.getText() == null ? "" : passwordField.getText().toString()));
            header.addView(button, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50, 48, 24, 48, 0));
        }

        setContentView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
        setOnCancelListener(d -> {
            if (!succeeded && onCancel != null) {
                onCancel.run();
            }
        });

        resetTexts();
        updateDots(false);
    }

    @Override
    public void show() {
        super.show();
        try {
            lockView.playAnimation();
        } catch (Throwable ignore) {
        }
        if (passwordField != null) {
            passwordField.requestFocus();
            AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(passwordField), 250);
        }
        updateLockState();
    }

    @Override
    public void dismiss() {
        AndroidUtilities.cancelRunOnUIThread(lockTicker);
        if (passwordField != null) {
            AndroidUtilities.hideKeyboard(passwordField);
        }
        super.dismiss();
    }

    // ── raqam tugmalari ──

    private static final String[] LETTERS = {"", "", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ"};

    private LinearLayout buildKeypad(Context context) {
        LinearLayout grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        int[][] rows = {{1, 2, 3}, {4, 5, 6}, {7, 8, 9}, {-1, 0, -2}};
        for (int[] row : rows) {
            LinearLayout line = new LinearLayout(context);
            line.setOrientation(LinearLayout.HORIZONTAL);
            for (int key : row) {
                View cell;
                if (key >= 0) {
                    cell = digitButton(context, key);
                } else if (key == -2) {
                    cell = backspaceButton(context);
                } else {
                    cell = new View(context);
                }
                line.addView(cell, LayoutHelper.createLinear(76, 76, 14, 7, 14, 7));
            }
            grid.addView(line, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        }
        return grid;
    }

    private View digitButton(Context context, int digit) {
        FrameLayout button = new FrameLayout(context);
        button.setBackground(Theme.createSimpleSelectorCircleDrawable(dp(76), Theme.multAlpha(textColor, 0.07f), Theme.multAlpha(textColor, 0.18f)));
        button.setContentDescription(String.valueOf(digit));
        button.setHapticFeedbackEnabled(true);
        TextView number = new TextView(context);
        number.setText(String.valueOf(digit));
        number.setTextColor(textColor);
        number.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 30);
        number.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        number.setGravity(Gravity.CENTER);
        button.addView(number, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, LETTERS[digit].isEmpty() ? 0 : -8, 0, 0));
        if (!LETTERS[digit].isEmpty()) {
            TextView letters = new TextView(context);
            letters.setText(LETTERS[digit]);
            letters.setTextColor(grayColor);
            letters.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10);
            letters.setTypeface(AndroidUtilities.bold());
            letters.setLetterSpacing(0.12f);
            letters.setGravity(Gravity.CENTER);
            button.addView(letters, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 0, 22, 0, 0));
        }
        button.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP, android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            onDigit(digit);
        });
        return button;
    }

    private View backspaceButton(Context context) {
        ImageView button = new ImageView(context);
        button.setImageResource(R.drawable.filled_clear);
        button.setColorFilter(new android.graphics.PorterDuffColorFilter(textColor, android.graphics.PorterDuff.Mode.SRC_IN));
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setBackground(Theme.createSelectorDrawable(Theme.multAlpha(textColor, 0.12f), Theme.RIPPLE_MASK_CIRCLE_20DP));
        button.setContentDescription(AlfaCyrillic.ui("O'chirish"));
        button.setOnClickListener(v -> {
            if (digits.length() > 0) {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP, android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                digits.setLength(digits.length() - 1);
                updateDots(true);
            }
        });
        button.setOnLongClickListener(v -> {
            digits.setLength(0);
            updateDots(true);
            return true;
        });
        return button;
    }

    private void onDigit(int digit) {
        if (isLocked()) {
            AndroidUtilities.shakeViewSpring(dotsLayout, 6);
            return;
        }
        if (digits.length() >= PIN_LENGTH) {
            return;
        }
        digits.append(digit);
        updateDots(true);
        if (digits.length() == PIN_LENGTH) {
            final String code = digits.toString();
            AndroidUtilities.runOnUIThread(() -> submit(code), 140);
        }
    }

    private void updateDots(boolean animated) {
        if (dotsLayout == null) {
            return;
        }
        for (int i = 0; i < PIN_LENGTH; i++) {
            boolean filled = i < digits.length();
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            if (filled) {
                d.setColor(accentColor);
            } else {
                d.setColor(0);
                d.setStroke(dp(1.5f), Theme.multAlpha(textColor, 0.35f));
            }
            View dot = dots[i];
            boolean wasFilled = Boolean.TRUE.equals(dot.getTag());
            dot.setBackground(d);
            dot.setTag(filled);
            if (animated && filled && !wasFilled) {
                dot.setScaleX(0.4f);
                dot.setScaleY(0.4f);
                dot.animate().scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(new android.view.animation.OvershootInterpolator(2.5f)).start();
            }
        }
    }

    // ── tekshirish ──

    private void submit(String code) {
        if (isLocked()) {
            shakeError(null);
            return;
        }
        if (setupMode) {
            if (numeric ? !code.matches("[0-9]{" + PIN_LENGTH + "}") : code.length() < 4) {
                shakeError(AlfaCyrillic.ui(numeric ? "PIN aynan 4 ta raqam bo'lishi kerak" : "Parol kamida 4 belgidan iborat bo'lsin"));
                return;
            }
            if (firstCode == null) {
                firstCode = code;
                clearInput();
                titleView.setText(AlfaCyrillic.ui(numeric ? "PIN kodni takrorlang" : "Parolni takrorlang"));
                subtitleView.setText(AlfaCyrillic.ui("Tasdiqlash uchun yana bir marta kiriting"));
                subtitleView.setTextColor(grayColor);
                return;
            }
            if (!firstCode.equals(code)) {
                firstCode = null;
                shakeError(AlfaCyrillic.ui("Kodlar bir xil emas. Qaytadan boshlang"));
                titleView.setText(baseTitle);
                return;
            }
            succeed(() -> {
                if (setListener != null) {
                    setListener.onSet(code);
                }
            });
            return;
        }
        boolean ok = false;
        try {
            ok = checker != null && checker.check(code);
        } catch (Throwable e) {
            org.telegram.messenger.FileLog.e(e);
        }
        if (ok) {
            failCount = 0;
            lockedUntil = 0;
            succeed(successAction);
        } else {
            failCount++;
            if (failCount >= FREE_ATTEMPTS) {
                // 5-urinishdan keyin: 30 s, keyin har xatoda yana 30 s qo'shiladi
                lockedUntil = SystemClock.elapsedRealtime() + 30000L * (failCount - FREE_ATTEMPTS + 1);
            }
            shakeError(AlfaCyrillic.ui(numeric ? "PIN kod noto'g'ri" : "Parol noto'g'ri"));
            updateLockState();
        }
    }

    private void succeed(Runnable after) {
        succeeded = true;
        if (dotsLayout != null) {
            for (View dot : dots) {
                GradientDrawable d = new GradientDrawable();
                d.setShape(GradientDrawable.OVAL);
                d.setColor(Theme.getColor(Theme.key_windowBackgroundWhiteGreenText));
                dot.setBackground(d);
            }
        }
        AndroidUtilities.runOnUIThread(() -> {
            try {
                dismiss();
            } catch (Throwable ignore) {
            }
            if (after != null) {
                after.run();
            }
        }, 180);
    }

    private void shakeError(String message) {
        try {
            BotWebViewVibrationEffect.APP_ERROR.vibrate();
        } catch (Throwable ignore) {
        }
        if (message != null) {
            subtitleView.setText(message);
            subtitleView.setTextColor(redColor);
        }
        View target = dotsLayout != null ? dotsLayout : passwordField;
        if (target != null) {
            AndroidUtilities.shakeViewSpring(target, 8);
        }
        clearInput();
    }

    private void clearInput() {
        digits.setLength(0);
        updateDots(false);
        if (passwordField != null) {
            passwordField.setText("");
        }
    }

    private void resetTexts() {
        titleView.setText(baseTitle);
        subtitleView.setText(baseSubtitle);
        subtitleView.setTextColor(grayColor);
    }

    private static boolean isLocked() {
        return lockedUntil > SystemClock.elapsedRealtime();
    }

    private void updateLockState() {
        AndroidUtilities.cancelRunOnUIThread(lockTicker);
        if (setupMode) {
            return;
        }
        long left = lockedUntil - SystemClock.elapsedRealtime();
        boolean locked = left > 0;
        if (keypad != null) {
            keypad.setAlpha(locked ? 0.35f : 1f);
        }
        if (passwordField != null) {
            passwordField.setEnabled(!locked);
        }
        if (locked) {
            int seconds = (int) Math.ceil(left / 1000.0);
            subtitleView.setText(AlfaCyrillic.uiFormat("Juda ko'p xato urinish. %d soniyadan keyin qayta urinib ko'ring", seconds));
            subtitleView.setTextColor(redColor);
            showingLockText = true;
            AndroidUtilities.runOnUIThread(lockTicker, 1000);
        } else if (showingLockText) {
            showingLockText = false;
            resetTexts();
        }
    }
}
