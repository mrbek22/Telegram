package org.telegram.messenger;

import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.TLRPC;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * AlfaGram sahifasi — alfagram.uz/&lt;username&gt; dagi qo'shimcha ma'lumot: «Men haqimda» va havolalar
 * (YouTube, Instagram, portfolio...). Telegram profiliga aralashmaydi: alohida serverda (alfagram.uz/api/card) turadi.
 *
 * Egasini tasdiqlash: @Alfagramrobot Mini App'ining imzolangan initData'si (messages.requestSimpleWebView) —
 * hech kimga xabar ketmaydi, Mini App oynasi ochilmaydi. Server imzoni tekshiradi va faqat shu odamga
 * o'z sahifasini o'zgartirishga ruxsat beradi.
 */
public class AlfaCard {

    public static final String SITE = "https://alfagram.uz/";
    private static final String API = "https://alfagram.uz/api/card";
    private static final String BOT_USERNAME = "Alfagramrobot";
    private static final String WEBAPP_URL = "https://alfagram.uz/";
    public static final int MAX_LINKS = 8;
    public static final int MAX_ABOUT = 160;

    /** Saytdagi band yo'llar — ular username emas (alfagram.uz app/config.php lookup.reserved + routes). */
    private static final HashSet<String> RESERVED = new HashSet<>(Arrays.asList(
            "assets", "downloads", "storage", "index", "sitemap", "robots", "api", "app", "lang", "pages",
            "templates", "tools", "features", "download", "changelog", "privacy", "search", "admin", "login"));
    // (faq, get, dl, delete-account — 4 harfdan qisqa yoki "-" bor, username bo'la olmaydi)
    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{3,31}$");

    public static class Link {
        public String url = "";
        public String title = "";
        public String kind = "web";
        public String label = "";
    }

    public static class Card {
        public String about = "";
        public final ArrayList<Link> links = new ArrayList<>();
        public boolean hidden;
        public int theme;
        public long updated;

        public boolean isEmpty() {
            return TextUtils.isEmpty(about) && links.isEmpty();
        }
    }

    public interface Result<T> {
        /** UI oqimida. error != null bo'lsa — xato matni (foydalanuvchiga ko'rsatish mumkin). */
        void done(T value, String error);
    }

    // ── havolani aniqlash ──

    /** https://alfagram.uz/durov → "durov"; boshqa havola → null. */
    public static String usernameFromUri(Uri uri) {
        if (uri == null) return null;
        try {
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return null;
            scheme = scheme.toLowerCase(Locale.US);
            host = host.toLowerCase(Locale.US);
            if (!scheme.equals("https") && !scheme.equals("http")) return null;
            if (!host.equals("alfagram.uz") && !host.equals("www.alfagram.uz")) return null;
            java.util.List<String> segs = uri.getPathSegments();
            if (segs == null || segs.size() != 1) return null;
            String u = segs.get(0);
            if (u.startsWith("@")) u = u.substring(1);
            if (!USERNAME.matcher(u).matches() || RESERVED.contains(u.toLowerCase(Locale.US))) return null;
            return u;
        } catch (Throwable t) {
            return null;
        }
    }

    // ── o'qish (hamma uchun) ──

    private static final HashMap<Long, Card> cache = new HashMap<>();
    private static final HashMap<Long, Long> cacheTime = new HashMap<>();
    private static final long CACHE_MS = 5 * 60 * 1000;

    /** Keshdagi sahifa (bo'sh sahifa ham), yo'q yoki eskirgan bo'lsa null. */
    public static Card cached(long uid) {
        Long t = cacheTime.get(uid);
        if (t == null || System.currentTimeMillis() - t > CACHE_MS) return null;
        Card c = cache.get(uid);
        return c != null ? c : new Card();
    }

    /** Foydalanuvchining sahifasi (bo'sh bo'lsa — bo'sh Card). */
    public static void fetch(long uid, Result<Card> cb) {
        Utilities.externalNetworkQueue.postRunnable(() -> {
            String error = null;
            Card card = null;
            try {
                Response r = http("GET", API + "?uid=" + uid, null, null);
                if (r.code == 200 && r.json != null && r.json.optBoolean("ok")) {
                    JSONObject c = r.json.optJSONObject("card");
                    card = c != null ? parse(c) : new Card();
                } else {
                    error = errorText(r);
                }
            } catch (Throwable t) {
                FileLog.e(t);
                error = AlfaCyrillic.ui("Internet bilan bog'lanib bo'lmadi");
            }
            final Card fc = card;
            final String fe = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (fc != null) {
                    cache.put(uid, fc);
                    cacheTime.put(uid, System.currentTimeMillis());
                }
                cb.done(fc, fe);
            });
        });
    }

    // ── egasi: kirish, saqlash ──

    private static String tokenKey(int account) {
        return "alfaCardToken_" + UserConfig.getInstance(account).getClientUserId();
    }

    private static SharedPreferences prefs(int account) {
        return MessagesController.getMainSettings(account);
    }

    /**
     * Egasini tasdiqlaydi: imzolangan initData → server token beradi. Javobda o'z sahifasi (yashirin bo'lsa ham).
     */
    public static void signIn(int account, Result<Card> cb) {
        final MessagesController mc = MessagesController.getInstance(account);
        mc.getUserNameResolver().resolve(BOT_USERNAME, botId -> {
            if (botId == null || botId <= 0) {
                cb.done(null, AlfaCyrillic.ui("AlfaGram serveri bilan bog'lanib bo'lmadi"));
                return;
            }
            TLRPC.TL_messages_requestSimpleWebView req = new TLRPC.TL_messages_requestSimpleWebView();
            req.bot = mc.getInputUser(botId);
            req.platform = "android";
            req.url = WEBAPP_URL;
            req.flags |= 8;
            ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> {
                String initData = res instanceof TLRPC.TL_webViewResultUrl ? initDataFromUrl(((TLRPC.TL_webViewResultUrl) res).url) : null;
                if (initData != null) {
                    postAuth(account, initData, cb);
                    return;
                }
                final String err1 = err != null ? err.text : (res == null ? "null" : res.getClass().getSimpleName());
                FileLog.e("AlfaCard simpleWebView: " + err1);
                // zaxira: bot bilan chat ichidagi Mini App tugmasi yo'li (messages.requestWebView, peer = bot)
                AndroidUtilities.runOnUIThread(() -> {
                    TLRPC.TL_messages_requestWebView req2 = new TLRPC.TL_messages_requestWebView();
                    req2.peer = mc.getInputPeer(botId);
                    req2.bot = mc.getInputUser(botId);
                    req2.platform = "android";
                    req2.url = WEBAPP_URL;
                    req2.flags |= 2;
                    ConnectionsManager.getInstance(account).sendRequest(req2, (res2, err2) -> {
                        String data2 = res2 instanceof TLRPC.TL_webViewResultUrl ? initDataFromUrl(((TLRPC.TL_webViewResultUrl) res2).url) : null;
                        if (data2 != null) {
                            postAuth(account, data2, cb);
                            return;
                        }
                        final String e2 = err2 != null ? err2.text : (res2 == null ? "null" : res2.getClass().getSimpleName());
                        FileLog.e("AlfaCard requestWebView: " + e2);
                        AndroidUtilities.runOnUIThread(() -> cb.done(null,
                                AlfaCyrillic.ui("Tasdiqlab bo'lmadi. Birozdan keyin qayta urinib ko'ring") + " (" + err1 + " / " + e2 + ")"));
                    });
                });
            });
        });
    }

    /** Imzolangan initData'ni serverga beradi va token oladi (fon oqimida). */
    private static void postAuth(int account, String initData, Result<Card> cb) {
                final String data = initData;
                Utilities.externalNetworkQueue.postRunnable(() -> {
                    Card card = null;
                    String error = null;
                    try {
                        JSONObject body = new JSONObject().put("init_data", data);
                        Response r = http("POST", API + "/auth", body.toString(), null);
                        if (r.code == 200 && r.json != null && r.json.optBoolean("ok")) {
                            TLRPC.User self = UserConfig.getInstance(account).getCurrentUser();
                            prefs(account).edit()
                                    .putString(tokenKey(account), r.json.optString("token"))
                                    .putString(tokenKey(account) + "_u", self == null || self.username == null ? "" : self.username.toLowerCase(Locale.US))
                                    .putLong(tokenKey(account) + "_t", System.currentTimeMillis())
                                    .apply();
                            JSONObject c = r.json.optJSONObject("card");
                            card = c != null ? parse(c) : new Card();
                        } else {
                            error = errorText(r);
                        }
                    } catch (Throwable t) {
                        FileLog.e(t);
                        error = AlfaCyrillic.ui("Internet bilan bog'lanib bo'lmadi");
                    }
                    final Card fc = card;
                    final String fe = error;
                    AndroidUtilities.runOnUIThread(() -> {
                        if (fc != null) {
                            long me = UserConfig.getInstance(account).getClientUserId();
                            cache.put(me, fc.hidden ? new Card() : fc);   // hammaga ko'rinadigani
                            cacheTime.put(me, System.currentTimeMillis());
                            rememberOwn(account, fc);                     // egasiga — haqiqiy holicha
                        }
                        cb.done(fc, fe);
                    });
                });
    }

    /** Token bilan so'rov natijasi (fon oqimida o'qiladi, UI oqimida qaytadi). */
    private interface Authed {
        void done(Response r, String error);
    }

    /**
     * Egasi nomidan so'rov: token yo'q yoki eskirgan (401) bo'lsa jimgina qayta tasdiqlab, bir marta takrorlaydi.
     * cb UI oqimida; r == null bo'lsa error — foydalanuvchiga ko'rsatiladigan matn.
     */
    public static boolean hasToken(int account) {
        return !TextUtils.isEmpty(prefs(account).getString(tokenKey(account), null));
    }

    private static void authed(int account, String method, String url, JSONObject body, Authed cb, boolean retry) {
        final String token = prefs(account).getString(tokenKey(account), null);
        if (TextUtils.isEmpty(token)) {
            if (!retry) {
                cb.done(null, AlfaCyrillic.ui("Tasdiqlab bo'lmadi. Birozdan keyin qayta urinib ko'ring"));
                return;
            }
            signIn(account, (c, e) -> {
                if (e != null) cb.done(null, e);
                else authed(account, method, url, body, cb, false);
            });
            return;
        }
        Utilities.externalNetworkQueue.postRunnable(() -> {
            Response res = null;
            String error = null;
            try {
                res = http(method, url, body == null ? null : body.toString(), token);
            } catch (Throwable t) {
                FileLog.e(t);
                error = AlfaCyrillic.ui("Internet bilan bog'lanib bo'lmadi");
            }
            final Response fr = res;
            final String fe = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (fr != null && fr.code == 401) {
                    prefs(account).edit().remove(tokenKey(account)).apply();
                    if (retry) {
                        // token eskirgan (120 kun) yoki boshqa qurilmalarda ko'p kirilgan: qayta tasdiqlab, bir marta takrorlaymiz
                        signIn(account, (c, e) -> {
                            if (e != null) cb.done(null, e);
                            else authed(account, method, url, body, cb, false);
                        });
                    } else {
                        cb.done(null, AlfaCyrillic.ui("Tasdiqlab bo'lmadi. Birozdan keyin qayta urinib ko'ring"));
                    }
                    return;
                }
                cb.done(fr, fe);
            });
        });
    }

    private static JSONObject cardBody(Card card, String channel) throws Exception {
        JSONObject body = new JSONObject();
        body.put("about", card.about == null ? "" : card.about);
        JSONArray arr = new JSONArray();
        for (Link l : card.links) {
            arr.put(new JSONObject().put("url", l.url).put("title", l.title == null ? "" : l.title));
        }
        body.put("links", arr);
        body.put("hidden", card.hidden);
        body.put("theme", card.theme);
        if (channel != null) body.put("u", channel);
        return body;
    }

    /** O'z sahifamni saqlaydi (token eskirgan bo'lsa bir marta qayta tasdiqlaydi). */
    public static void save(int account, Card card, Result<Card> cb) {
        save(account, null, card, cb);
    }

    /** channel != null — shu kanal sahifasini saqlaydi (egaligi avval tasdiqlangan bo'lishi kerak). */
    public static void save(int account, String channel, Card card, Result<Card> cb) {
        JSONObject body;
        try {
            body = cardBody(card, channel);
        } catch (Throwable t) {
            cb.done(null, AlfaCyrillic.ui("Saqlab bo'lmadi"));
            return;
        }
        authed(account, "POST", API + "/save", body, (r, error) -> {
            if (r == null) {
                cb.done(null, error);
                return;
            }
            if (r.code == 200 && r.json != null && r.json.optBoolean("ok")) {
                JSONObject c = r.json.optJSONObject("card");
                Card saved = c != null ? parse(c) : card;
                if (channel == null) {
                    long me = UserConfig.getInstance(account).getClientUserId();
                    cache.put(me, saved.hidden ? new Card() : saved);
                    cacheTime.put(me, System.currentTimeMillis());
                    rememberOwn(account, saved);
                } else {
                    String k = channel.toLowerCase(Locale.US);
                    channelCache.put(k, saved.hidden ? new Card() : saved);
                    channelCacheTime.put(k, System.currentTimeMillis());
                }
                cb.done(saved, null);
            } else {
                cb.done(null, errorText(r));
            }
        }, true);
    }

    // ── kanal sahifalari (alfagram.uz/<kanal>) ──

    private static final HashMap<String, Card> channelCache = new HashMap<>();
    private static final HashMap<String, Long> channelCacheTime = new HashMap<>();

    public static Card cachedChannel(String username) {
        if (username == null) return null;
        String k = username.toLowerCase(Locale.US);
        Long t = channelCacheTime.get(k);
        if (t == null || System.currentTimeMillis() - t > CACHE_MS) return null;
        Card c = channelCache.get(k);
        return c != null ? c : new Card();
    }

    /** Kanalning ochiq sahifasi (bo'sh yoki yashirin bo'lsa — bo'sh Card). */
    public static void fetchChannel(String username, Result<Card> cb) {
        final String k = username.toLowerCase(Locale.US);
        Utilities.externalNetworkQueue.postRunnable(() -> {
            String error = null;
            Card card = null;
            try {
                Response r = http("GET", API + "?u=" + Uri.encode(k), null, null);
                if (r.code == 200 && r.json != null && r.json.optBoolean("ok")) {
                    JSONObject c = r.json.optJSONObject("card");
                    card = c != null ? parse(c) : new Card();
                } else {
                    error = errorText(r);
                }
            } catch (Throwable t) {
                FileLog.e(t);
                error = AlfaCyrillic.ui("Internet bilan bog'lanib bo'lmadi");
            }
            final Card fc = card;
            final String fe = error;
            AndroidUtilities.runOnUIThread(() -> {
                if (fc != null) {
                    channelCache.put(k, fc);
                    channelCacheTime.put(k, System.currentTimeMillis());
                }
                cb.done(fc, fe);
            });
        });
    }

    /** Kanal egasi uchun: sahifa (yashirin/bo'sh bo'lsa ham). Egaligi tasdiqlanmagan bo'lsa error = "not_owner". */
    public static void channelMine(int account, String username, Result<Card> cb) {
        authed(account, "GET", API + "/mine?u=" + Uri.encode(username.toLowerCase(Locale.US)), null, (r, error) -> {
            if (r == null) {
                cb.done(null, error);
            } else if (r.code == 200 && r.json != null && r.json.optBoolean("ok")) {
                JSONObject c = r.json.optJSONObject("card");
                cb.done(c != null ? parse(c) : new Card(), null);
            } else if (r.code == 403) {
                cb.done(null, "not_owner");
            } else {
                cb.done(null, errorText(r));
            }
        }, true);
    }

    private static final HashSet<Long> verifying = new HashSet<>();
    private static final String PENDING = "chanpend_";

    /**
     * Kanal egaligini tasdiqlash: server bergan kodni kanal tavsifiga vaqtincha qo'shadi, server t.me sahifasidan
     * tekshiradi, keyin kod tavsifdan olib tashlanadi. Kod qo'shilgani prefs'da saqlanadi — ilova o'chib qolsa ham
     * keyingi ochilishda tozalanadi. Faqat «Kanal ma'lumotlarini o'zgartirish» huquqi borlarga.
     */
    public static void verifyChannel(int account, TLRPC.Chat chat, Result<Card> cb) {
        final String u = ChatObject.getPublicUsername(chat);
        if (u == null || !chat.creator) {
            cb.done(null, AlfaCyrillic.ui("Kanal sahifasini faqat kanal egasi tasdiqlay oladi"));
            return;
        }
        if (!verifying.add(chat.id)) {
            cb.done(null, AlfaCyrillic.ui("Tasdiqlash davom etmoqda, biroz kuting"));
            return;
        }
        final Result<Card> done = (c, e) -> {
            verifying.remove(chat.id);
            cb.done(c, e);
        };
        final String k = u.toLowerCase(Locale.US);
        JSONObject body;
        try {
            body = new JSONObject().put("u", k);
        } catch (Throwable t) {
            done.done(null, AlfaCyrillic.ui("Tasdiqlab bo'lmadi"));
            return;
        }
        // avvalgi urinishdan qolgan kod bo'lsa, avval tozalaymiz
        cleanupPending(account, chat, () -> authed(account, "POST", API + "/channel/challenge", body, (r, error) -> {
            if (r == null) {
                done.done(null, error);
                return;
            }
            final String code = r.code == 200 && r.json != null ? r.json.optString("code", "") : "";
            if (TextUtils.isEmpty(code)) {
                done.done(null, errorText(r));
                return;
            }
            // har doim yangi (serverdan) tavsif — keshdagi eski matn ustidan yozmaslik uchun
            fetchAbout(account, chat, about -> {
                if (about == null) {
                    done.done(null, AlfaCyrillic.ui("Kanal ma'lumotini olib bo'lmadi"));
                    return;
                }
                String temp = about.isEmpty() ? code : about + "\n" + code;
                if (temp.length() > 255) temp = code;   // tavsif chegarasi
                prefs(account).edit().putString(PENDING + chat.id, code + "\u0001" + about).apply();
                editAbout(account, chat, temp, ok -> {
                    if (!ok) {
                        prefs(account).edit().remove(PENDING + chat.id).apply();
                        done.done(null, AlfaCyrillic.ui("Kanal tavsifini o'zgartirib bo'lmadi"));
                        return;
                    }
                    // t.me sahifasi yangilanishiga vaqt kerak bo'lishi mumkin — bir necha marta tekshiramiz
                    tryVerify(account, chat, body, done, 0);
                });
            });
        }, true));
    }

    private static void tryVerify(int account, TLRPC.Chat chat, JSONObject body, Result<Card> cb, int attempt) {
        AndroidUtilities.runOnUIThread(() -> authed(account, "POST", API + "/channel/verify", body, (r, error) -> {
            boolean ok = r != null && r.code == 200 && r.json != null && r.json.optBoolean("ok");
            String code = r != null && r.json != null ? r.json.optString("error", "") : "";
            if (!ok && attempt < 4 && ("code_not_found".equals(code) || "fetch_failed".equals(code))) {
                tryVerify(account, chat, body, cb, attempt + 1);
                return;
            }
            // natijadan qat'i nazar kod tavsifdan olib tashlanadi
            cleanupPending(account, chat, null);
            if (r == null) {
                cb.done(null, error);
            } else if (ok) {
                JSONObject c = r.json.optJSONObject("card");
                cb.done(c != null ? parse(c) : new Card(), null);
            } else {
                cb.done(null, errorText(r));
            }
        }, true), attempt == 0 ? 2000 : 3500);
    }

    /** Ilova ochilganda: o'chib qolgan urinishlardan qolgan kodlarni kanal tavsiflaridan tozalaydi. */
    private static void cleanupAllPending(int account) {
        MessagesController mc = MessagesController.getInstance(account);
        for (String key : new ArrayList<>(prefs(account).getAll().keySet())) {
            if (!key.startsWith(PENDING)) continue;
            try {
                TLRPC.Chat c = mc.getChat(Long.parseLong(key.substring(PENDING.length())));
                // hozir tasdiqlanayotgan kanalning kodi o'chirilmasin (server hali tekshirmagan)
                if (c != null && !verifying.contains(c.id)) cleanupPending(account, c, null);
            } catch (Throwable ignore) {
            }
        }
    }

    /** Saqlangan kod bo'lsa, uni hozirgi tavsifdan olib tashlaydi (3 marta urinadi). then — har holda chaqiriladi. */
    private static void cleanupPending(int account, TLRPC.Chat chat, Runnable then) {
        String v = prefs(account).getString(PENDING + chat.id, null);
        if (v == null) {
            if (then != null) then.run();
            return;
        }
        int sep = v.indexOf('\u0001');
        final String code = sep < 0 ? v : v.substring(0, sep);
        final String original = sep < 0 ? "" : v.substring(sep + 1);
        restoreAbout(account, chat, code, original, 0, then);
    }

    private static void restoreAbout(int account, TLRPC.Chat chat, String code, String original, int attempt, Runnable then) {
        fetchAbout(account, chat, current -> {
            if (current == null) {
                retryRestore(account, chat, code, original, attempt, then);
                return;
            }
            String clean;
            if (current.equals(code)) {
                clean = original;    // tavsif uzun bo'lgani uchun butunlay kod bilan almashtirilgan edi
            } else {
                clean = current.replace("\n" + code, "").replace(code, "");
            }
            if (clean.equals(current)) {
                prefs(account).edit().remove(PENDING + chat.id).apply();
                if (then != null) then.run();
                return;
            }
            editAbout(account, chat, clean, ok -> {
                if (ok) {
                    prefs(account).edit().remove(PENDING + chat.id).apply();
                    TLRPC.ChatFull full = MessagesController.getInstance(account).getChatFull(chat.id);
                    if (full != null) full.about = clean;
                    if (then != null) then.run();
                } else {
                    retryRestore(account, chat, code, original, attempt, then);
                }
            });
        });
    }

    private static void retryRestore(int account, TLRPC.Chat chat, String code, String original, int attempt, Runnable then) {
        if (attempt < 2) {
            AndroidUtilities.runOnUIThread(() -> restoreAbout(account, chat, code, original, attempt + 1, then), 3000);
        } else if (then != null) {
            then.run();   // keyingi ochilishda yana urinamiz (kod prefs'da qoladi)
        }
    }

    private static void fetchAbout(int account, TLRPC.Chat chat, Utilities.Callback<String> cb) {
        MessagesController mc = MessagesController.getInstance(account);
        TLRPC.TL_channels_getFullChannel req = new TLRPC.TL_channels_getFullChannel();
        req.channel = mc.getInputChannel(chat.id);
        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            if (res instanceof TLRPC.TL_messages_chatFull && ((TLRPC.TL_messages_chatFull) res).full_chat != null) {
                String a = ((TLRPC.TL_messages_chatFull) res).full_chat.about;
                cb.run(a == null ? "" : a);
            } else {
                cb.run(null);
            }
        }));
    }

    private static void editAbout(int account, TLRPC.Chat chat, String about, Utilities.Callback<Boolean> done) {
        TLRPC.TL_messages_editChatAbout req = new TLRPC.TL_messages_editChatAbout();
        req.peer = MessagesController.getInputPeer(chat);
        req.about = about;
        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() ->
                done.run(err == null || "CHAT_ABOUT_NOT_MODIFIED".equals(err.text))));
    }

    // ── statistika ──

    public static class Stats {
        public int weekViews, weekClicks, totalViews, totalClicks;
        public final ArrayList<int[]> days = new ArrayList<>();      // {views, clicks}, eskidan yangiga (30 kun)
        public final ArrayList<String> dayNames = new ArrayList<>();
        public final java.util.LinkedHashMap<String, Integer> linkClicks = new java.util.LinkedHashMap<>();   // kartochkadagi tartibda
    }

    /** Egasi uchun ko'rishlar statistikasi (channel != null — kanal sahifasi). */
    public static void stats(int account, String channel, Result<Stats> cb) {
        String url = API + "/stats" + (channel != null ? "?u=" + Uri.encode(channel.toLowerCase(Locale.US)) : "");
        authed(account, "GET", url, null, (r, error) -> {
            if (r == null) {
                cb.done(null, error);
                return;
            }
            if (r.code != 200 || r.json == null || !r.json.optBoolean("ok")) {
                cb.done(null, errorText(r));
                return;
            }
            Stats s = new Stats();
            s.weekViews = r.json.optInt("week_views");
            s.weekClicks = r.json.optInt("week_clicks");
            s.totalViews = r.json.optInt("total_views");
            s.totalClicks = r.json.optInt("total_clicks");
            JSONArray days = r.json.optJSONArray("days");
            for (int i = 0; days != null && i < days.length(); i++) {
                JSONObject d = days.optJSONObject(i);
                if (d == null) continue;
                s.days.add(new int[]{d.optInt("views"), d.optInt("clicks")});
                s.dayNames.add(d.optString("d", ""));
            }
            JSONArray links = r.json.optJSONArray("links");
            for (int i = 0; links != null && i < links.length(); i++) {
                JSONObject l = links.optJSONObject(i);
                if (l != null) s.linkClicks.put(l.optString("url", ""), l.optInt("clicks"));
            }
            cb.done(s, null);
        }, true);
    }

    /** Ko'rish/bosishni hisoblaydi (egasi o'zini sanamaydi; javob kutilmaydi). */
    public static void countView(long uid, String channel) {
        beacon("/view", uid, channel, null);
    }

    public static void countClick(long uid, String channel, String url) {
        beacon("/click", uid, channel, url);
    }

    private static void beacon(String path, long uid, String channel, String url) {
        Utilities.externalNetworkQueue.postRunnable(() -> {
            try {
                JSONObject b = new JSONObject();
                if (channel != null) b.put("u", channel.toLowerCase(Locale.US));
                else b.put("uid", uid);
                if (url != null) b.put("url", url);
                http("POST", API + path, b.toString(), null);
            } catch (Throwable ignore) {
            }
        });
    }

    private static final HashMap<Long, Card> own = new HashMap<>();

    private static void rememberOwn(int account, Card c) {
        own.put(UserConfig.getInstance(account).getClientUserId(), c);
        prefs(account).edit().putBoolean(tokenKey(account) + "_h", c.hidden).apply();
    }

    /** O'z sahifam (yashirin bo'lsa ham), shu sessiyada tasdiqlangan bo'lsa; aks holda null. */
    public static Card ownCard(int account) {
        return own.get(UserConfig.getInstance(account).getClientUserId());
    }

    /** O'z sahifam yashirinmi (oxirgi tasdiqlash/saqlashdagi holat). */
    public static boolean ownHidden(int account) {
        Card c = ownCard(account);
        return c != null ? c.hidden : prefs(account).getBoolean(tokenKey(account) + "_h", false);
    }

    private static final HashSet<Integer> refreshed = new HashSet<>();

    /**
     * Sahifasi bor egasi uchun username bog'lanishini yangilab turadi: username o'zgarsa yoki 7 kun o'tsa, jimgina
     * qayta tasdiqlaydi. Sayt 60 kun yangilanmagan bog'lanishni ko'rsatmaydi (username boshqa odamga o'tgan bo'lishi
     * mumkin). Sahifa ochmaganlar uchun hech narsa qilmaydi (token yo'q).
     */
    public static void maybeRefresh(int account) {
        if (!UserConfig.getInstance(account).isClientActivated() || !refreshed.add(account)) return;
        AndroidUtilities.runOnUIThread(() -> cleanupAllPending(account), 8000);
        SharedPreferences p = prefs(account);
        String key = tokenKey(account);
        if (TextUtils.isEmpty(p.getString(key, null))) return;
        TLRPC.User self = UserConfig.getInstance(account).getCurrentUser();
        String now = self == null || self.username == null ? "" : self.username.toLowerCase(Locale.US);
        boolean changed = !now.equals(p.getString(key + "_u", ""));
        boolean old = System.currentTimeMillis() - p.getLong(key + "_t", 0) > 7L * 24 * 60 * 60 * 1000;
        if (changed || old) {
            signIn(account, (c, e) -> {
                if (e != null) refreshed.remove(account);   // keyingi safar yana urinadi
            });
        }
    }

    // ── yordamchilar ──

    /** "https://alfagram.uz/#tgWebAppData=query_id%3D...&tgWebAppVersion=..." → initData */
    static String initDataFromUrl(String url) {
        if (url == null) return null;
        int hash = url.indexOf('#');
        if (hash < 0) return null;
        String frag = url.substring(hash + 1);
        for (String part : frag.split("&")) {
            if (part.startsWith("tgWebAppData=")) {
                try {
                    String v = java.net.URLDecoder.decode(part.substring("tgWebAppData=".length()), "UTF-8");
                    return v.contains("hash=") ? v : null;
                } catch (Throwable t) {
                    return null;
                }
            }
        }
        return null;
    }

    static Card parse(JSONObject o) {
        Card c = new Card();
        c.about = o.isNull("about") ? "" : o.optString("about", ""); // null → "null" matni chiqmasin
        c.hidden = o.optBoolean("hidden", false);
        c.theme = Math.max(0, Math.min(AlfaCardStyle.THEMES.length - 1, o.optInt("theme", 0)));
        c.updated = o.optLong("updated", 0);
        JSONArray arr = o.optJSONArray("links");
        if (arr != null) {
            for (int i = 0; i < arr.length() && i < MAX_LINKS; i++) {
                JSONObject l = arr.optJSONObject(i);
                if (l == null) continue;
                Link link = new Link();
                link.url = l.optString("url", "");
                link.title = l.optString("title", "");
                link.kind = l.optString("kind", "web");
                link.label = l.optString("label", link.url);
                if (!TextUtils.isEmpty(link.url)) c.links.add(link);
            }
        }
        return c;
    }

    /** Havola turi nomi (ro'yxatda ko'rsatish uchun). */
    public static String kindName(String kind) {
        if (kind == null) return AlfaCyrillic.ui("Sayt");
        switch (kind) {
            case "youtube": return "YouTube";
            case "instagram": return "Instagram";
            case "tiktok": return "TikTok";
            case "telegram": return "Telegram";
            case "facebook": return "Facebook";
            case "x": return "X";
            case "github": return "GitHub";
            case "linkedin": return "LinkedIn";
            case "behance": return "Behance";
            case "dribbble": return "Dribbble";
            case "threads": return "Threads";
            case "spotify": return "Spotify";
            case "alfagram": return "AlfaGram";
            default: return AlfaCyrillic.ui("Sayt");
        }
    }

    /** Havola turi rangi (doira foni). */
    public static int kindColor(String kind) {
        if (kind == null) return 0xFF6C7A89;
        switch (kind) {
            case "youtube": return 0xFFE53935;
            case "instagram": return 0xFFD6249F;
            case "tiktok": return 0xFF111111;
            case "telegram": return 0xFF2AABEE;
            case "facebook": return 0xFF1877F2;
            case "x": return 0xFF222222;
            case "github": return 0xFF333333;
            case "linkedin": return 0xFF0A66C2;
            case "behance": return 0xFF1769FF;
            case "dribbble": return 0xFFEA4C89;
            case "threads": return 0xFF000000;
            case "spotify": return 0xFF1DB954;
            case "alfagram": return 0xFF3D7BF4;
            default: return 0xFF6C7A89;
        }
    }

    /** Foydalanuvchi kiritgan havolani tekshiradi (server ham tekshiradi). null — yaroqsiz. */
    public static String normalizeUrl(String s) {
        if (s == null) return null;
        s = s.trim();
        if (s.isEmpty() || s.length() > 300 || s.matches(".*\\s.*")) return null;
        if (s.startsWith("@") && USERNAME.matcher(s.substring(1)).matches()) {
            s = "https://t.me/" + s.substring(1);
        }
        if (!s.matches("(?i)^[a-z][a-z0-9+.-]*://.*")) {
            s = "https://" + s;
        }
        try {
            Uri u = Uri.parse(s);
            String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase(Locale.US);
            String host = u.getHost();
            if (!scheme.equals("http") && !scheme.equals("https")) return null;
            if (host == null || !host.contains(".") || !host.matches("(?i)^[a-z0-9.-]+$") || u.getUserInfo() != null) return null;
            if (host.matches("^[0-9.]+$")) return null;
            return stripTracking(u, s);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Ulashishda qo'shiladigan kuzatuv parametrlarini olib tashlaydi (igsh, utm_*, si, fbclid…). Qolgan qism o'zgarmaydi. */
    private static String stripTracking(Uri u, String s) {
        try {
            String q = u.getEncodedQuery();
            if (q == null || q.isEmpty()) return s;
            String host = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.US);
            StringBuilder keep = new StringBuilder();
            boolean dropped = false;
            for (String pair : q.split("&")) {
                if (pair.isEmpty()) continue;
                int eq = pair.indexOf('=');
                String name = Uri.decode(eq < 0 ? pair : pair.substring(0, eq));
                if (isTracking(name, host)) {
                    dropped = true;
                    continue;
                }
                if (keep.length() > 0) keep.append('&');
                keep.append(pair);
            }
            if (!dropped) return s;
            int qi = s.indexOf('?');
            if (qi < 0) return s;
            int hi = s.indexOf('#', qi);
            String frag = hi < 0 ? "" : s.substring(hi);
            return s.substring(0, qi) + (keep.length() > 0 ? "?" + keep : "") + frag;
        } catch (Throwable t) {
            return s;
        }
    }

    private static boolean isTracking(String n, String host) {
        String k = n.toLowerCase(Locale.US);
        if (k.startsWith("utm_") || k.equals("fbclid") || k.equals("gclid") || k.equals("yclid")) return true;
        if (host.endsWith("instagram.com")) return k.equals("igsh") || k.equals("igshid");
        if (host.endsWith("youtube.com") || host.equals("youtu.be")) return k.equals("si") || k.equals("feature") || k.equals("pp");
        if (host.endsWith("spotify.com")) return k.equals("si");
        if (host.endsWith("tiktok.com")) return k.equals("_t") || k.equals("_r") || k.equals("is_from_webapp") || k.equals("sender_device");
        return false;
    }

    private static class Response {
        int code;
        JSONObject json;
    }

    /**
     * alfagram.uz sertifikati Let's Encrypt (ISRG Root X1) zanjirida. Android 7.0 va undan eskisida bu ildiz
     * tizimda yo'q, shuning uchun faqat o'sha qurilmalarda tizim ildizlariga ISRG Root X1 qo'shib tekshiramiz.
     */
    private static final String ISRG_ROOT_X1 =
            "MIIFazCCA1OgAwIBAgIRAIIQz7DSQONZRGPgu2OCiwAwDQYJKoZIhvcNAQELBQAwTzELMAkGA1UEBhMCVVMxKTAnBgNVBAoTIElu" +
            "dGVybmV0IFNlY3VyaXR5IFJlc2VhcmNoIEdyb3VwMRUwEwYDVQQDEwxJU1JHIFJvb3QgWDEwHhcNMTUwNjA0MTEwNDM4WhcNMzUw" +
            "NjA0MTEwNDM4WjBPMQswCQYDVQQGEwJVUzEpMCcGA1UEChMgSW50ZXJuZXQgU2VjdXJpdHkgUmVzZWFyY2ggR3JvdXAxFTATBgNV" +
            "BAMTDElTUkcgUm9vdCBYMTCCAiIwDQYJKoZIhvcNAQEBBQADggIPADCCAgoCggIBAK3oJHP0FDfzm54rVygch77ct984kIxuPOZX" +
            "oHj3dcKi/vVqbvYATyjb3miGbESTtrFj/RQSa78f0uoxmyF+0TM8ukj13Xnfs7j/EvEhmkvBioZxaUpmZmyPfjxwv60pIgbz5MDm" +
            "gK7iS4+3mX6UA5/TR5d8mUgjU+g4rk8Kb4Mu0UlXjIB0ttov0DiNewNwIRt18jA8+o+u3dpjq+sWT8KOEUt+zwvo/7V3LvSye0rg" +
            "TBIlDHCNAymg4VMk7BPZ7hm/ELNKjD+Jo2FR3qyHB5T0Y3HsLuJvW5iB4YlcNHlsdu87kGJ55tukmi8mxdAQ4Q7e2RCOFvu396j3" +
            "x+UCB5iPNgiV5+I3lg02dZ77DnKxHZu8A/lJBdiB3QW0KtZB6awBdpUKD9jf1b0SHzUvKBds0pjBqAlkd25HN7rOrFleaJ1/ctaJ" +
            "xQZBKT5ZPt0m9STJEadao0xAH0ahmbWnOlFuhjuefXKnEgV4We0+UXgVCwOPjdAvBbI+e0ocS3MFEvzG6uBQE3xDk3SzynTnjh8B" +
            "CNAw1FtxNrQHusEwMFxIt4I7mKZ9YIqioymCzLq9gwQbooMDQaHWBfEbwrbwqHyGO0aoSCqI3Haadr8faqU9GY/rOPNk3sgrDQoo" +
            "//fb4hVC1CLQJ13hef4Y53CIrU7m2Ys6xt0nUW7/vGT1M0NPAgMBAAGjQjBAMA4GA1UdDwEB/wQEAwIBBjAPBgNVHRMBAf8EBTAD" +
            "AQH/MB0GA1UdDgQWBBR5tFnme7bl5AFzgAiIyBpY9umbbjANBgkqhkiG9w0BAQsFAAOCAgEAVR9YqbyyqFDQDLHYGmkgJykIrGF1" +
            "XIpu+ILlaS/V9lZLubhzEFnTIZd+50xx+7LSYK05qAvqFyFWhfFQDlnrzuBZ6brJFe+GnY+EgPbk6ZGQ3BebYhtF8GaV0nxvwuo7" +
            "7x/Py9auJ/GpsMiu/X1+mvoiBOv/2X/qkSsisRcOj/KKNFtY2PwByVS5uCbMiogziUwthDyC3+6WVwW6LLv3xLfHTjuCvjHIInNz" +
            "ktHCgKQ5ORAzI4JMPJ+GslWYHb4phowim57iaztXOoJwTdwJx4nLCgdNbOhdjsnvzqvHu7UrTkXWStAmzOVyyghqpZXjFaH3pO3J" +
            "LF+l+/+sKAIuvtd7u+Nxe5AW0wdeRlN8NwdCjNPElpzVmbUq4JUagEiuTDkHzsxHpFKVK7q4+63SM1N95R1NbdWhscdCb+ZAJzVc" +
            "oyi3B43njTOQ5yOf+1CceWxG1bQVs5ZufpsMljq4Ui0/1lvh+wjChP4kqKOJ2qxq4RgqsahDYVvTH9w7jXbyLeiNdd8XM2w9U/t7" +
            "y0Ff/9yi0GE44Za4rF2LN9d11TPAmRGunUHBcnWEvgJBQl9nJEiU0Zsnvgc/ubhPgXRR4Xq37Z0j4r7g1SgEEzwxA57demyPxgcY" +
            "xn/eR44/KJ4EBs+lVDR3veyJm+kXQ99b21/+jh5Xos1AnX5iItreGCc=";
    private static SSLSocketFactory legacySsl;

    private static synchronized SSLSocketFactory legacySslFactory() throws Exception {
        if (legacySsl != null) return legacySsl;
        TrustManagerFactory sys = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        sys.init((KeyStore) null);
        final X509TrustManager system = (X509TrustManager) sys.getTrustManagers()[0];
        KeyStore ks = KeyStore.getInstance(KeyStore.getDefaultType());
        ks.load(null, null);
        byte[] der = android.util.Base64.decode(ISRG_ROOT_X1, android.util.Base64.DEFAULT);
        ks.setCertificateEntry("isrgx1", CertificateFactory.getInstance("X.509").generateCertificate(new java.io.ByteArrayInputStream(der)));
        TrustManagerFactory own = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        own.init(ks);
        final X509TrustManager isrg = (X509TrustManager) own.getTrustManagers()[0];
        X509TrustManager both = new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
                system.checkClientTrusted(chain, authType);
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
                try {
                    system.checkServerTrusted(chain, authType);
                } catch (CertificateException e) {
                    isrg.checkServerTrusted(chain, authType);   // xost nomini HttpsURLConnection o'zi tekshiradi
                }
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return system.getAcceptedIssuers();
            }
        };
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(null, new TrustManager[]{both}, null);
        return legacySsl = ctx.getSocketFactory();
    }

    private static Response http(String method, String url, String body, String token) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        if (android.os.Build.VERSION.SDK_INT < 25 && c instanceof HttpsURLConnection) {
            ((HttpsURLConnection) c).setSSLSocketFactory(legacySslFactory());
        }
        try {
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setRequestMethod(method);
            c.setRequestProperty("User-Agent", "AlfaGram");
            c.setRequestProperty("Accept", "application/json");
            if (token != null) c.setRequestProperty("X-Card-Token", token);
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream os = c.getOutputStream()) {
                    os.write(body.getBytes(StandardCharsets.UTF_8));
                }
            }
            Response r = new Response();
            r.code = c.getResponseCode();
            InputStream is = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (is != null) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                int total = 0;
                while ((n = is.read(buf)) > 0 && total < 256 * 1024) {
                    bos.write(buf, 0, n);
                    total += n;
                }
                is.close();
                try {
                    r.json = new JSONObject(bos.toString("UTF-8"));
                } catch (Throwable ignore) {
                }
            }
            return r;
        } finally {
            c.disconnect();
        }
    }

    private static String errorText(Response r) {
        String code = r != null && r.json != null ? r.json.optString("error", "") : "";
        switch (code) {
            case "bad_url": return AlfaCyrillic.ui("Havolalardan biri noto'g'ri");
            case "not_owner": return AlfaCyrillic.ui("Bu kanal sahifasini o'zgartirishga ruxsat yo'q");
            case "code_not_found": return AlfaCyrillic.ui("Kanal tavsifida kod topilmadi. Birozdan keyin qayta urinib ko'ring");
            case "not_channel": return AlfaCyrillic.ui("Bu ochiq kanal yoki guruh emas");
            case "expired": return AlfaCyrillic.ui("Kod eskirdi. Qayta urinib ko'ring");
            case "fetch_failed": return AlfaCyrillic.ui("Kanal sahifasini tekshirib bo'lmadi. Birozdan keyin qayta urinib ko'ring");
            case "too_many_links": return AlfaCyrillic.ui("Havolalar juda ko'p");
            case "rate_limited": return AlfaCyrillic.ui("Juda ko'p urinish. Birozdan keyin qayta urinib ko'ring");
            case "bad_init_data":
            case "unauthorized": return AlfaCyrillic.ui("Tasdiqlab bo'lmadi. Birozdan keyin qayta urinib ko'ring");
            default: return AlfaCyrillic.ui("Server xatosi. Birozdan keyin qayta urinib ko'ring");
        }
    }
}
