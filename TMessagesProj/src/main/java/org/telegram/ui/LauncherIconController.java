package org.telegram.ui;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;
import org.telegram.ui.Components.ForegroundDetector;

public class LauncherIconController {
    // AlfaGram: ikonka darhol emas, ilova fonga o'tganda almashtiriladi. Ishlab turgan oynaning
    // activity-alias'i o'chirilsa tizim vazifani yopadi (ilova «o'zi chiqib ketadi»), ba'zi launcherlar
    // (MIUI) esa eski ikonkani ekranda o'lik holda qoldiradi. Avval yangi alias yoqiladi, keyin eskilari o'chadi.
    private static final String PREF_PENDING = "alfa_pending_launcher_icon";
    private static final long APPLY_DELAY_MS = 1500;
    private static boolean listenerAdded;
    private static final Runnable applyPendingRunnable = LauncherIconController::applyPendingIfBackground;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("alfa_launcher_icon", Context.MODE_PRIVATE);
    }

    public static void tryFixLauncherIconIfNeeded() {
        ensureListener();
        for (LauncherIcon icon : LauncherIcon.values()) {
            if (isEnabled(icon)) {
                return;
            }
        }

        applyIcon(LauncherIcon.DEFAULT);
    }

    private static void ensureListener() {
        if (listenerAdded) {
            return;
        }
        ForegroundDetector detector = ForegroundDetector.getInstance();
        if (detector == null) {
            return;
        }
        listenerAdded = true;
        detector.addListener(new ForegroundDetector.Listener() {
            @Override
            public void onBecameForeground() {
                AndroidUtilities.cancelRunOnUIThread(applyPendingRunnable);
            }

            @Override
            public void onBecameBackground() {
                if (getPendingIcon() != null) {
                    AndroidUtilities.cancelRunOnUIThread(applyPendingRunnable);
                    AndroidUtilities.runOnUIThread(applyPendingRunnable, APPLY_DELAY_MS);
                }
            }
        });
    }

    public static boolean isEnabled(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        int i = ctx.getPackageManager().getComponentEnabledSetting(icon.getComponentName(ctx));
        return i == PackageManager.COMPONENT_ENABLED_STATE_ENABLED || i == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && icon == LauncherIcon.DEFAULT;
    }

    /** Tanlangan ikonka: kutilayotgan (hali qo'llanmagan) bo'lsa o'sha, aks holda yoqilgani. */
    public static boolean isSelected(LauncherIcon icon) {
        LauncherIcon pending = getPendingIcon();
        return pending != null ? pending == icon : isEnabled(icon);
    }

    /** Ikonka tanlangan, lekin ilovadan chiqilgandagina qo'llanadi. */
    public static boolean isPending(LauncherIcon icon) {
        return icon != null && getPendingIcon() == icon;
    }

    public static LauncherIcon getPendingIcon() {
        String key = prefs().getString(PREF_PENDING, null);
        if (key == null) {
            return null;
        }
        for (LauncherIcon icon : LauncherIcon.values()) {
            if (icon.key.equals(key)) {
                return icon;
            }
        }
        return null;
    }

    public static void setIcon(LauncherIcon icon) {
        ensureListener();
        AndroidUtilities.cancelRunOnUIThread(applyPendingRunnable);
        if (isEnabled(icon)) {
            prefs().edit().remove(PREF_PENDING).apply();
            return;
        }
        prefs().edit().putString(PREF_PENDING, icon.key).apply();
        ForegroundDetector detector = ForegroundDetector.getInstance();
        if (detector != null && detector.isBackground()) {
            AndroidUtilities.runOnUIThread(applyPendingRunnable, APPLY_DELAY_MS);
        }
    }

    private static void applyPendingIfBackground() {
        ForegroundDetector detector = ForegroundDetector.getInstance();
        if (detector != null && !detector.isBackground()) {
            return;
        }
        LauncherIcon pending = getPendingIcon();
        if (pending == null) {
            return;
        }
        try {
            applyIcon(pending);
            prefs().edit().remove(PREF_PENDING).apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static void applyIcon(LauncherIcon icon) {
        Context ctx = ApplicationLoader.applicationContext;
        PackageManager pm = ctx.getPackageManager();
        // Avval yangisi yoqiladi — bir lahza ham launcher'da ikonkasiz qolmaslik uchun
        pm.setComponentEnabledSetting(icon.getComponentName(ctx), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);
        for (LauncherIcon i : LauncherIcon.values()) {
            if (i == icon || !isEnabled(i)) {
                continue;
            }
            pm.setComponentEnabledSetting(i.getComponentName(ctx), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        }
    }

    public enum LauncherIcon {
        // AlfaGram: o'z ikonkalari, hammasi bepul (alias nomlari o'zgarmaydi — manifest bilan bog'liq)
        DEFAULT("DefaultIcon", R.mipmap.alfa_icon_bg, R.mipmap.alfa_icon_fg, R.string.AlfaIconDefault),
        VINTAGE("VintageIcon", R.mipmap.alfa_icon_white_bg, R.mipmap.alfa_icon_white_fg, R.string.AlfaIconWhite),
        AQUA("AquaIcon", R.mipmap.alfa_icon_black_bg, R.mipmap.alfa_icon_black_fg, R.string.AlfaIconBlack),
        PREMIUM("PremiumIcon", R.mipmap.alfa_icon_gold_bg, R.mipmap.alfa_icon_gold_fg, R.string.AlfaIconGold),
        TURBO("TurboIcon", R.mipmap.alfa_icon_purple_bg, R.mipmap.alfa_icon_purple_fg, R.string.AlfaIconPurple),
        NOX("NoxIcon", R.mipmap.alfa_icon_neon_bg, R.mipmap.alfa_icon_neon_fg, R.string.AlfaIconNeon);

        public final String key;
        public final int background;
        public final int foreground;
        public final int title;
        public final boolean premium;

        private ComponentName componentName;

        public ComponentName getComponentName(Context ctx) {
            if (componentName == null) {
                componentName = new ComponentName(ctx.getPackageName(), "org.telegram.messenger." + key);
            }
            return componentName;
        }

        LauncherIcon(String key, int background, int foreground, int title) {
            this(key, background, foreground, title, false);
        }

        LauncherIcon(String key, int background, int foreground, int title, boolean premium) {
            this.key = key;
            this.background = background;
            this.foreground = foreground;
            this.title = title;
            this.premium = premium;
        }
    }
}
