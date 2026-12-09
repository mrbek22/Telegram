package org.telegram.ui;

import android.content.Context;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.AlfaHiddenChats;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;

/** AlfaGram — yashirin chatlar kodi: o'rnatish (4 raqamli PIN yoki parol), so'rash, ko'rsatish / yashirish. */
public class AlfaHiddenChatsUi {

    private static EditTextBoldCursor field(Context context, boolean numeric, String hint) {
        EditTextBoldCursor field = new EditTextBoldCursor(context);
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        field.setGravity(Gravity.CENTER);
        field.setHint(hint);
        field.setSingleLine(true);
        field.setInputType(numeric
                ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        field.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        field.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        field.setLineColors(Theme.getColor(Theme.key_windowBackgroundWhiteInputField), Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated), Theme.getColor(Theme.key_text_RedRegular));
        return field;
    }

    /** AlfaGram: darvozadan o'tgach qayta ochiladigan yangi fragment (o'sha argumentlar bilan). */
    public interface Reopen {
        BaseFragment create();
    }

    /**
     * AlfaGram: qulflangan (barmoq izi / PIN) yoki yashirin (kod) chat ochilmoqda — kerak bo'lsa so'rov chiqaradi
     * va true qaytaradi: chaqiruvchi onFragmentCreate'da false qaytarsin. Muvaffaqiyatda reopen'dagi yangi fragment ochiladi.
     */
    public static boolean gateOpen(int account, long dialogId, Reopen reopen) {
        if (dialogId == 0 || reopen == null) {
            return false;
        }
        try {
            if (org.telegram.messenger.AlfaChatLock.needsUnlock(account, dialogId)) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (LaunchActivity.instance == null) {
                        return;
                    }
                    org.telegram.messenger.AlfaChatLock.authenticate(LaunchActivity.instance, AlfaCyrillic.ui("Qulflangan chatni ochish"), () -> {
                        org.telegram.messenger.AlfaChatLock.markUnlocked(account, dialogId);
                        presentReopen(reopen);
                    });
                });
                return true;
            }
            if (AlfaHiddenChats.needsCode(account, dialogId)) {
                AndroidUtilities.runOnUIThread(() -> {
                    BaseFragment last = LaunchActivity.getLastFragment();
                    if (last == null) {
                        return;
                    }
                    askCode(last, AlfaCyrillic.ui("Yashirin chatni ochish"), () -> {
                        AlfaHiddenChats.markOpened(account, dialogId);
                        presentReopen(reopen);
                    });
                });
                return true;
            }
        } catch (Throwable e) {
            org.telegram.messenger.FileLog.e(e);
        }
        return false;
    }

    private static final String RELOCK_COVER_TAG = "alfaRelockCover";

    /**
     * AlfaGram: onResume'da — ilova fonga o'tib qaytgach:
     * qulflangan chat bo'lsa ekran yopqich bilan bekitiladi va barmoq izi / PIN so'raladi (bekor qilinsa ekran yopiladi);
     * yashirin chat (yashirin rejim yopilgan) bo'lsa ekran shunchaki yopiladi. true — ekran bekitildi / yopilmoqda.
     */
    public static boolean relockOnResume(BaseFragment fragment, int account, long dialogId) {
        try {
            if (fragment == null || dialogId == 0 || fragment.isInPreviewMode()) {
                return false;
            }
            if (AlfaHiddenChats.needsCode(account, dialogId)) {
                AndroidUtilities.runOnUIThread(() -> closeFragment(fragment));
                return true;
            }
            if (!org.telegram.messenger.AlfaChatLock.needsUnlock(account, dialogId)) {
                return false;
            }
            android.view.View root = fragment.getFragmentView();
            android.app.Activity activity = fragment.getParentActivity();
            if (!(root instanceof android.view.ViewGroup) || !(activity instanceof androidx.fragment.app.FragmentActivity)) {
                AndroidUtilities.runOnUIThread(() -> closeFragment(fragment));
                return true;
            }
            android.view.ViewGroup group = (android.view.ViewGroup) root;
            if (group.findViewWithTag(RELOCK_COVER_TAG) != null) {
                // so'rov allaqachon ochiq
                return true;
            }
            FrameLayout cover = new FrameLayout(activity);
            cover.setTag(RELOCK_COVER_TAG);
            cover.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            cover.setClickable(true);
            android.widget.TextView lock = new android.widget.TextView(activity);
            lock.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            lock.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            lock.setGravity(Gravity.CENTER);
            lock.setText("🔒\n\n" + AlfaCyrillic.ui("Qulflangan chatni ochish"));
            cover.addView(lock, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));
            group.addView(cover, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
            org.telegram.messenger.AlfaChatLock.authenticate((androidx.fragment.app.FragmentActivity) activity, AlfaCyrillic.ui("Qulflangan chatni ochish"), () -> {
                org.telegram.messenger.AlfaChatLock.markUnlocked(account, dialogId);
                AndroidUtilities.removeFromParent(cover);
            }, () -> {
                AndroidUtilities.removeFromParent(cover);
                closeFragment(fragment);
            });
            return true;
        } catch (Throwable e) {
            org.telegram.messenger.FileLog.e(e);
            return false;
        }
    }

    private static void closeFragment(BaseFragment fragment) {
        try {
            if (fragment.isFinished) {
                return;
            }
            if (LaunchActivity.getLastFragment() == fragment) {
                fragment.finishFragment();
            } else {
                fragment.removeSelfFromStack();
            }
        } catch (Throwable e) {
            org.telegram.messenger.FileLog.e(e);
        }
    }

    private static void presentReopen(Reopen reopen) {
        try {
            BaseFragment last = LaunchActivity.getLastFragment();
            BaseFragment f = reopen.create();
            if (last != null && f != null) {
                last.presentFragment(f);
            }
        } catch (Throwable e) {
            org.telegram.messenger.FileLog.e(e);
        }
    }

    /** Kodni so'raydi; to'g'ri bo'lsa onSuccess. */
    public static void askCode(BaseFragment fragment, String title, Runnable onSuccess) {
        Context context = fragment == null ? null : fragment.getParentActivity();
        if (context == null) {
            return;
        }
        boolean numeric = AlfaHiddenChats.isNumericCode();
        EditTextBoldCursor field = field(context, numeric, numeric ? "••••" : AlfaCyrillic.ui("Parol"));
        FrameLayout container = new FrameLayout(context);
        container.addView(field, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 40, Gravity.TOP, 24, 6, 24, 0));
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(title)
                .setMessage(AlfaCyrillic.ui(numeric ? "4 raqamli PIN kodni kiriting" : "Parolni kiriting"))
                .setView(container)
                .setPositiveButton(AlfaCyrillic.ui("Ochish"), (d, w) -> {
                    String code = field.getText() == null ? "" : field.getText().toString();
                    if (AlfaHiddenChats.checkCode(code)) {
                        onSuccess.run();
                    } else {
                        BulletinFactory.of(fragment).createErrorBulletin(AlfaCyrillic.ui("Kod noto'g'ri")).show();
                    }
                })
                .setNegativeButton(AlfaCyrillic.ui("Bekor qilish"), null)
                .create();
        fragment.showDialog(dialog);
        field.requestFocus();
        AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(field), 200);
    }

    /** Qulf turi → kod ikki marta. */
    public static void setup(BaseFragment fragment, Runnable onDone) {
        Context context = fragment == null ? null : fragment.getParentActivity();
        if (context == null) {
            return;
        }
        new AlertDialog.Builder(context)
                .setTopView(org.telegram.ui.Components.AlfaAnim.dialogTop(context, "\uD83D\uDD10"))
                .setTitle(AlfaCyrillic.ui("Qulf turi"))
                .setItems(new CharSequence[]{AlfaCyrillic.ui("4 raqamli PIN"), AlfaCyrillic.ui("Harfli-raqamli parol")}, (d, which) -> enterNewCode(fragment, which == 0, onDone))
                .setNegativeButton(AlfaCyrillic.ui("Bekor qilish"), null)
                .show();
    }

    private static void enterNewCode(BaseFragment fragment, boolean numeric, Runnable onDone) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        EditTextBoldCursor first = field(context, numeric, AlfaCyrillic.ui("Yangi kod"));
        EditTextBoldCursor second = field(context, numeric, AlfaCyrillic.ui("Qaytadan"));
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(first, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 24, 6, 24, 0));
        column.addView(second, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 24, 10, 24, 0));
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(AlfaCyrillic.ui(numeric ? "4 raqamli PIN" : "Harfli-raqamli parol"))
                .setMessage(AlfaCyrillic.ui("Kodni ikki marta kiriting. Uni unutmang: tiklab bo'lmaydi."))
                .setView(column)
                .setPositiveButton(AlfaCyrillic.ui("Saqlash"), (d, w) -> {
                    String a = first.getText() == null ? "" : first.getText().toString();
                    String b = second.getText() == null ? "" : second.getText().toString();
                    String problem = null;
                    if (!a.equals(b)) {
                        problem = "Kodlar bir xil emas";
                    } else if (numeric && (a.length() != 4 || !a.matches("[0-9]{4}"))) {
                        problem = "PIN aynan 4 ta raqam bo'lishi kerak";
                    } else if (!numeric && a.length() < 4) {
                        problem = "Parol kamida 4 belgidan iborat bo'lsin";
                    }
                    if (problem != null) {
                        BulletinFactory.of(fragment).createErrorBulletin(AlfaCyrillic.ui(problem)).show();
                        return;
                    }
                    AlfaHiddenChats.setCode(a, numeric);
                    BulletinFactory.of(fragment).createSimpleBulletin(R.raw.passcode_lock_close, AlfaCyrillic.ui("Yashirin chatlar kodi saqlandi. Chatni bosib turing → «Chatni yashirish»")).show();
                    if (onDone != null) {
                        onDone.run();
                    }
                })
                .setNegativeButton(AlfaCyrillic.ui("Bekor qilish"), null)
                .create();
        fragment.showDialog(dialog);
        first.requestFocus();
        AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(first), 200);
    }

    /** Sozlamalardan: yoqish, yoki (kod bilan) kodni o'zgartirish / o'chirish. */
    public static void manage(BaseFragment fragment, Runnable onDone) {
        if (!AlfaHiddenChats.isEnabled()) {
            setup(fragment, onDone);
            return;
        }
        askCode(fragment, AlfaCyrillic.ui("Yashirin chatlar"), () -> {
            Context context = fragment.getParentActivity();
            if (context == null) {
                return;
            }
            new AlertDialog.Builder(context)
                    .setTitle(AlfaCyrillic.ui("Yashirin chatlar"))
                    .setItems(new CharSequence[]{AlfaCyrillic.ui("Kodni o'zgartirish"), AlfaCyrillic.ui("O'chirish (hamma chat ko'rinadi)")}, (d, which) -> {
                        if (which == 0) {
                            setup(fragment, onDone);
                        } else {
                            AlfaHiddenChats.disable();
                            if (onDone != null) {
                                onDone.run();
                            }
                        }
                    })
                    .setNegativeButton(AlfaCyrillic.ui("Bekor qilish"), null)
                    .show();
        });
    }

    /** Chatlar sarlavhasini bosib turish: yashirin chatlar rejimiga kiradi (kod bilan) yoki chiqadi. */
    public static void toggleReveal(BaseFragment fragment) {
        if (!AlfaHiddenChats.isEnabled()) {
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, AlfaCyrillic.ui("Yashirin chatlar yoqilmagan: chatni bosib turing → «Chatni yashirish»")).show();
            return;
        }
        toggleRevealByTap(fragment);
    }

    /**
     * «AlfaGram» sarlavhasini bosish: yashirin rejimda bo'lsa oddiy ro'yxatga qaytadi,
     * aks holda kod so'rab faqat yashirin chatlar ro'yxatini ochadi. Kod qo'yilmagan bo'lsa hech narsa qilmaydi.
     */
    public static void toggleRevealByTap(BaseFragment fragment) {
        if (!AlfaHiddenChats.isEnabled()) {
            return;
        }
        if (AlfaHiddenChats.isRevealed()) {
            AlfaHiddenChats.setRevealed(false);
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.passcode_lock_close, AlfaCyrillic.ui("Yashirin chatlar yopildi")).show();
            return;
        }
        askCode(fragment, AlfaCyrillic.ui("Yashirin chatlar"), () -> {
            AlfaHiddenChats.setRevealed(true);
            BulletinFactory.of(fragment).createSimpleBulletin(R.raw.info, AlfaCyrillic.ui("Yashirin chatlar. Orqaga qaytish uchun sarlavhani bosing")).show();
        });
    }

    /** Tanlash rejimidagi ⋮ menyusidan: bir nechta chatni birdan yashirish / chiqarish. */
    public static void hideManyFromList(BaseFragment fragment, int account, java.util.List<Long> dialogIds, boolean hide) {
        if (fragment == null || fragment.getParentActivity() == null || dialogIds == null || dialogIds.isEmpty()) {
            return;
        }
        Runnable apply = () -> {
            for (Long did : dialogIds) {
                AlfaHiddenChats.setHidden(account, did, hide);
            }
            String text = hide
                    ? (dialogIds.size() == 1 ? "Chat yashirildi. Ko'rish uchun «AlfaGram» yozuvini bosing" : "Chatlar yashirildi. Ko'rish uchun «AlfaGram» yozuvini bosing")
                    : (dialogIds.size() == 1 ? "Chat yashirishdan chiqarildi" : "Chatlar yashirishdan chiqarildi");
            BulletinFactory.of(fragment).createSimpleBulletin(hide ? R.raw.passcode_lock_close : R.raw.info, AlfaCyrillic.ui(text)).show();
        };
        if (!AlfaHiddenChats.isEnabled()) {
            setup(fragment, apply);
        } else {
            apply.run();
        }
    }

    /** Chatlar ro'yxatidagi menyudan: chatni yashirish / yashirishdan chiqarish. Kod bo'lmasa avval kod qo'ydiradi. */
    public static void hideFromList(BaseFragment fragment, int account, long dialogId, boolean hide) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        Runnable apply = () -> {
            AlfaHiddenChats.setHidden(account, dialogId, hide);
            BulletinFactory.of(fragment).createSimpleBulletin(hide ? R.raw.passcode_lock_close : R.raw.info, AlfaCyrillic.ui(hide
                    ? "Chat yashirildi. Ko'rish uchun «AlfaGram» yozuvini bosing"
                    : "Chat yashirishdan chiqarildi")).show();
        };
        if (!AlfaHiddenChats.isEnabled()) {
            setup(fragment, apply);
        } else {
            apply.run();
        }
    }
}
