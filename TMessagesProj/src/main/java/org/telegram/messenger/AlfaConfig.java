package org.telegram.messenger;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Iterator;

/**
 * AlfaGram — serverdagi admin paneldan "remote config" oladi.
 * Endpoint: https://admin.alfagram.uz/api/config (zaxira: alfagram.anonimbot.uz)
 * Beradi: yangilanish banneri, maxsus tugmalar, Yandex reklama sozlamalari,
 * funksiyalar kill-switch'i (faqat o'chirish — AlfaFeatures.applyRemote).
 * Config SharedPreferences'ga keshlanadi — internet bo'lmasa oxirgi holat ishlatiladi.
 */
public class AlfaConfig {

    public static final String CONFIG_URL = "https://admin.alfagram.uz/api/config";
    /** AlfaGram: panel manzillari — avval yangi (admin.alfagram.uz), ishlamasa eski (alfagram.anonimbot.uz). */
    public static final String[] PANEL_HOSTS = {"https://admin.alfagram.uz", "https://alfagram.anonimbot.uz"};
    private static final String PREFS = "alfa_config";

    public static int latestVersionCode;
    public static String latestVersionName = "";
    public static String updateMessage = "";
    public static String updateUrl = "";
    public static boolean forceUpdate;
    public static boolean adsEnabled;
    public static String yandexBlockId = "";
    public static int adsInterval = 3;
    public static final ArrayList<String[]> buttons = new ArrayList<>(); // {title, url}
    public static boolean announcementEnabled;
    public static String announcementText = "";
    public static String announcementUrl = "";
    public static boolean maintenanceEnabled;
    public static String maintenanceMessage = "";
    /** "Nima yangi" oynasi paneldan: versiya oshirilsa matn har kimga bir marta chiqadi. */
    public static int whatsNewVersion = 0;
    public static String whatsNewText = "";

    private static boolean cacheLoaded;
    private static boolean fetching;

    /** Keshdagi (oxirgi) configni o'qiydi — tezkor, internet kerak emas. */
    public static void loadCached() {
        if (cacheLoaded) {
            return;
        }
        cacheLoaded = true;
        try {
            SharedPreferences p = ApplicationLoader.applicationContext.getSharedPreferences(PREFS, 0);
            String json = p.getString("json", null);
            if (json != null) {
                parse(json);
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** Serverdan yangi config oladi (fon oqimida). Tugagach onDone UI oqimida chaqiriladi. */
    public static void fetch(final Runnable onDone) {
        if (fetching) {
            return;
        }
        fetching = true;
        Utilities.globalQueue.postRunnable(() -> {
            String json = null;
            // AlfaGram: avval admin.alfagram.uz, javob bo'lmasa eski alfagram.anonimbot.uz
            for (String host : PANEL_HOSTS) {
                try {
                    // Statistika uchun: versiya, anonim o'rnatish ID'si (akkauntga bog'liq emas), Android SDK
                    URL url = new URL(host + "/api/config?v=" + currentVersionCode() + "&i=" + installId()
                            + "&s=" + (AlfaFeatures.PLAY_BUILD ? "play" : "apk") + "&sdk=" + android.os.Build.VERSION.SDK_INT);
                    HttpURLConnection c = (HttpURLConnection) url.openConnection();
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(10000);
                    c.setRequestProperty("User-Agent", "AlfaGram");
                    if (c.getResponseCode() == 200) {
                        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream()));
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = r.readLine()) != null) {
                            sb.append(line);
                        }
                        r.close();
                        String body = sb.toString();
                        // faqat haqiqiy JSON qabul qilinadi (domen boshqa sahifaga yo'naltirilsa — keyingi manzil)
                        new JSONObject(body);
                        json = body;
                        ApplicationLoader.applicationContext.getSharedPreferences(PREFS, 0)
                                .edit().putString("json", json).apply();
                    }
                    c.disconnect();
                } catch (Exception e) {
                    FileLog.e(e);
                }
                if (json != null) {
                    break;
                }
            }
            final String result = json;
            AndroidUtilities.runOnUIThread(() -> {
                fetching = false;
                if (result != null) {
                    parse(result);
                }
                if (onDone != null) {
                    onDone.run();
                }
            });
        });
    }

    private static void parse(String json) {
        try {
            JSONObject o = new JSONObject(json);
            latestVersionCode = o.optInt("latest_version_code", 0);
            latestVersionName = o.optString("latest_version_name", "");
            updateMessage = o.optString("update_message", "");
            updateUrl = o.optString("update_url", "");
            forceUpdate = o.optBoolean("force_update", false);
            JSONObject ads = o.optJSONObject("ads");
            if (ads != null) {
                adsEnabled = ads.optBoolean("enabled", false);
                yandexBlockId = ads.optString("yandex_block_id", "");
                adsInterval = Math.max(1, ads.optInt("interval", 3));
            }
            // Yashirin funksiyalar: server faqat O'CHIRA oladi (kill-switch).
            // false = o'chiq; true yoki kalit yo'q = ruxsat. Foydalanuvchi tanlovi majburan yoqilmaydi.
            ArrayList<String> disabledFeatures = new ArrayList<>();
            JSONObject feats = o.optJSONObject("features");
            if (feats != null) {
                Iterator<String> it = feats.keys();
                while (it.hasNext()) {
                    String rk = it.next();
                    if (rk != null && !feats.optBoolean(rk, true)) {
                        disabledFeatures.add(featureKey(rk));
                    }
                }
            }
            AlfaFeatures.applyRemote(disabledFeatures);
            JSONObject ann = o.optJSONObject("announcement");
            if (ann != null) {
                announcementEnabled = ann.optBoolean("enabled", false);
                announcementText = ann.optString("text", "");
                announcementUrl = ann.optString("url", "");
            }
            JSONObject wn = o.optJSONObject("whats_new");
            if (wn != null) {
                whatsNewVersion = wn.optInt("version", 0);
                whatsNewText = wn.optString("text", "");
            }
            JSONObject maint = o.optJSONObject("maintenance");
            if (maint != null) {
                maintenanceEnabled = maint.optBoolean("enabled", false);
                maintenanceMessage = maint.optString("message", "");
            }
            buttons.clear();
            JSONArray arr = o.optJSONArray("buttons");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject b = arr.optJSONObject(i);
                    if (b != null) {
                        String title = b.optString("title", "");
                        String url = b.optString("url", "");
                        if (title.length() > 0 && url.length() > 0) {
                            buttons.add(new String[]{title, url});
                        }
                    }
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** Server kaliti → AlfaFeatures kaliti: "ghost_mode" → "ghostMode", "block_ads" → "blockTelegramAds". */
    private static String featureKey(String remoteKey) {
        if ("block_ads".equals(remoteKey)) {
            return "blockTelegramAds";
        }
        StringBuilder sb = new StringBuilder(remoteKey.length());
        boolean upper = false;
        for (int i = 0; i < remoteKey.length(); i++) {
            char ch = remoteKey.charAt(i);
            if (ch == '_') {
                upper = sb.length() > 0;
                continue;
            }
            sb.append(upper ? Character.toUpperCase(ch) : ch);
            upper = false;
        }
        return sb.toString();
    }

    /** Anonim o'rnatish ID'si: birinchi ishga tushishda tasodifiy yaratiladi, faqat statistika uchun. */
    public static String installId() {
        try {
            android.content.SharedPreferences p = ApplicationLoader.applicationContext.getSharedPreferences(PREFS, 0);
            String id = p.getString("install_id", null);
            if (id == null) {
                id = java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                p.edit().putString("install_id", id).apply();
            }
            return id;
        } catch (Exception e) {
            return "0";
        }
    }

    /** Hozirgi o'rnatilgan APK versiya kodi (runtime, PackageManager orqali). */
    public static int currentVersionCode() {
        try {
            android.content.Context c = ApplicationLoader.applicationContext;
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    /** Yangi versiya bormi? (config versiyasi > hozirgi APK versiyasi va xabar bor). */
    public static boolean hasUpdate() {
        return latestVersionCode > currentVersionCode()
                && updateMessage != null && updateMessage.length() > 0;
    }
}
