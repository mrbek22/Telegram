package org.telegram.messenger;

import android.content.SharedPreferences;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * AlfaGram — akkauntlar tartibi (Sozlamalar → «Hisoblar»da bosib turib surish).
 * Kalit — foydalanuvchi ID'si (akkaunt raqami/slot o'zgarsa ham saqlanadi).
 * Tartibda yo'q akkauntlar (yangi qo'shilgan) oxirida, kirgan vaqti bo'yicha.
 */
public final class AlfaAccountOrder {

    private static final String KEY = "alfaAccountOrder";

    private AlfaAccountOrder() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("alfa_features", 0);
    }

    private static ArrayList<Long> load() {
        ArrayList<Long> ids = new ArrayList<>();
        String s = prefs().getString(KEY, "");
        if (TextUtils.isEmpty(s)) {
            return ids;
        }
        for (String part : s.split(",")) {
            try {
                long id = Long.parseLong(part.trim());
                if (id != 0 && !ids.contains(id)) {
                    ids.add(id);
                }
            } catch (NumberFormatException ignore) {
            }
        }
        return ids;
    }

    private static void save(List<Long> ids) {
        prefs().edit().putString(KEY, TextUtils.join(",", ids)).apply();
    }

    private static long userId(int account) {
        return UserConfig.getInstance(account).getClientUserId();
    }

    /** Akkaunt raqamlari uchun taqqoslagich: avval saqlangan tartib, keyin kirgan vaqti. */
    public static Comparator<Integer> comparator() {
        final ArrayList<Long> order = load();
        return (a1, a2) -> {
            int r1 = order.indexOf(userId(a1));
            int r2 = order.indexOf(userId(a2));
            if (r1 >= 0 && r2 >= 0) {
                return Integer.compare(r1, r2);
            }
            if (r1 >= 0) {
                return -1;
            }
            if (r2 >= 0) {
                return 1;
            }
            return Long.compare(UserConfig.getInstance(a1).loginTime, UserConfig.getInstance(a2).loginTime);
        };
    }

    public static void sort(List<Integer> accounts) {
        Collections.sort(accounts, comparator());
    }

    /**
     * Ko'rinib turgan akkauntlarning yangi ketma-ketligi. Ular umumiy tartibda egallagan joylarga
     * shu ketma-ketlikda qo'yiladi; ro'yxatda ko'rinmaganlar (joriy, maxfiy) o'z joyida qoladi.
     */
    public static void applyVisibleOrder(List<Integer> visibleAccounts) {
        if (visibleAccounts == null || visibleAccounts.size() < 2) {
            return;
        }
        ArrayList<Integer> all = new ArrayList<>();
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated()) {
                all.add(a);
            }
        }
        sort(all);
        int k = 0;
        for (int i = 0; i < all.size(); i++) {
            if (visibleAccounts.contains(all.get(i))) {
                if (k >= visibleAccounts.size()) {
                    return;
                }
                all.set(i, visibleAccounts.get(k++));
            }
        }
        ArrayList<Long> ids = new ArrayList<>();
        for (int a : all) {
            long id = userId(a);
            if (id != 0 && !ids.contains(id)) {
                ids.add(id);
            }
        }
        save(ids);
    }
}
