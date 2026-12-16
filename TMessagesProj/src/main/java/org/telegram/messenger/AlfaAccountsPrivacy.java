package org.telegram.messenger;

import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/**
 * AlfaGram — maxfiy va vaqtincha to'xtatilgan akkauntlar (iOS bilan bir xil).
 * Maxfiy: Sozlamalardagi «Hisoblar» va almashtirishda ko'rinmaydi, bildirishnomasi chiqmaydi;
 * unga faqat AlfaGram → «Maxfiy akkauntlar» orqali kiriladi.
 * To'xtatilgan: qayta yoqilmaguncha bildirishnoma umuman kelmaydi.
 * Kalit — akkauntning foydalanuvchi ID'si (akkaunt raqami o'zgarsa ham saqlanadi).
 */
public final class AlfaAccountsPrivacy {

    private static final String HIDDEN = "alfaHiddenAccounts";
    private static final String PAUSED = "alfaPausedAccounts";

    private AlfaAccountsPrivacy() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("alfa_features", 0);
    }

    private static String id(int account) {
        return String.valueOf(UserConfig.getInstance(account).getClientUserId());
    }

    private static boolean contains(String key, int account) {
        Set<String> set = prefs().getStringSet(key, null);
        return set != null && set.contains(id(account));
    }

    private static void set(String key, int account, boolean value) {
        HashSet<String> set = new HashSet<>(prefs().getStringSet(key, new HashSet<>()));
        if (value) {
            set.add(id(account));
        } else {
            set.remove(id(account));
        }
        prefs().edit().putStringSet(key, set).apply();
    }

    public static boolean isHidden(int account) {
        return contains(HIDDEN, account);
    }

    public static void setHidden(int account, boolean hidden) {
        set(HIDDEN, account, hidden);
    }

    public static boolean isPaused(int account) {
        return contains(PAUSED, account);
    }

    public static void setPaused(int account, boolean paused) {
        set(PAUSED, account, paused);
    }

    /** Bildirishnomasi chiqmaydigan akkaunt (maxfiy yoki to'xtatilgan). */
    public static boolean isSilenced(int account) {
        return isHidden(account) || isPaused(account);
    }

    // ── Akkaunt sozlamalari (Akkauntlarni boshqarish → ⚙): o'z nomi, asosiy akkaunt, mavzu ──

    /** Foydalanuvchi bergan nom (faqat shu telefonda ko'rinadi) yoki null. */
    public static String alias(int account) {
        String v = prefs().getString("alfaAccAlias_" + id(account), null);
        return v == null || v.trim().isEmpty() ? null : v;
    }

    public static void setAlias(int account, String alias) {
        if (alias == null || alias.trim().isEmpty()) {
            prefs().edit().remove("alfaAccAlias_" + id(account)).apply();
        } else {
            prefs().edit().putString("alfaAccAlias_" + id(account), alias.trim()).apply();
        }
    }

    /** Ilova ochilganda ochiladigan akkaunt. */
    public static boolean isPrimary(int account) {
        return id(account).equals(prefs().getString("alfaPrimaryAccount", null));
    }

    public static void setPrimary(int account, boolean primary) {
        if (primary) {
            prefs().edit().putString("alfaPrimaryAccount", id(account)).apply();
        } else if (isPrimary(account)) {
            prefs().edit().remove("alfaPrimaryAccount").apply();
        }
    }

    /** Asosiy akkaunt raqami (kirilgan bo'lsa) yoki -1. */
    public static int primaryAccount() {
        String want = prefs().getString("alfaPrimaryAccount", null);
        if (want == null) {
            return -1;
        }
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            UserConfig cfg = UserConfig.getInstance(a);
            if (cfg.isClientActivated() && want.equals(String.valueOf(cfg.getClientUserId()))) {
                // AlfaGram: maxfiy akkaunt ilova ochilganda o'zi ochilib qolmasin
                return isHidden(a) ? -1 : a;
            }
        }
        return -1;
    }

    /** Akkauntga biriktirilgan mavzu nomi (Theme.ThemeInfo.getKey()) yoki null — umumiy mavzu. */
    public static String theme(int account) {
        return prefs().getString("alfaAccTheme_" + id(account), null);
    }

    public static void setTheme(int account, String themeKey) {
        if (themeKey == null) {
            prefs().edit().remove("alfaAccTheme_" + id(account)).apply();
        } else {
            prefs().edit().putString("alfaAccTheme_" + id(account), themeKey).apply();
        }
    }

    /** Akkauntga o'tilganda uning mavzusini qo'llaydi (biriktirilgan bo'lsa). */
    public static void applyThemeFor(int account) {
        try {
            String key = theme(account);
            if (key == null) {
                return;
            }
            org.telegram.ui.ActionBar.Theme.ThemeInfo t = org.telegram.ui.ActionBar.Theme.getTheme(key);
            if (t == null || t == org.telegram.ui.ActionBar.Theme.getActiveTheme()) {
                return;
            }
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.needSetDayNightTheme, t, false, null, -1);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }
}
