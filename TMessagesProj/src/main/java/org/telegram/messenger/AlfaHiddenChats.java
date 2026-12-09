package org.telegram.messenger;

import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Set;

/**
 * AlfaGram — yashirin chatlar (iOS bilan bir xil): ro'yxatlardan (va uzatish oynasidan) yo'qoladi, ovozsiz bo'ladi.
 * O'z kodi (4 raqamli PIN yoki parol) kiritilgach ko'rinadi — ilova fonga o'tguncha.
 */
public class AlfaHiddenChats {

    private static final String PREFS = "alfa_hidden_chats";
    private static final String KEY_LIST = "list";
    private static final String KEY_CODE = "code";
    private static final String KEY_NUMERIC = "numeric";

    private static volatile Set<String> cache;
    private static volatile boolean revealed;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, 0);
    }

    private static String key(int account, long dialogId) {
        return UserConfig.getInstance(account).getClientUserId() + "_" + dialogId;
    }

    private static String hash(String code) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(("alfagram.hidden." + code).getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (byte x : digest) {
                b.append(String.format("%02x", x));
            }
            return b.toString();
        } catch (Throwable e) {
            return code;
        }
    }

    // ── kod ──

    public static boolean isEnabled() {
        return prefs().getString(KEY_CODE, null) != null;
    }

    public static boolean isNumericCode() {
        return prefs().getBoolean(KEY_NUMERIC, true);
    }

    public static void setCode(String code, boolean numeric) {
        prefs().edit().putString(KEY_CODE, hash(code)).putBoolean(KEY_NUMERIC, numeric).apply();
        notifyChanged();
    }

    public static boolean checkCode(String code) {
        String stored = prefs().getString(KEY_CODE, null);
        return stored != null && stored.equals(hash(code));
    }

    /** O'chirish: kod o'chadi, hamma chat yana ko'rinadi. */
    public static void disable() {
        prefs().edit().remove(KEY_CODE).remove(KEY_NUMERIC).remove(KEY_LIST).apply();
        cache = new HashSet<>();
        revealed = false;
        recountUnread();
        notifyChanged();
    }

    // ── ko'rsatilgan holat (faqat shu sessiya) ──

    public static boolean isRevealed() {
        return revealed;
    }

    public static void setRevealed(boolean value) {
        if (!value) {
            openedOnce.clear();
        }
        if (revealed != value) {
            revealed = value;
            notifyChanged();
        }
    }

    /** Kod bilan ochilgan yashirin chatlar (yashirin rejim yoqilmasdan) — ilova fonga o'tguncha. */
    private static final Set<String> openedOnce = java.util.Collections.synchronizedSet(new HashSet<>());

    /** Yashirin chat yashirin rejimdan tashqaridan (kontakt, havola, profil) ochilmoqda — kod so'ralsin. */
    public static boolean needsCode(int account, long dialogId) {
        return dialogId != 0 && isEnabled() && isHiddenNow(account, dialogId) && !openedOnce.contains(key(account, dialogId));
    }

    public static void markOpened(int account, long dialogId) {
        openedOnce.add(key(account, dialogId));
    }

    /** «Ko'p yozishganlar» (top peers) — yashirin chatlarsiz. */
    public static java.util.ArrayList<org.telegram.tgnet.TLRPC.TL_topPeer> visibleHints(int account) {
        java.util.ArrayList<org.telegram.tgnet.TLRPC.TL_topPeer> all = MediaDataController.getInstance(account).hints;
        if (revealed || list().isEmpty()) {
            return all;
        }
        java.util.ArrayList<org.telegram.tgnet.TLRPC.TL_topPeer> out = new java.util.ArrayList<>(all.size());
        for (org.telegram.tgnet.TLRPC.TL_topPeer p : all) {
            if (p == null || p.peer == null || !isHidden(account, peerDialogId(p.peer))) {
                out.add(p);
            }
        }
        return out;
    }

    public static long peerDialogId(org.telegram.tgnet.TLRPC.Peer peer) {
        if (peer == null) return 0;
        if (peer.user_id != 0) return peer.user_id;
        if (peer.channel_id != 0) return -peer.channel_id;
        return -peer.chat_id;
    }

    // ── ro'yxat ──

    private static Set<String> list() {
        Set<String> c = cache;
        if (c == null) {
            c = new HashSet<>(prefs().getStringSet(KEY_LIST, new HashSet<>()));
            cache = c;
        }
        return c;
    }

    public static boolean isHidden(int account, long dialogId) {
        Set<String> c = list();
        return !c.isEmpty() && c.contains(key(account, dialogId));
    }

    /**
     * Asosiy ro'yxatlardan chiqarilsinmi: oddiy rejimda yashirin chatlar chiqmaydi,
     * yashirin rejimda (kod bilan ochilgan) esa aksincha — faqat yashirin chatlar qoladi (aralashmaydi).
     */
    public static boolean skipInList(int account, long dialogId) {
        return revealed ? !isHidden(account, dialogId) : isHidden(account, dialogId);
    }

    /** Yashirin va hozir ko'rsatilmagan — ro'yxatlar uni chiqarmaydi. */
    public static boolean isHiddenNow(int account, long dialogId) {
        return !revealed && isHidden(account, dialogId);
    }

    public static void setHidden(int account, long dialogId, boolean hidden) {
        HashSet<String> c = new HashSet<>(list());
        if (hidden) {
            c.add(key(account, dialogId));
        } else {
            c.remove(key(account, dialogId));
        }
        prefs().edit().putStringSet(KEY_LIST, c).apply();
        cache = c;
        if (hidden) {
            // yashirin chat ovozsiz
            try {
                NotificationsController.getInstance(account).muteDialog(dialogId, 0, true);
            } catch (Throwable ignore) {
            }
        }
        refreshShortcuts(account, dialogId);
        recountUnread();
        notifyChanged();
    }

    /** AlfaGram: papka / «Hammasi» o'qilmaganlar soni va ilova nishoni yashirin chatlarsiz qayta hisoblanadi. */
    private static void recountUnread() {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (!UserConfig.isValidAccount(a) || !UserConfig.getInstance(a).isClientActivated()) {
                continue;
            }
            final int acc = a;
            try {
                MessagesStorage.getInstance(acc).getStorageQueue().postRunnable(() -> {
                    try {
                        MessagesStorage.getInstance(acc).resetAllUnreadCounters(false);
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                });
                NotificationsController.getInstance(acc).updateBadge();
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    /** AlfaGram: yashirin/qulflangan chat ilova yorlig'idan (did3_, ndid_) va Direct Share'dan olib tashlanadi. */
    static void refreshShortcuts(int account, long dialogId) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                java.util.ArrayList<String> ids = new java.util.ArrayList<>();
                ids.add("did3_" + dialogId);
                ids.add("ndid_" + dialogId);
                androidx.core.content.pm.ShortcutManagerCompat.removeDynamicShortcuts(ApplicationLoader.applicationContext, ids);
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    android.content.pm.ShortcutManager sm = ApplicationLoader.applicationContext.getSystemService(android.content.pm.ShortcutManager.class);
                    if (sm != null) {
                        sm.removeLongLivedShortcuts(ids);
                    }
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        try {
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    MediaDataController.getInstance(account).buildShortcuts();
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
        } catch (Throwable ignore) {
        }
    }

    /** Ro'yxatlar qayta yig'iladi (sortDialogs) va chizilad. */
    private static void notifyChanged() {
        AndroidUtilities.runOnUIThread(() -> {
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                if (!UserConfig.isValidAccount(a) || !UserConfig.getInstance(a).isClientActivated()) {
                    continue;
                }
                try {
                    MessagesController.getInstance(a).sortDialogs(null);
                    NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.dialogsNeedReload);
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        });
    }
}
