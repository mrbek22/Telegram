package org.telegram.messenger;

import android.content.SharedPreferences;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;

/**
 * AlfaGram — yashirin funksiyalar bayroqlari.
 * Bo'limlar bo'yicha guruhlangan, sozlamalar ekranidan boshqariladi.
 * loadPrefs() bir marta ilova ishga tushganda chaqirilishi kerak.
 *
 * Public static maydonlar — SAMARALI qiymat = foydalanuvchi tanlovi && server ruxsati.
 * Server (AlfaConfig) funksiyani faqat O'CHIRA oladi (kill-switch), majburan yoqa olmaydi.
 * Yangi bayroq: maydon + KEYS + getField() + setField().
 */
public class AlfaFeatures {

    private static final String PREFS = "alfa_features";
    private static boolean loaded;

    /**
     * Google Play versiyasi: Telegram'ning Play uchun cheklovlari (restriction_reason "android")
     * qo'llanadi va Telegram'ning o'z ichki yangilanish tekshiruvi o'chiriladi.
     */
    public static final boolean PLAY_BUILD = true;

    /** Brend gradienti (ko'k logotip): royal ko'k → okean ko'k. Oq matn kontrasti har nuqtada >= 5.1:1. */
    public static final int BRAND_START = 0xFF2563EB;
    public static final int BRAND_END = 0xFF0270B0;

    // ── Xabar himoyasi ─────────────────────────────
    public static boolean antiDelete = true;
    public static boolean editHistory = true;
    public static boolean typingLog = true;

    // ── Xabar yuborish ─────────────────────────────
    /** Xabar yuborishdan oldin tasdiq oynasi. */
    public static boolean confirmSend = false;
    /** Enter tugmasi bilan yuborish (send button emas). */
    public static boolean sendByEnter = false;
    /** Barcha xabarlar sukut bilan (silent) yuborilsin. */
    public static boolean silentByDefault = false;

    // ── Cheklovlarsiz ──────────────────────────────
    public static boolean unrestrictedSave = true;
    public static boolean allowScreenshots = true;
    public static boolean unlimitedPins = true;
    /** Muallif ko'rsatilmasdan forward. */
    public static boolean forwardWithoutAuthor = false;
    /** Reply'ni yashirib forward. */
    public static boolean forwardWithoutReply = false;

    // ── Chat ro'yxati ko'rinishi ───────────────────
    /** Storieslar qatorini yashirish. */
    public static boolean hideStories = false;
    /** Ovozsizga qo'yilgan chatlarni yashirish. */
    public static boolean hideMuted = false;
    /** Chatlarni ixcham (kichik) ko'rinishda ko'rsatish. */
    public static boolean compactChats = false;

    // ── Chat ichida ─────────────────────────────
    /** Xabar ID sini vaqt yonida ko'rsatish. */
    public static boolean showMessageIds = false;
    /** Chapga siljitib javob berish. */
    public static boolean swipeToReply = true;
    /** Emoji terganda stiker taklifini o'chirish. */
    public static boolean disableStickerSuggest = false;
    /** Xabarlarda "yozildi" indikatorini uzoq turishi. */
    public static boolean fastSendAnimation = false;

    // ── Maxfiylik ──────────────────────────────────
    public static boolean ghostMode = false;
    /** Story'larni anonim ko'rish — sukut YOQIQ (iOS bilan bir xil; eski userlarga bir martalik migratsiya). */
    public static boolean stealthStories = true;
    /** Sozlamalarda telefon raqamni yashirish. */
    public static boolean hidePhoneInSettings = false;
    /** Recent apps ekranida ilovani xiralashtirish (blur). */
    public static boolean blurAppInRecents = false;
    /** Doim onlayn: ilova yopiq bo'lsa ham «onlayn» signali yuboriladi (Ghost'ga teskari, birga ishlamaydi). */
    public static boolean alwaysOnline = false;
    /** Papkalar bor bo'lsa tepadagi «Barcha chatlar» jildi (tabi) ko'rinmaydi. */
    public static boolean hideAllChatsTab = false;

    /**
     * «Barcha chatlar» haqiqatda yashiriladimi: faqat kamida 2 ta o'z jildi bo'lsa.
     * Bitta jild qolsa yashirilmaydi — aks holda tepada bitta tabli panel chiqib qolardi.
     */
    public static boolean hideAllChatsEffective(java.util.ArrayList<MessagesController.DialogFilter> filters) {
        if (!hideAllChatsTab || filters == null) {
            return false;
        }
        int own = 0;
        for (int i = 0, n = filters.size(); i < n; i++) {
            if (!filters.get(i).isDefault() && ++own >= 2) {
                return true;
            }
        }
        return false;
    }
    /** O'qilgan xabarlarni "o'qilmagan" ko'rinishida qoldirish. */
    public static boolean noReadReceipts = false;

    // ── Ko'rinish (Appearance) ─────────────────────
    /** Profil / chatlarda ID ni ko'rsatish. */
    public static boolean showIdInProfile = false;
    /** Xabar vaqtidan tashqari "seen" tikini yashirish. */
    public static boolean hideSeenTicks = false;
    /** Animatsiyalarni butunlay o'chirish (tez ish). */
    public static boolean disableAnimations = false;

    // ── Media va yuklab olish ──────────────────────
    /** Barcha ovozli xabarlarni avtomatik saqlash. */
    public static boolean autoSaveVoice = false;
    /** Barcha video-notelar avtomatik saqlash. */
    public static boolean autoSaveVideoNotes = false;
    /** Pastki paneldagi «Yangiliklar» (News) tabi yashirin — o'rnida yana «Kontaktlar». */
    /** AlfaGram: «Yangiliklar» tabi sukut bo'yicha yashirin (ko'pchilikka yoqmadi, 2026-12-14); Sozlamalar → AlfaGram'dan yoqiladi. */
    public static boolean hideNewsTab = true;
    /** Yangi yil bezagini (sarlavhadagi shapka + qor) o'chirish; sukut — bezak ko'rinadi (15-dek – 14-yan). */
    public static boolean hideNewYearDecor = false;

    // ── Reklama ────────────────────────────────────
    public static boolean blockTelegramAds = true;
    /** Kanalarda "Homiylik" (sponsored) xabarlarni yashirish. */
    public static boolean hideSponsoredMessages = true;

    // ── Ilova ──────────────────────────────────────
    /** Ilova ochilganda so'nggi chat avtomatik ochilsin. */
    public static boolean openLastChat = false;
    /** Chatlar ro'yxatida oxirgi tanlangan jild eslab qolinadi; «Orqaga» jildni almashtirmay ilovadan chiqadi. */
    public static boolean rememberFolder = true;
    /** Debug: Loglarni ko'rsatish. */
    public static boolean debugLogs = false;

    // ── Til ────────────────────────────────────────
    /** O'zbek tilidagi interfeysni kirill alifbosida ko'rsatish. */
    public static boolean cyrillicUi = false;
    /** Lotincha yozilgan xabarni kirillda yuborish. */
    public static boolean sendCyrillic = false;
    /** O'zbek interfeysi yangi lotin alifbosida (ş ç ö ğ). */
    public static boolean newLatinUi = false;
    /** Hozirgi lotincha matn yangi alifboda yuboriladi. */
    public static boolean sendNewLatin = false;

    // ── Kuzatuv ────────────────────────────────────
    /** Kontaktlar onlayn tarixini yozib borish. */
    public static boolean onlineTracker = true;
    /** Kontaktlarning username/rasm/raqam o'zgarishlarini yozib borish (AlfaProfileLog). */
    public static boolean profileLog = true;

    // ── Papkalar ───────────────────────────────────
    /** Avto papkalar (Shaxsiy, Guruhlar, Kanallar, Botlar, O'qilmagan) — faqat shu qurilmada. */
    public static boolean autoFolders = true;

    // ── Xavfsizlik ─────────────────────────────────
    /** Chatlardan kelgan APK'ni o'rnatishni bloklash (sukut — yoqiq). */
    public static boolean apkGuard = true;
    /** Shubhali havolalarni ochishdan oldin ogohlantirish. */
    public static boolean linkGuard = true;
    /** Qo'ng'iroq (ovozli/video) tugmasi avval «Qo'ng'iroq qilinsinmi?» deb so'raydi (iOS bilan bir xil). */
    public static boolean confirmCalls = true;
    /** Bir martalik / soniyali rasm, video, ovozli va dumaloq xabarlar ko'rilgandan keyin ham chatda qoladi. */
    public static boolean keepSelfDestructing = true;
    /** Dumaloq video orqa kamerada boshlanadi (o'chiq — old kamera). */
    public static boolean roundVideoBack = false;
    /** Kamera rejimiga o'tganda har safar «Old / Orqa kamera» so'raladi (iOS roundVideoAsk). */
    public static boolean roundVideoAsk = false;
    /** «Har safar so'rash»da oxirgi tanlov (saqlanmaydi). */
    public static boolean roundVideoAskedBack = false;

    /** Dumaloq video qaysi kamerada boshlanadi. */
    public static boolean roundVideoStartsBack() {
        return roundVideoAsk ? roundVideoAskedBack : roundVideoBack;
    }

    /** Barcha bayroq kalitlari (SharedPreferences kaliti = maydon nomi). */
    private static final String[] KEYS = {
            "antiDelete", "editHistory", "typingLog",
            "confirmSend", "sendByEnter", "silentByDefault",
            "unrestrictedSave", "allowScreenshots", "unlimitedPins", "forwardWithoutAuthor", "forwardWithoutReply",
            "hideStories", "hideMuted", "compactChats",
            "showMessageIds", "swipeToReply", "disableStickerSuggest", "fastSendAnimation",
            "ghostMode", "stealthStories", "hidePhoneInSettings", "blurAppInRecents", "noReadReceipts",
            "showIdInProfile", "hideSeenTicks", "disableAnimations",
            "autoSaveVoice", "autoSaveVideoNotes",
            "blockTelegramAds", "hideSponsoredMessages",
            "openLastChat", "debugLogs",
            "cyrillicUi", "sendCyrillic", "newLatinUi", "sendNewLatin", "onlineTracker", "profileLog", "autoFolders",
            "apkGuard", "linkGuard", "confirmCalls", "keepSelfDestructing", "roundVideoBack", "roundVideoAsk",
            "hideNewsTab", "rememberFolder", "alwaysOnline", "hideAllChatsTab", "hideNewYearDecor",
    };

    /** AlfaGram: server kill-switch'i ta'sir qilmaydigan maxfiylik bayroqlari (faqat foydalanuvchi o'chiradi). */
    private static final HashSet<String> PRIVACY_KEYS = new HashSet<>(java.util.Arrays.asList(
            "ghostMode", "noReadReceipts", "stealthStories", "blurAppInRecents", "hidePhoneInSettings"));

    /** Foydalanuvchi tanlovi (server ta'sirisiz) — sozlamalar switch'i shuni ko'rsatadi. */
    private static final HashMap<String, Boolean> userPrefs = new HashMap<>();
    /** Server o'chirib qo'ygan (kill-switch) kalitlar. */
    private static final HashSet<String> remoteDisabled = new HashSet<>();
    /** loadPrefs tugadi — endi yon ta'sirlar ishlashi mumkin. */
    private static boolean ready;

    static {
        // Boshlang'ich tanlov = maydonlardagi sukut qiymatlari
        for (String k : KEYS) {
            userPrefs.put(k, getField(k));
        }
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, 0);
    }

    // ── Ikki marta bosish amali ────────────────────
    public static final int DOUBLE_TAP_REACTION = 0;
    public static final int DOUBLE_TAP_REPLY = 1;
    public static final int DOUBLE_TAP_COPY = 2;
    public static final int DOUBLE_TAP_OFF = 3;
    public static final String[] DOUBLE_TAP_NAMES = { "Reaksiya (standart)", "Javob berish", "Matnni nusxalash", "O'chiq" };
    private static int doubleTapAction = -1;

    public static int getDoubleTapAction() {
        if (doubleTapAction < 0) {
            try {
                doubleTapAction = prefs().getInt("doubleTapAction", DOUBLE_TAP_REACTION);
            } catch (Throwable ignore) {
                doubleTapAction = DOUBLE_TAP_REACTION;
            }
            if (doubleTapAction < 0 || doubleTapAction >= DOUBLE_TAP_NAMES.length) {
                doubleTapAction = DOUBLE_TAP_REACTION;
            }
        }
        return doubleTapAction;
    }

    public static void setDoubleTapAction(int action) {
        if (action < 0 || action >= DOUBLE_TAP_NAMES.length) return;
        doubleTapAction = action;
        try {
            prefs().edit().putInt("doubleTapAction", action).apply();
        } catch (Throwable ignore) {
        }
    }

    /** Sozlamalarni SharedPreferences'dan yuklash (bir marta). */
    public static void loadPrefs() {
        synchronized (AlfaFeatures.class) {
            if (loaded) return;
            loaded = true;
            try {
                SharedPreferences p = prefs();
                // AlfaGram: anonim story sukut yoqiq — avval o'chiq bo'lgan userlarga bir marta yoqiladi (iOS 44-band)
                if (!p.getBoolean("alfaStealthDefaultV1", false)) {
                    p.edit().putBoolean("alfaStealthDefaultV1", true).putBoolean("stealthStories", true).apply();
                }
                // AlfaGram: «Yangiliklar» tabi hammada bir marta yashiriladi (eski userlarda ham); keyin user o'zi qaytara oladi
                if (!p.getBoolean("alfaNewsHiddenDefaultV1", false)) {
                    p.edit().putBoolean("alfaNewsHiddenDefaultV1", true).putBoolean("hideNewsTab", true).apply();
                }
                for (String k : KEYS) {
                    try {
                        if (p.contains(k)) {
                            userPrefs.put(k, p.getBoolean(k, getUserPref(k)));
                        }
                    } catch (Throwable ignore) {
                    }
                }
            } catch (Throwable ignore) {
            }
            recomputeAll(null);
        }
        // Keshdagi server cheklovlari ilova boshidanoq qo'llansin
        try {
            AlfaConfig.loadCached();
        } catch (Throwable ignore) {
        }
        synchronized (AlfaFeatures.class) {
            ready = true;
        }
    }

    /** Bitta bayroqni yozib qo'yish (sozlamalar ekranidan): foydalanuvchi tanlovi saqlanadi. */
    public static void setFlag(String key, boolean value) {
        if (key == null) return;
        boolean changed = false;
        boolean effective;
        synchronized (AlfaFeatures.class) {
            userPrefs.put(key, value);
            try {
                prefs().edit().putBoolean(key, value).apply();
            } catch (Throwable ignore) {
            }
            effective = effectiveOf(key, value);
            if (getField(key) != effective) {
                setField(key, effective);
                changed = true;
            }
        }
        if (changed) {
            onFlagChanged(key, effective);
        }
    }

    /**
     * Server cheklovlari (AlfaConfig.parse, UI oqimida). disabled — server false bergan kalitlar;
     * null yoki bo'sh = hammasiga ruxsat. loadPrefs'dan oldin ham, keyin ham chaqirilishi mumkin.
     */
    public static void applyRemote(Collection<String> disabled) {
        HashSet<String> changed = new HashSet<>();
        boolean notify;
        synchronized (AlfaFeatures.class) {
            remoteDisabled.clear();
            if (disabled != null) {
                for (String k : disabled) {
                    // AlfaGram: maxfiylik bayroqlarini server jimgina o'chira olmaydi — user "yoqiq" deb ishonib qolmasin
                    if (k != null && !PRIVACY_KEYS.contains(k)) remoteDisabled.add(k);
                }
            }
            recomputeAll(changed);
            notify = ready;
        }
        if (notify) {
            for (String k : changed) {
                if ("autoFolders".equals(k)) {
                    continue; // AlfaGram: server o'chirsa foydalanuvchi papkalari o'chirib yuborilmasin
                }
                onFlagChanged(k, getField(k));
            }
        }
    }

    /** Foydalanuvchi tanlovi (server cheklovisiz). */
    public static synchronized boolean getUserPref(String key) {
        if (key == null) return false;
        Boolean v = userPrefs.get(key);
        if (v == null) {
            // KEYS'da yo'q kalit — saqlangan qiymatdan o'qiladi
            try {
                v = prefs().getBoolean(key, false);
            } catch (Throwable ignore) {
                v = false;
            }
            userPrefs.put(key, v);
        }
        return v;
    }

    /** Server bu funksiyaga ruxsat beradimi (false = server o'chirgan). */
    public static synchronized boolean isRemoteAllowed(String key) {
        return key == null || !remoteDisabled.contains(key);
    }

    /** Samarali qiymatlarni qayta hisoblash; o'zgarganlar changed'ga yoziladi. */
    /**
     * «Doim onlayn» faqat telefon AlfaGram'ni fonda to'xtatmasa (batareya optimallashtirishdan ozod) ishlaydi.
     * Ruxsat olib qo'yilsa yoki hech berilmagan bo'lsa — user tanlovi saqlanadi, lekin samarali qiymat o'chiq.
     */
    public static boolean batteryExempt() {
        if (android.os.Build.VERSION.SDK_INT < 23) return true;
        try {
            android.content.Context c = ApplicationLoader.applicationContext;
            if (c == null) return true;
            android.os.PowerManager pm = (android.os.PowerManager) c.getSystemService(android.content.Context.POWER_SERVICE);
            return pm == null || pm.isIgnoringBatteryOptimizations(c.getPackageName());
        } catch (Throwable t) {
            return true;
        }
    }

    private static boolean effectiveOf(String k, boolean user) {
        boolean e = user && !remoteDisabled.contains(k);
        if (e && "alwaysOnline".equals(k) && !batteryExempt()) e = false;
        return e;
    }

    /** Ilova oldinga chiqqanda (LaunchActivity.onResume): ruxsat holati o'zgargan bo'lsa «Doim onlayn»ni qayta hisoblaydi. */
    public static void recheckAlwaysOnline() {
        // AlfaGram: batareya ruxsati sozlamasidan qaytildi (MIUI ilovani yopib yuborgan bo'lsa ham) — ruxsat berilgan bo'lsa yoqamiz
        try {
            boolean ready;
            synchronized (AlfaFeatures.class) {
                ready = loaded;
            }
            android.content.SharedPreferences gp = MessagesController.getGlobalMainSettings();
            long at = gp.getLong("alfaAoWaitAt", 0);
            if (ready && at != 0 && android.os.Build.VERSION.SDK_INT >= 23) {
                if (System.currentTimeMillis() - at > 15 * 60 * 1000L) {
                    gp.edit().remove("alfaAoWaitAt").apply();
                } else {
                    android.os.PowerManager pm = (android.os.PowerManager) ApplicationLoader.applicationContext.getSystemService(android.content.Context.POWER_SERVICE);
                    if (pm != null && pm.isIgnoringBatteryOptimizations(ApplicationLoader.applicationContext.getPackageName())) {
                        gp.edit().remove("alfaAoWaitAt").apply();
                        if (!getUserPref("alwaysOnline")) {
                            setFlag("alwaysOnline", true);
                            return;
                        }
                    }
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
        boolean changed = false;
        boolean effective;
        synchronized (AlfaFeatures.class) {
            if (!loaded) return;
            effective = effectiveOf("alwaysOnline", getUserPref("alwaysOnline"));
            if (getField("alwaysOnline") != effective) {
                setField("alwaysOnline", effective);
                changed = true;
            }
        }
        if (changed) onFlagChanged("alwaysOnline", effective);
    }

    private static void recomputeAll(Collection<String> changed) {
        for (String k : KEYS) {
            boolean effective = effectiveOf(k, getUserPref(k));
            if (getField(k) != effective) {
                setField(k, effective);
                if (changed != null) changed.add(k);
            }
        }
    }

    /**
     * Bayroqning samarali qiymati o'zgarganda chaqiriladi (setFlag yoki server cheklovi, UI oqimida).
     * Toggle paytidagi yon ta'sirlar shu switch'ga: 'value' — yangi samarali qiymat.
     */
    private static void onFlagChanged(String key, boolean value) {
        try {
            switch (key) {
                case "allowScreenshots":
                    AndroidUtilities.runOnUIThread(FlagSecureReason::alfaInvalidateAll);
                    break;
                case "blurAppInRecents":
                    AndroidUtilities.runOnUIThread(() -> {
                        if (org.telegram.ui.LaunchActivity.instance != null) {
                            org.telegram.ui.LaunchActivity.instance.alfaUpdateRecentsBlur();
                        }
                    });
                    break;
                case "disableAnimations":
                    AndroidUtilities.runOnUIThread(() -> LiteMode.alfaOnAnimationsToggled(value));
                    break;
                case "alwaysOnline":
                    // Ghost'ga teskari: bittasi yoqilsa ikkinchisi o'chadi. Fon xizmati (NotificationsService) yoqiladi/o'chadi.
                    if (value) {
                        setFlag("ghostMode", false);
                    }
                    AndroidUtilities.runOnUIThread(ApplicationLoader::startPushService);
                    break;
                case "ghostMode":
                    if (value) {
                        setFlag("alwaysOnline", false);
                    }
                    break;
                case "hideNewYearDecor":
                    // sarlavha qayta chiziladi (DialogsActivity.alfaUpdateHiddenTitle)
                    AndroidUtilities.runOnUIThread(() -> {
                        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                            if (!UserConfig.getInstance(a).isClientActivated()) continue;
                            NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.dialogsNeedReload);
                        }
                    });
                    break;
                case "hideAllChatsTab":
                    // jild tablari qayta quriladi (DialogsActivity.updateFilterTabs)
                    AndroidUtilities.runOnUIThread(() -> {
                        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                            if (!UserConfig.getInstance(a).isClientActivated()) continue;
                            NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.dialogFiltersUpdated);
                        }
                    });
                    break;
                case "hideNewsTab":
                    // pastki panel tablari qayta hisoblanadi (MainTabsActivity.checkOptionalTabs);
                    // «Yangiliklar»dagi kanallar chatlar ro'yxatiga qaytadi / ketadi — ro'yxat qayta saralanadi
                    AndroidUtilities.runOnUIThread(() -> {
                        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                            if (!UserConfig.getInstance(a).isClientActivated()) continue;
                            try {
                                MessagesController.getInstance(a).sortDialogs(null);
                                NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.dialogsNeedReload, true);
                            } catch (Throwable t) {
                                FileLog.e(t);
                            }
                            NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.callTabsVisibleToggled);
                        }
                    });
                    break;
                case "cyrillicUi":
                case "newLatinUi":
                    // bir vaqtda bitta yozuv: kirill yoki yangi lotin
                    if (value) {
                        setFlag("cyrillicUi".equals(key) ? "newLatinUi" : "cyrillicUi", false);
                    }
                    // til satrlari qayta yuklanadi va ekranlar qayta chiziladi (reloadInterface)
                    AndroidUtilities.runOnUIThread(() -> LocaleController.getInstance().alfaReloadCurrentLanguage(UserConfig.selectedAccount));
                    break;
                case "sendCyrillic":
                case "sendNewLatin":
                    if (value) {
                        setFlag("sendCyrillic".equals(key) ? "sendNewLatin" : "sendCyrillic", false);
                    }
                    break;
                case "autoFolders":
                    AndroidUtilities.runOnUIThread(() -> org.telegram.ui.AlfaAutoFolders.onToggled(value));
                    break;
                case "debugLogs":
                    BuildVars.LOGS_ENABLED = value;
                    ApplicationLoader.applicationContext.getSharedPreferences("systemConfig", android.content.Context.MODE_PRIVATE)
                            .edit().putBoolean("logsEnabled", value).apply();
                    break;
                default:
                    break;
            }
        } catch (Throwable ignore) {
        }
    }

    private static boolean getField(String key) {
        switch (key) {
            case "antiDelete": return antiDelete;
            case "editHistory": return editHistory;
            case "typingLog": return typingLog;

            case "confirmSend": return confirmSend;
            case "sendByEnter": return sendByEnter;
            case "silentByDefault": return silentByDefault;

            case "unrestrictedSave": return unrestrictedSave;
            case "allowScreenshots": return allowScreenshots;
            case "unlimitedPins": return unlimitedPins;
            case "forwardWithoutAuthor": return forwardWithoutAuthor;
            case "forwardWithoutReply": return forwardWithoutReply;

            case "hideStories": return hideStories;
            case "hideMuted": return hideMuted;
            case "compactChats": return compactChats;

            case "showMessageIds": return showMessageIds;
            case "swipeToReply": return swipeToReply;
            case "disableStickerSuggest": return disableStickerSuggest;
            case "fastSendAnimation": return fastSendAnimation;

            case "ghostMode": return ghostMode;
            case "alwaysOnline": return alwaysOnline;
            case "hideAllChatsTab": return hideAllChatsTab;
            case "stealthStories": return stealthStories;
            case "hidePhoneInSettings": return hidePhoneInSettings;
            case "blurAppInRecents": return blurAppInRecents;
            case "noReadReceipts": return noReadReceipts;

            case "showIdInProfile": return showIdInProfile;
            case "hideSeenTicks": return hideSeenTicks;
            case "disableAnimations": return disableAnimations;

            case "autoSaveVoice": return autoSaveVoice;
            case "autoSaveVideoNotes": return autoSaveVideoNotes;
            case "hideNewsTab": return hideNewsTab;
            case "hideNewYearDecor": return hideNewYearDecor;

            case "blockTelegramAds": return blockTelegramAds;
            case "hideSponsoredMessages": return hideSponsoredMessages;

            case "openLastChat": return openLastChat;
            case "rememberFolder": return rememberFolder;
            case "debugLogs": return debugLogs;
            case "cyrillicUi": return cyrillicUi;
            case "sendCyrillic": return sendCyrillic;
            case "newLatinUi": return newLatinUi;
            case "sendNewLatin": return sendNewLatin;
            case "onlineTracker": return onlineTracker;
            case "profileLog": return profileLog;
            case "autoFolders": return autoFolders;
            case "apkGuard": return apkGuard;
            case "linkGuard": return linkGuard;
            case "confirmCalls": return confirmCalls;
            case "keepSelfDestructing": return keepSelfDestructing;
            case "roundVideoBack": return roundVideoBack;
            case "roundVideoAsk": return roundVideoAsk;
            default: return false;
        }
    }

    private static void setField(String key, boolean value) {
        switch (key) {
            case "antiDelete": antiDelete = value; break;
            case "editHistory": editHistory = value; break;
            case "typingLog": typingLog = value; break;

            case "confirmSend": confirmSend = value; break;
            case "sendByEnter": sendByEnter = value; break;
            case "silentByDefault": silentByDefault = value; break;

            case "unrestrictedSave": unrestrictedSave = value; break;
            case "allowScreenshots": allowScreenshots = value; break;
            case "unlimitedPins": unlimitedPins = value; break;
            case "forwardWithoutAuthor": forwardWithoutAuthor = value; break;
            case "forwardWithoutReply": forwardWithoutReply = value; break;

            case "hideStories": hideStories = value; break;
            case "hideMuted": hideMuted = value; break;
            case "compactChats": compactChats = value; break;

            case "showMessageIds": showMessageIds = value; break;
            case "swipeToReply": swipeToReply = value; break;
            case "disableStickerSuggest": disableStickerSuggest = value; break;
            case "fastSendAnimation": fastSendAnimation = value; break;

            case "ghostMode": ghostMode = value; break;
            case "alwaysOnline": alwaysOnline = value; break;
            case "hideAllChatsTab": hideAllChatsTab = value; break;
            case "stealthStories": stealthStories = value; break;
            case "hidePhoneInSettings": hidePhoneInSettings = value; break;
            case "blurAppInRecents": blurAppInRecents = value; break;
            case "noReadReceipts": noReadReceipts = value; break;

            case "showIdInProfile": showIdInProfile = value; break;
            case "hideSeenTicks": hideSeenTicks = value; break;
            case "disableAnimations": disableAnimations = value; break;

            case "autoSaveVoice": autoSaveVoice = value; break;
            case "autoSaveVideoNotes": autoSaveVideoNotes = value; break;
            case "hideNewsTab": hideNewsTab = value; break;
            case "hideNewYearDecor": hideNewYearDecor = value; break;

            case "blockTelegramAds": blockTelegramAds = value; break;
            case "hideSponsoredMessages": hideSponsoredMessages = value; break;

            case "openLastChat": openLastChat = value; break;
            case "rememberFolder": rememberFolder = value; break;
            case "debugLogs": debugLogs = value; break;
            case "cyrillicUi": cyrillicUi = value; break;
            case "sendCyrillic": sendCyrillic = value; break;
            case "newLatinUi": newLatinUi = value; break;
            case "sendNewLatin": sendNewLatin = value; break;
            case "onlineTracker": onlineTracker = value; break;
            case "profileLog": profileLog = value; break;
            case "autoFolders": autoFolders = value; break;
            case "apkGuard": apkGuard = value; break;
            case "linkGuard": linkGuard = value; break;
            case "confirmCalls": confirmCalls = value; break;
            case "keepSelfDestructing": keepSelfDestructing = value; break;
            case "roundVideoBack": roundVideoBack = value; break;
            case "roundVideoAsk": roundVideoAsk = value; break;
        }
    }
}
