package org.telegram.messenger;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * AlfaGram — yangilanish banneri.
 * Asosiy ekran ochilganda config'ni oladi va yangi versiya bo'lsa
 * pastdan chiqadigan panel ko'rsatadi ("Yangilash" / "Keyinroq").
 */
public class AlfaUpdate {

    private static boolean fetchStarted;
    private static boolean bannerShown;
    private static boolean promoShown;
    // AlfaGram: ochiq yangilanish paneli (majburiy rejimda qayta ko'rsatish uchun)
    private static BottomSheet updateSheet;

    public static void onMainScreen(BaseFragment fragment) {
        if (fragment == null) {
            return;
        }
        if (!fetchStarted) {
            fetchStarted = true;
            AlfaConfig.loadCached();
            maybeShow(fragment);
            AlfaConfig.fetch(() -> maybeShow(fragment));
        } else {
            maybeShow(fragment);
        }
    }

    private static void maybeShow(BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            return;
        }
        // AlfaGram: majburiy yangilanishda panel har qaytishda (onResume) yana chiqadi
        boolean forceAgain = AlfaConfig.forceUpdate && (updateSheet == null || !updateSheet.isShowing());
        if ((!bannerShown || forceAgain) && AlfaConfig.hasUpdate()) {
            bannerShown = true;
            showSheet(activity);
            return;
        }
        if (!promoShown && hasPromo()) {
            promoShown = true;
            showPromoSheet(activity);
        }
    }

    /**
     * Google Play qoidasi: Play'dagi ilova o'zini faqat Play orqali yangilaydi.
     * Shuning uchun APK yuklab o'rnatmaymiz — ilovaning Play sahifasini ochamiz.
     */
    private static void openStorePage(final Context context) {
        if (context == null) {
            return;
        }
        String pkg = context.getPackageName();
        try {
            android.content.Intent market = new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("market://details?id=" + pkg));
            market.setPackage("com.android.vending");
            if (!(context instanceof Activity)) {
                market.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(market);
        } catch (Throwable t) {
            try {
                Browser.openUrl(context, "https://play.google.com/store/apps/details?id=" + pkg);
            } catch (Throwable ignore) {
            }
        }
    }

    private static boolean hasPromo() {
        // Faqat e'lon (announcement) bo'lsa pastdan chiqadi. Oddiy tugmalar
        // startupda popup bo'lmaydi — ular Sozlamalar ichida ko'rsatiladi.
        return AlfaConfig.announcementEnabled
                && AlfaConfig.announcementText != null && AlfaConfig.announcementText.length() > 0;
    }

    private static void showPromoSheet(Context context) {
        try {
            final BottomSheet[] ref = new BottomSheet[1];
            LinearLayout ll = new LinearLayout(context);
            ll.setOrientation(LinearLayout.VERTICAL);
            ll.setPadding(AndroidUtilities.dp(22), AndroidUtilities.dp(12), AndroidUtilities.dp(22), AndroidUtilities.dp(16));

            TextView title = new TextView(context);
            title.setText("AlfaGram");
            title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            title.setTypeface(AndroidUtilities.bold());
            ll.addView(title);

            if (AlfaConfig.announcementEnabled && AlfaConfig.announcementText != null && AlfaConfig.announcementText.length() > 0) {
                TextView ann = new TextView(context);
                ann.setText(AlfaConfig.announcementText);
                ann.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
                ann.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                ann.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(6));
                ll.addView(ann);
                if (AlfaConfig.announcementUrl != null && AlfaConfig.announcementUrl.length() > 0) {
                    ll.addView(makeButton(context, AlfaCyrillic.ui("Ochish"),AlfaConfig.announcementUrl, ref));
                }
            }

            for (int i = 0; i < AlfaConfig.buttons.size(); i++) {
                String[] b = AlfaConfig.buttons.get(i);
                if (b != null && b.length >= 2 && b[0] != null && b[0].length() > 0 && b[1] != null && b[1].length() > 0) {
                    ll.addView(makeButton(context, b[0], b[1], ref));
                }
            }

            BottomSheet sheet = new BottomSheet.Builder(context, false).setCustomView(ll).create();
            ref[0] = sheet;
            sheet.show();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static TextView makeButton(Context context, String text, final String url, final BottomSheet[] ref) {
        TextView btn = new TextView(context);
        btn.setText(text);
        btn.setGravity(Gravity.CENTER);
        btn.setTextColor(Color.WHITE);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        btn.setTypeface(AndroidUtilities.bold());
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{AlfaFeatures.BRAND_START, AlfaFeatures.BRAND_END});
        bg.setCornerRadius(AndroidUtilities.dp(12));
        btn.setBackground(bg);
        btn.setOnClickListener(v -> {
            try {
                Browser.openUrl(context, url);
            } catch (Exception ignore) {
            }
            if (ref[0] != null) {
                ref[0].dismiss();
            }
        });
        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48);
        lp.topMargin = AndroidUtilities.dp(8);
        btn.setLayoutParams(lp);
        return btn;
    }

    private static void showSheet(Context context) {
        try {
            final BottomSheet[] ref = new BottomSheet[1];

            LinearLayout ll = new LinearLayout(context);
            ll.setOrientation(LinearLayout.VERTICAL);
            ll.setPadding(AndroidUtilities.dp(22), AndroidUtilities.dp(12), AndroidUtilities.dp(22), AndroidUtilities.dp(16));

            TextView title = new TextView(context);
            String vn = AlfaConfig.latestVersionName != null && AlfaConfig.latestVersionName.length() > 0
                    ? " " + AlfaConfig.latestVersionName : "";
            title.setText(AlfaCyrillic.ui("🚀 Yangi versiya") + vn);
            title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            title.setTypeface(AndroidUtilities.bold());
            ll.addView(title);

            TextView msg = new TextView(context);
            msg.setText(AlfaConfig.updateMessage);
            msg.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
            msg.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            msg.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(18));
            ll.addView(msg);

            TextView update = new TextView(context);
            update.setText(AlfaCyrillic.ui("Yangilash"));
            update.setGravity(Gravity.CENTER);
            update.setTextColor(Color.WHITE);
            update.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            update.setTypeface(AndroidUtilities.bold());
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{AlfaFeatures.BRAND_START, AlfaFeatures.BRAND_END});
            bg.setCornerRadius(AndroidUtilities.dp(12));
            update.setBackground(bg);
            update.setOnClickListener(v -> {
                // AlfaGram: majburiy yangilanishda panel yopilmaydi — Play'dan qaytsa ham ilova ishlatilmaydi
                if (ref[0] != null && !AlfaConfig.forceUpdate) {
                    ref[0].dismiss();
                }
                openStorePage(context);
            });
            ll.addView(update, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 50));

            if (!AlfaConfig.forceUpdate) {
                TextView later = new TextView(context);
                later.setText(AlfaCyrillic.ui("Keyinroq"));
                later.setGravity(Gravity.CENTER);
                later.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
                later.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                later.setPadding(0, AndroidUtilities.dp(14), 0, AndroidUtilities.dp(4));
                later.setOnClickListener(v -> {
                    if (ref[0] != null) {
                        ref[0].dismiss();
                    }
                });
                ll.addView(later);
            }

            BottomSheet sheet = new BottomSheet.Builder(context, false)
                    .setCustomView(ll)
                    .create();
            ref[0] = sheet;
            if (AlfaConfig.forceUpdate) {
                sheet.setCanDismissWithSwipe(false);
                sheet.setCancelable(false);
            }
            updateSheet = sheet;
            sheet.show();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }
}
