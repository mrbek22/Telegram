package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.io.File;

/**
 * AlfaGram — «Matnni ajratish»: rasmdagi matnni telefonning o'zida (ML Kit, Google Play xizmatlari) taniydi.
 * Faqat foydalanuvchi bosganda ishlaydi: fayl fon oqimida kichraytirib o'qiladi, tanish ML Kit'ning o'z oqimida —
 * ekran qotmaydi. Lotin yozuvi (o'zbek lotin, ingliz, turk va h.k.); kirill tanilmaydi.
 */
public final class AlfaTextScan {

    /** Tanish uchun rasmning katta tomoni (undan kattasi kichraytiriladi — xotira va tezlik uchun). */
    private static final int MAX_SIDE = 2048;

    private static Boolean playServices;

    private AlfaTextScan() {
    }

    /** Google Play xizmatlari bor telefonlardagina (ML Kit modeli ular orqali keladi). */
    public static boolean isAvailable() {
        if (playServices == null) {
            try {
                playServices = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(ApplicationLoader.applicationContext) == ConnectionResult.SUCCESS;
            } catch (Throwable t) {
                playServices = false;
            }
        }
        return playServices;
    }

    /**
     * @param path     rasm fayli (bo'lsa — to'liq sifatda o'qiladi)
     * @param fallback fayl yo'q bo'lsa ekrandagi rasm
     * @param onStart  tanish boshlanganda (masalan story'ni to'xtatish)
     * @param onClose  natija oynasi (yoki undan ochilgan tarjima) yopilganda
     */
    public static void scan(Activity activity, Theme.ResourcesProvider rp, int currentAccount, String path, Bitmap fallback, Runnable onStart, Runnable onClose) {
        if (activity == null) {
            return;
        }
        if (onStart != null) {
            onStart.run();
        }
        // Ekrandagi rasm nusxasi UI oqimida olinadi: fonda olinsa, ko'ruvchi yopilganda bitmap tozalanib qolishi mumkin
        final boolean hasFile = !TextUtils.isEmpty(path) && new File(path).exists();
        Bitmap fallbackCopy = null;
        // fayl bo'lsa ham nusxa olinadi: fayl o'qilmasa (HEIC, buzilgan) ekrandagi rasm ishlatiladi
        if (fallback != null && !fallback.isRecycled()) {
            try {
                fallbackCopy = fallback.copy(Bitmap.Config.ARGB_8888, false);
            } catch (Throwable t) {
                FileLog.e(t);
            }
        }
        final Bitmap fallbackFinal = fallbackCopy;
        Utilities.globalQueue.postRunnable(() -> {
            Bitmap bitmap = null;
            boolean own = false;
            try {
                if (hasFile) {
                    bitmap = decodeScaled(path);
                    own = bitmap != null;
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
            if (bitmap == null && fallbackFinal != null) {
                bitmap = fallbackFinal;
                own = true;
            } else if (fallbackFinal != null) {
                fallbackFinal.recycle();
            }
            final Bitmap input = bitmap;
            final boolean recycle = own;
            AndroidUtilities.runOnUIThread(() -> {
                if (input == null) {
                    showResult(activity, rp, currentAccount, null, false, onClose);
                    return;
                }
                recognize(activity, rp, currentAccount, input, recycle, onClose);
            });
        });
    }

    private static void recognize(Activity activity, Theme.ResourcesProvider rp, int currentAccount, Bitmap bitmap, boolean recycle, Runnable onClose) {
        final TextRecognizer recognizer;
        try {
            recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        } catch (Throwable t) {
            FileLog.e(t);
            showResult(activity, rp, currentAccount, null, true, onClose);
            return;
        }
        try {
            processImage(activity, rp, currentAccount, recognizer, bitmap, recycle, onClose);
        } catch (Throwable t) {
            // ba'zi qurilmalarda ML Kit Task qaytarish o'rniga darhol xato tashlaydi
            FileLog.e(t);
            try {
                recognizer.close();
            } catch (Throwable ignore) {
            }
            if (recycle && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
            showResult(activity, rp, currentAccount, null, true, onClose);
        }
    }

    private static void processImage(Activity activity, Theme.ResourcesProvider rp, int currentAccount, TextRecognizer recognizer, Bitmap bitmap, boolean recycle, Runnable onClose) {
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener(text -> {
                    showResult(activity, rp, currentAccount, text == null ? null : collect(text), false, onClose);
                })
                .addOnFailureListener(e -> {
                    FileLog.e(e);
                    // birinchi marta model hali yuklanmagan bo'lishi mumkin (Play xizmatlari yuklab oladi)
                    showResult(activity, rp, currentAccount, null, true, onClose);
                })
                .addOnCompleteListener(t -> {
                    try {
                        recognizer.close();
                    } catch (Throwable ignore) {
                    }
                    if (recycle && !bitmap.isRecycled()) {
                        bitmap.recycle();
                    }
                });
    }

    private static String collect(Text text) {
        StringBuilder sb = new StringBuilder();
        for (Text.TextBlock block : text.getTextBlocks()) {
            String s = block.getText();
            if (TextUtils.isEmpty(s)) continue;
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(s.trim());
        }
        return sb.toString().trim();
    }

    private static Bitmap decodeScaled(String path) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) {
            return null;
        }
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= MAX_SIDE) {
            sample *= 2;
        }
        o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap b = BitmapFactory.decodeFile(path, o);
        if (b == null) {
            return null;
        }
        int side = Math.max(b.getWidth(), b.getHeight());
        if (side > MAX_SIDE) {
            float k = MAX_SIDE / (float) side;
            Bitmap s = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true);
            if (s != b) {
                b.recycle();
            }
            b = s;
        }
        return b;
    }

    private static void showResult(Activity activity, Theme.ResourcesProvider rp, int currentAccount, String result, boolean failed, Runnable onClose) {
        if (activity == null || activity.isFinishing()) {
            if (onClose != null) onClose.run();
            return;
        }
        final boolean[] handedOff = new boolean[1];
        final boolean empty = TextUtils.isEmpty(result);
        BottomSheet sheet = new BottomSheet(activity, false, rp);
        sheet.fixNavigationBar(Theme.getColor(Theme.key_dialogBackground, rp));

        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), dp(16), dp(16), dp(12));

        TextView title = new TextView(activity);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        title.setText(AlfaCyrillic.ui("Rasmdagi matn"));
        layout.addView(title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 0, 4, 12));

        if (empty) {
            TextView info = new TextView(activity);
            info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            info.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, rp));
            info.setText(failed
                    ? AlfaCyrillic.ui("Matnni tanib bo'lmadi. Birinchi ishlatishda telefon kerakli modulni yuklab oladi — internet bilan bir daqiqadan keyin qayta urinib ko'ring.")
                    : AlfaCyrillic.ui("Bu rasmda matn topilmadi. Faqat lotin yozuvi taniladi (o'zbek lotin, ingliz va h.k.)."));
            layout.addView(info, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 4, 0, 4, 16));
        } else {
            ScrollView scroll = new ScrollView(activity);
            TextView text = new TextView(activity);
            text.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
            text.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
            text.setLinkTextColor(Theme.getColor(Theme.key_dialogTextLink, rp));
            text.setHighlightColor(Theme.getColor(Theme.key_chat_inTextSelectionHighlight, rp));
            text.setTextIsSelectable(true);
            text.setLineSpacing(dp(2), 1f);
            text.setText(result);
            scroll.addView(text, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
            int maxH = (int) (AndroidUtilities.displaySize.y * 0.5f);
            layout.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT) {{
                leftMargin = dp(4);
                rightMargin = dp(4);
                bottomMargin = dp(16);
            }});
            scroll.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                if (scroll.getHeight() > maxH) {
                    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) scroll.getLayoutParams();
                    if (lp.height != maxH) {
                        lp.height = maxH;
                        scroll.setLayoutParams(lp);
                    }
                }
            });

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);

            ButtonWithCounterView translate = new ButtonWithCounterView(activity, false, rp);
            translate.setRoundRadius(12);
            translate.setText(AlfaCyrillic.ui("Tarjima"), false);
            translate.setOnClickListener(v -> {
                handedOff[0] = true;
                sheet.dismiss();
                TranslateAlert2.showAlert(activity, null, currentAccount, "und", TranslateAlert2.getToLanguage(), result, null, false, null, onClose);
            });
            row.addView(translate, LayoutHelper.createLinear(0, 48, 1f, 0, 0, 10, 0));

            ButtonWithCounterView copy = new ButtonWithCounterView(activity, true, rp);
            copy.setRoundRadius(12);
            copy.setText(AlfaCyrillic.ui("Hammasini nusxalash"), false);
            copy.setOnClickListener(v -> {
                AndroidUtilities.addToClipboard(result);
                sheet.dismiss();
                if (AndroidUtilities.shouldShowClipboardToast()) {
                    BulletinFactory.global().createSimpleBulletin(R.raw.copy, AlfaCyrillic.ui("Matn nusxalandi")).show();
                }
            });
            row.addView(copy, LayoutHelper.createLinear(0, 48, 1.4f));
            layout.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
        }

        if (empty) {
            ButtonWithCounterView ok = new ButtonWithCounterView(activity, true, rp);
            ok.setRoundRadius(12);
            ok.setText(AlfaCyrillic.ui("Yopish"), false);
            ok.setOnClickListener(v -> sheet.dismiss());
            layout.addView(ok, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48));
        }

        sheet.setCustomView(layout);
        sheet.setOnDismissListener(d -> {
            if (!handedOff[0] && onClose != null) onClose.run();
        });
        try {
            sheet.show();
        } catch (Throwable t) {
            FileLog.e(t);
            if (onClose != null) onClose.run();
        }
    }
}
