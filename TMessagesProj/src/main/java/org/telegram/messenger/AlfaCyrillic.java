package org.telegram.messenger;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AlfaGram — o'zbek lotin ↔ kirill o'giruvchi.
 * Interfeys satrlari (til yuklanganda) va xabar matnlari uchun ishlatiladi.
 * Format belgilari (%1$s, %d), teglar, havolalar va @username o'zgarmaydi.
 */
public class AlfaCyrillic {

    /** O'girilmaydigan bo'laklar: format belgilari, teglar, {..}, havolalar, @nik, un1/un2, brend nomi. */
    private static final Pattern PROTECTED = Pattern.compile(
            "%%|%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[a-zA-Z]|<[^>]*>|\\{[^}]*\\}|(https?|tg)://\\S+|@\\w+|\\bun\\d\\b|AlfaGram|\\b(Ghost|PIN|TTL|ID|Premium|Stars|Business|Android|iOS|Wi-?Fi|Enter|QR|APK|SMS|PDF|URL)\\b");

    private static final String APOS = "'‘’ʻʼ`";

    /** Interfeys kirillda ko'rsatilsinmi (LocaleController AlfaFeatures.loadPrefs'dan oldin ham chaqiradi). */
    public static boolean isUiEnabled() {
        try {
            return ApplicationLoader.applicationContext
                    .getSharedPreferences("alfa_features", 0).getBoolean("cyrillicUi", false);
        } catch (Throwable ignore) {
            return false;
        }
    }

    /**
     * AlfaGram'ning o'z (kodda yozilgan) matnlari uchun.
     * Ilova tili o'zbekcha bo'lmasa — ruscha/inglizcha tarjima (AlfaI18n), aks holda
     * kirill yoki yangi lotin yoqilgan bo'lsa o'giradi.
     */
    public static String ui(String s) {
        if (s == null) return null;
        int lang = AlfaI18n.mode();
        if (lang != AlfaI18n.UZ) return AlfaI18n.translate(s, null, lang);
        if (AlfaFeatures.cyrillicUi) return toCyrillic(s);
        if (AlfaFeatures.newLatinUi) return toNewLatin(s);
        return latinTypography(s);
    }

    /**
     * O'zbek lotin matnida tutuq belgilarini Telegram o'zbekcha tarjimasidagi kabi yozish:
     * o' g' → o‘ g‘ (U+2018), harflar orasidagi boshqa ' → ʼ (U+02BC). Bir ekranda ikki xil yozuv bo'lmasin.
     */
    public static String latinTypography(String s) {
        if (s == null || s.indexOf('\'') < 0) return s;
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0, n = s.length(); i < n; i++) {
            char c = s.charAt(i);
            if (c == '\'' && i > 0) {
                char p = s.charAt(i - 1);
                char nx = i + 1 < n ? s.charAt(i + 1) : ' ';
                if (Character.isLetter(p)) {
                    boolean og = p == 'o' || p == 'O' || p == 'g' || p == 'G';
                    // o'/g' — so'z o'rtasida yoki oxirida (masalan «o'qildi», «sh, ch, o', g'»)
                    if (og && (i < 2 || !Character.isLetter(s.charAt(i - 2)) || Character.isLetter(nx))) {
                        b.append('ʻ'); // ʻ — rasmiy o'zbek lotin belgisi (Telegram tarjimasida ham)
                        continue;
                    }
                    if (Character.isLetter(nx)) {
                        b.append('ʼ'); // ʼ — tutuq belgisi
                        continue;
                    }
                }
            }
            b.append(c);
        }
        return b.toString();
    }

    /** Kontekstli variant: bir xil o'zbekcha so'z turli joyda turlicha tarjima qilinishi kerak bo'lsa (lug'atda "ctx::matn"). */
    public static String ui(String s, String ctx) {
        if (s == null) return null;
        int lang = AlfaI18n.mode();
        if (lang != AlfaI18n.UZ) return AlfaI18n.translate(s, ctx, lang);
        return ui(s);
    }

    /** Format satri tarjima qilinib, keyin argumentlar qo'yiladi: ui("%1$s ta xabar", n). */
    public static String uiFormat(String format, Object... args) {
        String f = ui(format);
        try {
            return String.format(f, args);
        } catch (Throwable ignore) {
            try {
                return String.format(format, args);
            } catch (Throwable ignore2) {
                return f;
            }
        }
    }

    /** Til yuklanayotganda (AlfaFeatures hali o'qilmagan bo'lishi mumkin) — to'g'ridan-to'g'ri sozlamadan. */
    public static boolean isNewLatinUiEnabled() {
        try {
            return ApplicationLoader.applicationContext
                    .getSharedPreferences("alfa_features", 0).getBoolean("newLatinUi", false);
        } catch (Throwable ignore) {
            return false;
        }
    }

    /**
     * Xabar matnida o'girilmaydigan bo'laklar: havolalar (http/www/domen), email, @nik, /buyruq, #teg, $teg.
     * (Interfeys uchun PROTECTED dagi printf/teg/brend qoidalari bu yerda yo'q — "50% chegirma" buzilmasin.)
     */
    private static final Pattern MSG_PROTECTED = Pattern.compile(
            "(https?|tg)://\\S+"
            + "|\\bwww\\.\\S+"
            + "|[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+"
            + "|@\\w+"
            + "|(?<![\\w/])[/#$][A-Za-z_]\\w*(@\\w+)?"
            + "|\\b[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}/\\S*"
            + "|(?i:\\b[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.(com|uz|ru|org|net|io|me|app|dev|info|tv|co|edu|gov|xyz|site|online|shop|store|pro|kz|tj|kg|tm|us|uk|de|tr|ly|gg|link|page|ai|be|su|by|cc|ph|gl|gle|fm|to|so|tk|ws|in|eu|biz|club|top|live|news|blog|tech|cloud|games|space|world|one|art)\\b(/\\S*)?)");

    /** Xabar matni uchun: inglizcha so'z almashtirishlarsiz, faqat xabarga mos himoya bilan. */
    private static String convertMessageText(String s, boolean cyr) {
        if (s == null || s.isEmpty()) return s;
        StringBuilder out = new StringBuilder(s.length());
        Matcher m = MSG_PROTECTED.matcher(s);
        int last = 0;
        while (m.find()) {
            String chunk = s.substring(last, m.start());
            out.append(cyr ? latinChunkToCyrillic(chunk) : newLatinChunk(chunk));
            out.append(m.group());
            last = m.end();
        }
        String tail = s.substring(last);
        out.append(cyr ? latinChunkToCyrillic(tail) : newLatinChunk(tail));
        return out.toString();
    }

    private static org.telegram.tgnet.TLRPC.MessageEntity cloneEntity(org.telegram.tgnet.TLRPC.MessageEntity e) {
        try {
            org.telegram.tgnet.SerializedData d = new org.telegram.tgnet.SerializedData(e.getObjectSize());
            e.serializeToStream(d);
            org.telegram.tgnet.SerializedData r = new org.telegram.tgnet.SerializedData(d.toByteArray());
            org.telegram.tgnet.TLRPC.MessageEntity c = org.telegram.tgnet.TLRPC.MessageEntity.TLdeserialize(r, r.readInt32(false), false);
            d.cleanup();
            r.cleanup();
            return c;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Yuboriladigan matnni (rasm izohi ham) yoqilgan alifboga o'giradi: kirill yoki yangi lotin.
     * Formatlash (iqtibos, qalin, premium emoji va h.k.) saqlanadi — entitylar NUSXALANIB yangi matnga moslanadi
     * (asl xabar / natija obyektlari o'zgarmaydi). Kod, havola, mention, teg, buyruq, email, telefon ichi o'zgarmaydi.
     * Himoyalanmagan matn bir butun o'giriladi (formatlash chegarasi "sh", "o'" kabi harflarni bo'lib yubormaydi).
     * O'girish o'chiq bo'lsa yoki xato bo'lsa matn o'zgarishsiz qaytadi.
     */
    public static String convertOutgoing(String text, java.util.ArrayList<org.telegram.tgnet.TLRPC.MessageEntity> entities) {
        final boolean cyr = AlfaFeatures.sendCyrillic;
        if (!(cyr || AlfaFeatures.sendNewLatin) || text == null || text.isEmpty() || !hasLatinLetters(text)) {
            return text;
        }
        try {
            final int n = text.length();
            boolean[] keep = new boolean[n];
            java.util.TreeSet<Integer> cuts = new java.util.TreeSet<>();
            cuts.add(0);
            cuts.add(n);
            if (entities != null) {
                for (org.telegram.tgnet.TLRPC.MessageEntity e : entities) {
                    if (e == null) continue;
                    int st = Math.max(0, Math.min(n, e.offset));
                    int en = Math.max(st, Math.min(n, e.offset + e.length));
                    cuts.add(st);
                    cuts.add(en);
                    if (isProtectedEntity(e)) {
                        for (int i = st; i < en; i++) keep[i] = true;
                    }
                }
            }
            HashMap<Integer, Integer> map = new HashMap<>();
            StringBuilder out = new StringBuilder(n);
            int runStart = 0;
            while (runStart < n) {
                int runEnd = runStart + 1;
                while (runEnd < n && keep[runEnd] == keep[runStart]) runEnd++;
                final int base = out.length();
                if (keep[runStart]) {
                    out.append(text, runStart, runEnd);
                    for (Integer c : cuts.subSet(runStart, true, runEnd, false)) {
                        map.put(c, base + (c - runStart));
                    }
                } else {
                    String run = text.substring(runStart, runEnd);
                    String conv = convertMessageText(run, cyr);
                    out.append(conv);
                    int prevMapped = base;
                    for (Integer c : cuts.subSet(runStart, true, runEnd, false)) {
                        int mapped = c == runStart ? base
                                : base + convertMessageText(text.substring(runStart, c), cyr).length();
                        mapped = Math.max(prevMapped, Math.min(base + conv.length(), mapped));
                        map.put(c, mapped);
                        prevMapped = mapped;
                    }
                }
                runStart = runEnd;
            }
            map.put(n, out.length());
            if (entities != null) {
                for (int i = 0; i < entities.size(); i++) {
                    org.telegram.tgnet.TLRPC.MessageEntity e = entities.get(i);
                    if (e == null) continue;
                    int st = Math.max(0, Math.min(n, e.offset));
                    int en = Math.max(st, Math.min(n, e.offset + e.length));
                    Integer ns = map.get(st), ne = map.get(en);
                    if (ns == null || ne == null) continue;
                    if (ns == e.offset && ne - ns == e.length) continue;
                    org.telegram.tgnet.TLRPC.MessageEntity c = cloneEntity(e);
                    if (c == null) {
                        return text; // nusxa bo'lmasa — umuman o'girmaymiz (formatlash buzilmasin)
                    }
                    c.offset = ns;
                    c.length = ne - ns;
                    entities.set(i, c);
                }
            }
            return out.toString();
        } catch (Throwable t) {
            return text;
        }
    }

    private static boolean isProtectedEntity(org.telegram.tgnet.TLRPC.MessageEntity e) {
        return e instanceof org.telegram.tgnet.TLRPC.TL_messageEntityCode
                || e instanceof org.telegram.tgnet.TLRPC.TL_messageEntityPre
                || e instanceof org.telegram.tgnet.TLRPC.TL_messageEntityUrl
                || e instanceof org.telegram.tgnet.TLRPC.TL_messageEntityMention
                || e instanceof org.telegram.tgnet.TLRPC.TL_messageEntityMentionName
                || e instanceof org.telegram.tgnet.TLRPC.TL_inputMessageEntityMentionName
                || e instanceof org.telegram.tgnet.TLRPC.TL_messageEntityHashtag
                || e instanceof org.telegram.tgnet.TLRPC.TL_messageEntityCashtag
                || e instanceof org.telegram.tgnet.TLRPC.TL_messageEntityBotCommand
                || e instanceof org.telegram.tgnet.TLRPC.TL_messageEntityEmail
                || e instanceof org.telegram.tgnet.TLRPC.TL_messageEntityPhone
                || e instanceof org.telegram.tgnet.TLRPC.TL_messageEntityBankCard
                || e instanceof org.telegram.tgnet.TLRPC.TL_messageEntityCustomEmoji;
    }

    // ── Yangi o'zbek lotin alifbosi: sh → ş, ch → ç, o' → ö, g' → ğ (s'h — eski ajratilgan s+h — → sh) ──

    public static String toNewLatin(String s) {
        if (s == null || s.isEmpty()) return s;
        StringBuilder out = new StringBuilder(s.length());
        Matcher m = PROTECTED.matcher(s);
        int last = 0;
        while (m.find()) {
            out.append(newLatinChunk(s.substring(last, m.start())));
            out.append(m.group());
            last = m.end();
        }
        out.append(newLatinChunk(s.substring(last)));
        return out.toString();
    }

    private static String newLatinChunk(String s) {
        StringBuilder out = new StringBuilder(s.length());
        int n = s.length();
        int i = 0;
        while (i < n) {
            char c = s.charAt(i);
            char lc = Character.toLowerCase(c);
            boolean upper = c != lc;
            char next = i + 1 < n ? s.charAt(i + 1) : 0;
            char nextLower = Character.toLowerCase(next);
            if (lc == 's' && next != 0 && isApos(next) && i + 2 < n && Character.toLowerCase(s.charAt(i + 2)) == 'h') {
                // Is'hoq: apostrof faqat s va h ni ajratgan — yangi alifboda oddiy "sh"
                out.append(c).append(s.charAt(i + 2));
                i += 3;
                continue;
            }
            if (lc == 's' && nextLower == 'h') {
                out.append(upper ? 'Ş' : 'ş');
                i += 2;
                continue;
            }
            if (lc == 'c' && nextLower == 'h') {
                out.append(upper ? 'Ç' : 'ç');
                i += 2;
                continue;
            }
            if ((lc == 'o' || lc == 'g') && next != 0 && isApos(next)) {
                if (lc == 'o') {
                    out.append(upper ? 'Ö' : 'ö');
                } else {
                    out.append(upper ? 'Ğ' : 'ğ');
                }
                i += 2;
                continue;
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }

    /** Til jadvalini yangi lotinga o'giradi (sana andozalari o'zgarmaydi). */
    public static void convertLocaleValuesNewLatin(Map<String, String> values) {
        if (values == null) return;
        try {
            for (Map.Entry<String, String> e : values.entrySet()) {
                String v = e.getValue();
                if (v != null && !v.isEmpty() && !isDatePatternKey(e.getKey())) {
                    e.setValue(toNewLatin(v));
                }
            }
        } catch (Throwable ignore) {
        }
    }

    /** Til jadvalidagi barcha qiymatlarni kirillga o'giradi (joyida). */
    public static void convertLocaleValues(Map<String, String> values) {
        if (values == null) return;
        try {
            for (Map.Entry<String, String> e : values.entrySet()) {
                String v = e.getValue();
                if (v != null && !v.isEmpty()) {
                    e.setValue(isDatePatternKey(e.getKey()) ? convertDatePattern(v) : toCyrillic(v));
                }
            }
        } catch (Throwable ignore) {
        }
    }

    /** SimpleDateFormat andozasi bo'lgan til kalitlari (HH:mm, EEE — harflari o'zgarmasligi shart). */
    private static boolean isDatePatternKey(String key) {
        if (key == null) return false;
        return key.startsWith("formatter") || key.startsWith("chatDate") || key.startsWith("chatFullDate")
                || key.startsWith("formatDateSchedule")
                || key.matches("(Send|Remind|Start|StartShort|Starts|Publish)(Today|Day|DayYear)At");
    }

    /** Andozada faqat '...' ichidagi oddiy matn o'giriladi. */
    private static String convertDatePattern(String v) {
        StringBuilder b = new StringBuilder(v.length());
        int i = 0;
        int n = v.length();
        while (i < n) {
            char c = v.charAt(i);
            if (c == '\'') {
                int end = v.indexOf('\'', i + 1);
                if (end < 0) {
                    b.append(v.substring(i));
                    break;
                }
                b.append('\'').append(toCyrillic(v.substring(i + 1, end))).append('\'');
                i = end + 1;
            } else {
                b.append(c);
                i++;
            }
        }
        return b.toString();
    }

    public static boolean hasCyrillic(CharSequence s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            Character.UnicodeBlock b = Character.UnicodeBlock.of(s.charAt(i));
            if (b == Character.UnicodeBlock.CYRILLIC) return true;
        }
        return false;
    }

    public static boolean hasLatinLetters(CharSequence s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')) return true;
        }
        return false;
    }

    // ── Lotin → Kirill ─────────────────────────────

    /** Inglizcha so'zlarning o'zbekcha talaffuzi (o'girishdan oldin): Screenshot → Skrinshot → Скриншот. */
    private static final String[][] LOANWORDS = {
            {"Screenshot", "Skrinshot"}, {"screenshot", "skrinshot"},
            {"Stories", "Storis"}, {"stories", "storis"}, {"Story", "Stori"}, {"story", "stori"},
            {"caption", "izoh"}, {"Caption", "Izoh"}, {"Recent apps", "So'nggi ilovalar"},
            {"Enter", "Enter"}, {"Debug", "Debag"}, {"compact", "kompakt"}, {"silent", "ovozsiz"},
            {"sentabr", "sentyabr"}, {"oktabr", "oktyabr"},
    };
    private static final Pattern LOANWORD_PATTERN;

    static {
        StringBuilder p = new StringBuilder("\\b(");
        for (int i = 0; i < LOANWORDS.length; i++) {
            if (i > 0) p.append('|');
            p.append(Pattern.quote(LOANWORDS[i][0]));
        }
        p.append(')');
        LOANWORD_PATTERN = Pattern.compile(p.toString());
    }

    private static String replaceLoanwords(String s) {
        Matcher m = LOANWORD_PATTERN.matcher(s);
        if (!m.find()) return s;
        StringBuffer sb = new StringBuffer();
        do {
            String w = m.group(1);
            String r = w;
            for (String[] pair : LOANWORDS) {
                if (pair[0].equals(w)) {
                    r = pair[1];
                    break;
                }
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(r));
        } while (m.find());
        m.appendTail(sb);
        return sb.toString();
    }

    public static String toCyrillic(String s) {
        if (s == null || s.isEmpty()) return s;
        s = replaceLoanwords(s);
        StringBuilder out = new StringBuilder(s.length());
        Matcher m = PROTECTED.matcher(s);
        int last = 0;
        while (m.find()) {
            out.append(latinChunkToCyrillic(s.substring(last, m.start())));
            out.append(m.group());
            last = m.end();
        }
        out.append(latinChunkToCyrillic(s.substring(last)));
        return out.toString();
    }

    private static boolean isApos(char c) {
        return APOS.indexOf(c) >= 0;
    }

    private static boolean isLatinLetter(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z');
    }

    private static boolean isVowel(char c) {
        return "aeiouAEIOU".indexOf(c) >= 0;
    }

    private static String latinChunkToCyrillic(String s) {
        StringBuilder b = new StringBuilder(s.length());
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            char next = i + 1 < n ? s.charAt(i + 1) : 0;
            char prev = i > 0 ? s.charAt(i - 1) : 0;
            boolean up = Character.isUpperCase(c);
            // ikkinchi harf ham katta bo'lsa (SH, CH) — butun so'z katta deb olinadi
            boolean wordUp = up && (next == 0 || !isLatinLetter(next) || Character.isUpperCase(next));
            char lc = Character.toLowerCase(c);
            char ln = Character.toLowerCase(next);

            if ((lc == 'o' || lc == 'g') && isApos(next)) {
                b.append(cs(lc == 'o' ? "ў" : "ғ", up));
                i++;
                continue;
            }
            // chet so'zlar: animatsiya → анимация, funksiya → функция
            if (lc == 't' && ln == 's' && s.regionMatches(true, i + 2, "iya", 0, 3)) {
                b.append(cs("ц", up));
                i++;
                continue;
            }
            if (lc == 's' && Character.toLowerCase(prev) == 'k' && s.regionMatches(true, i + 1, "iya", 0, 3)) {
                b.append(cs("ц", up));
                continue;
            }
            if (lc == 's' && ln == 'h') {
                b.append(cs("ш", up));
                i++;
                continue;
            }
            if (lc == 'c' && ln == 'h') {
                b.append(cs("ч", up));
                i++;
                continue;
            }
            // "yo'" — й + ў (Yo'q → Йўқ), "yo" birikmasi emas
            boolean yoApos = lc == 'y' && ln == 'o' && i + 2 < n && isApos(s.charAt(i + 2));
            if (lc == 'y' && !yoApos && (ln == 'o' || ln == 'u' || ln == 'a' || ln == 'e')) {
                String r = ln == 'o' ? "ё" : ln == 'u' ? "ю" : ln == 'a' ? "я" : "е";
                b.append(cs(r, up));
                i++;
                continue;
            }
            if (isApos(c)) {
                // tutuq belgisi: harflar orasida — ъ, aks holda o'zgarmaydi
                if (isLatinLetter(prev) && isLatinLetter(next)) {
                    if (isVowel(next) || isVowel(prev)) {
                        b.append('ъ');
                    }
                    // undosh oldida (Telegram'ning) — egalik qo'shimchasi, belgi tushib qoladi
                } else {
                    b.append(c);
                }
                continue;
            }
            if (lc == 'e') {
                boolean wordStart = !isLatinLetter(prev) && !isApos(prev);
                b.append(cs(wordStart || isVowel(prev) ? "э" : "е", up));
                continue;
            }
            String r = single(lc);
            if (r == null) {
                b.append(c);
            } else {
                b.append(cs(r, up || wordUp && up));
            }
        }
        return b.toString();
    }

    private static String single(char c) {
        switch (c) {
            case 'a': return "а";
            case 'b': return "б";
            case 'c': return "ц";
            case 'd': return "д";
            case 'f': return "ф";
            case 'g': return "г";
            case 'h': return "ҳ";
            case 'i': return "и";
            case 'j': return "ж";
            case 'k': return "к";
            case 'l': return "л";
            case 'm': return "м";
            case 'n': return "н";
            case 'o': return "о";
            case 'p': return "п";
            case 'q': return "қ";
            case 'r': return "р";
            case 's': return "с";
            case 't': return "т";
            case 'u': return "у";
            case 'v': return "в";
            case 'w': return "в";
            case 'x': return "х";
            case 'y': return "й";
            case 'z': return "з";
            default: return null;
        }
    }

    private static String cs(String r, boolean upper) {
        return upper ? r.toUpperCase() : r;
    }

    // ── Kirill → Lotin ─────────────────────────────

    private static final HashMap<Character, String> C2L = new HashMap<>();

    static {
        String[][] map = {
                {"а", "a"}, {"б", "b"}, {"в", "v"}, {"г", "g"}, {"д", "d"}, {"е", "e"}, {"ё", "yo"},
                {"ж", "j"}, {"з", "z"}, {"и", "i"}, {"й", "y"}, {"к", "k"}, {"л", "l"}, {"м", "m"},
                {"н", "n"}, {"о", "o"}, {"п", "p"}, {"р", "r"}, {"с", "s"}, {"т", "t"}, {"у", "u"},
                {"ф", "f"}, {"х", "x"}, {"ц", "ts"}, {"ч", "ch"}, {"ш", "sh"}, {"щ", "sh"}, {"ъ", "’"},
                {"ы", "i"}, {"ь", ""}, {"э", "e"}, {"ю", "yu"}, {"я", "ya"}, {"ў", "o‘"}, {"қ", "q"},
                {"ғ", "g‘"}, {"ҳ", "h"},
        };
        for (String[] p : map) {
            C2L.put(p[0].charAt(0), p[1]);
        }
    }

    public static String toLatin(String s) {
        if (s == null || s.isEmpty()) return s;
        StringBuilder b = new StringBuilder(s.length() + 8);
        int n = s.length();
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            char lc = Character.toLowerCase(c);
            String r = C2L.get(lc);
            if (r == null) {
                b.append(c);
                continue;
            }
            // so'z boshidagi "е" — "ye"
            if (lc == 'е') {
                char prev = i > 0 ? s.charAt(i - 1) : 0;
                if (prev == 0 || !Character.isLetter(prev)) {
                    r = "ye";
                }
            }
            if (Character.isUpperCase(c) && !r.isEmpty()) {
                char next = i + 1 < n ? s.charAt(i + 1) : 0;
                boolean wordUp = next != 0 && Character.isLetter(next) && Character.isUpperCase(next);
                r = wordUp ? r.toUpperCase() : Character.toUpperCase(r.charAt(0)) + r.substring(1);
            }
            b.append(r);
        }
        return b.toString();
    }
}
