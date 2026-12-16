package org.telegram.ui;

import android.content.Context;
import android.graphics.PorterDuff;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AlfaFeatures;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;

/**
 * AlfaGram sozlamalari — bo'limlarga ajratilgan switch-list.
 */
public class AlfaSettingsActivity extends BaseFragment {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_SWITCH = 1;
    private static final int TYPE_INFO = 2;
    private static final int TYPE_ACTION = 3;
    private static final int TYPE_HERO = 4;
    private static final int TYPE_QUICK = 5;
    private static final int TYPE_CATEGORY = 6;

    // Tezkor kafellar: kalit, nom, ikonka, gradient
    private static final String[] QUICK_KEYS = { "ghostMode", "stealthStories", "noReadReceipts" };
    private static final String[] QUICK_TITLES = { "Ghost", "Story", "O'qildi" };
    private static final int[] QUICK_ICONS = { R.drawable.alfa_ic_ghost, R.drawable.alfa_ic_stealth, R.drawable.alfa_ic_privacy };
    private static final int[][] QUICK_GRADIENTS = { { 0xFF0034B6, 0xFF2563EB }, { AlfaFeatures.BRAND_START, AlfaFeatures.BRAND_END }, { 0xFF0E7490, 0xFF1D4ED8 } };

    private ListAdapter listAdapter;

    private static class Row {
        final int type;
        final String key;
        final String title;
        final String info;
        final Runnable action;
        // TYPE_CATEGORY uchun
        int category;
        int icon;
        int color1;
        int color2;
        String value;

        static Row header(String title) { return new Row(TYPE_HEADER, null, title, null, null); }
        static Row info(String text)    { return new Row(TYPE_INFO, null, null, text, null); }
        static Row toggle(String key, String title) { return new Row(TYPE_SWITCH, key, title, null, null); }
        static Row action(String title, Runnable r) { return new Row(TYPE_ACTION, null, title, null, r); }

        private Row(int type, String key, String title, String info, Runnable action) {
            this.type = type;
            this.key = key;
            this.title = org.telegram.messenger.AlfaCyrillic.ui(title);
            this.info = org.telegram.messenger.AlfaCyrillic.ui(info);
            this.action = action;
        }
    }

    private final ArrayList<Row> rows = new ArrayList<>();

    /** AlfaGram: har bir switch ostidagi bir qatorlik izoh (iOS bilan bir xil). */
    private static String toggleSubtitle(String key) {
        if (key == null) {
            return null;
        }
        switch (key) {
            case "ghostMode": return "Onlayn, «yozyapti» va «o'qildi» yuborilmaydi";
            case "stealthStories": return "Story muallifi siz ko'rganingizni bilmaydi";
            case "noReadReceipts": return "Xabarni o'qiganingiz yuboruvchiga bildirilmaydi";
            case "hidePhoneInSettings": return "Sozlamalar tepasida raqamingiz ko'rinmaydi";
            case "blurAppInRecents": return "Ilovalar ro'yxatida AlfaGram ekrani yopiq turadi";
            case "antiDelete": return "Suhbatdosh o'chirgan xabarlar (siznikilar ham) 🗑 bilan qoladi";
            case "editHistory": return "Tahrirlangan xabarning eski matnlari saqlanadi";
            case "typingLog": return "Sizga yozib, yubormaganlar";
            case "confirmSend": return "Yuborishdan oldin tasdiq so'raladi, tasodifan ketmaydi";
            case "confirmCalls": return "Tasodifan bosib, qo'ng'iroq qilib yubormaysiz";
            case "alwaysOnline": return "Ilova yopiq bo'lsa ham hammaga «onlayn» ko'rinasiz";
            case "hideAllChatsTab": return "Kamida 2 ta jildingiz bo'lsa tepadagi «Barcha chatlar» ko'rinmaydi. Jildni bosib turib ham yashirsa bo'ladi";
            case "roundVideoBack": return "Dumaloq video old emas, orqa kamerada boshlanadi";
            case "roundVideoAsk": return "Kamera rejimiga o'tganda old yoki orqa kamerani tanlaysiz";
            case "keepSelfDestructing": return "Bir martalik rasm, video va ovoz chatda qoladi";
            case "sendByEnter": return "Klaviaturadagi Enter xabarni yuboradi";
            case "silentByDefault": return "Xabarlaringiz qabul qiluvchida tovushsiz keladi";
            case "showMessageIds": return "Xabarni bosib turganda «ID nusxalash» bandi";
            case "swipeToReply": return "Xabarni chapga surib, tez javob bering";
            case "disableStickerSuggest": return "Emoji yozganda stiker takliflari chiqmaydi";
            case "fastSendAnimation": return "Yuborish animatsiyasi qisqaroq";
            case "autoFolders": return "Shaxsiy, guruh, kanal, bot va o'qilmagan tablar";
            case "hideStories": return "Chatlar ro'yxati tepasidagi story qatori yashiriladi";
            case "hideMuted": return "Ovozi o'chirilgan chatlar ro'yxatda ko'rinmaydi";
            case "compactChats": return "Mavzuda 3 qatorli ro'yxat tanlangan bo'lsa ham, 2 qatorli ko'rinadi";
            case "hideNewYearDecor": return "Sarlavhadagi Qorbobo shapkasi va qor (15-dekabr – 14-yanvar)";
            case "hideNewsTab": return "Sukut bo'yicha yoqiq: pastda «Kontaktlar» turadi. O'chirsangiz, «Yangiliklar» tabi qaytadi";
            case "openLastChat": return "Ilova ochilganda oxirgi chat ochiladi";
            case "rememberFolder": return "Ilova qayta ochilganda oxirgi jild ochiladi, «Orqaga» jildni almashtirmaydi";
            case "unrestrictedSave": return "Saqlash yopilgan chatlardan ham saqlash";
            case "allowScreenshots": return "Yopiq chatlarda ham skrinshot olish";
            case "unlimitedPins": return "Istalgancha chatni tepaga qadash";
            case "forwardWithoutAuthor": return "Forward qilinganda muallif ko'rsatilmaydi";
            case "forwardWithoutReply": return "Izoh olib tashlanadi (Telegram qoidasi: muallif ham ko'rsatilmaydi)";
            case "autoSaveVoice": return "Ovozli xabarlar avtomatik saqlanadi";
            case "autoSaveVideoNotes": return "Dumaloq videolar avtomatik saqlanadi";
            case "blockTelegramAds": return "Video ichidagi va qidiruvdagi reklamalar ko'rinmaydi";
            case "hideSponsoredMessages": return "Kanal va botlardagi «Homiylik» xabarlari ko'rinmaydi";
            case "cyrillicUi": return "O'zbek tili tanlanganda ilova kirillda";
            case "sendCyrillic": return "Lotincha matn kirillga o'girib yuboriladi";
            case "newLatinUi": return "O'zbek tili tanlanganda ilova yangi lotin alifbosida";
            case "sendNewLatin": return "sh, ch, o', g' → ş, ç, ö, ğ bo'lib ketadi";
            case "showIdInProfile": return "Profil sahifasida foydalanuvchi ID'si";
            case "hideSeenTicks": return "Chat ichida o'z xabarlaringiz ostidagi ✓ va ✓✓ ko'rinmaydi";
            case "disableAnimations": return "Ilova tezroq, animatsiyalarsiz ishlaydi";
            case "onlineTracker": return "Kim qachon onlayn bo'lgani yozib boriladi";
            case "profileLog": return "Username, rasm, raqam yoki ism o'zgarishi";
            case "debugLogs": return "Xatolarni tekshirish uchun jurnal";
            default: return null;
        }
    }

    // ── Bo'limlar (bosh sahifada rangli qatorlar, har biri alohida ekran) ──
    private static final int CAT_MAIN = 0;
    private static final int CAT_PRIVACY = 1;
    private static final int CAT_MESSAGES = 2;
    private static final int CAT_CHATS = 3;
    private static final int CAT_UNLOCK = 4;
    private static final int CAT_LOOK = 5;
    private static final int CAT_TRACK = 6;
    private static final int CAT_ABOUT = 7;

    private final int category;

    public AlfaSettingsActivity() {
        this(CAT_MAIN);
    }

    public AlfaSettingsActivity(int category) {
        this.category = category;
    }

    private static String categoryTitle(int cat) {
        switch (cat) {
            case CAT_PRIVACY: return "Maxfiylik va Ghost";
            case CAT_MESSAGES: return "Xabarlar";
            case CAT_CHATS: return "Chatlar ro'yxati";
            case CAT_UNLOCK: return "Cheklovlarsiz";
            case CAT_LOOK: return "Ko'rinish va til";
            case CAT_TRACK: return "Kuzatuv";
            case CAT_ABOUT: return "Ilova haqida";
            default: return "AlfaGram sozlamalari";
        }
    }

    private static String categorySubtitle(int cat) {
        switch (cat) {
            case CAT_PRIVACY: return "Ghost, anonim story, o'qildi belgisi";
            case CAT_MESSAGES: return "O'chirilgan xabarlar, tahrir tarixi, yuborish";
            case CAT_CHATS: return "Avto papkalar, surish, ixcham ro'yxat";
            case CAT_UNLOCK: return "Saqlash, forward, reklama, media";
            case CAT_LOOK: return "Kirill alifbosi, ikonka, animatsiyalar";
            case CAT_TRACK: return "Onlayn tarixi, profil o'zgarishlari";
            case CAT_ABOUT: return "Ulashish, yangiliklar, sayt";
            default: return "";
        }
    }

    private void addCategory(int cat, int icon, int color1, int color2) {
        Row r = new Row(TYPE_CATEGORY, null, categoryTitle(cat), categorySubtitle(cat), null);
        r.category = cat;
        r.icon = icon;
        r.color1 = color1;
        r.color2 = color2;
        r.value = categoryCounter(cat);
        rows.add(r);
    }

    /** Bo'limdagi yoqilgan switch'lar soni / jami ("3/5"). */
    private String categoryCounter(int cat) {
        ArrayList<Row> tmp = new ArrayList<>();
        buildCategoryRows(cat, tmp);
        int on = 0, total = 0;
        for (Row r : tmp) {
            if (r.type == TYPE_SWITCH) {
                total++;
                if (currentValue(r.key)) on++;
            }
        }
        return total == 0 ? "" : on + "/" + total;
    }

    private void buildRows() {
        rows.clear();
        if (category == CAT_MAIN) {
            rows.add(new Row(TYPE_HERO, null, null, null, null));
            rows.add(Row.header("Tezkor"));
            rows.add(new Row(TYPE_QUICK, null, null, null, null));
            rows.add(Row.info("Ghost — onlayn, «yozyapti» va «o'qildi» ketmaydi. Story — anonim ko'rish. O'qildi — faqat o'qish tasdig'i yuborilmaydi."));

            rows.add(Row.header("Bo'limlar"));
            addCategory(CAT_PRIVACY, R.drawable.alfa_ic_ghost, 0xFF0034B6, 0xFF2563EB);
            addCategory(CAT_MESSAGES, R.drawable.alfa_ic_deleted, 0xFFEC4899, 0xFFF97316);
            addCategory(CAT_CHATS, R.drawable.alfa_ic_folders, 0xFF10B981, 0xFF06B6D4);
            addCategory(CAT_UNLOCK, R.drawable.alfa_ic_saved, 0xFFF59E0B, 0xFFEF4444);
            addCategory(CAT_LOOK, R.drawable.alfa_ic_language, 0xFF7C3AED, 0xFFEC4899);
            addCategory(CAT_TRACK, R.drawable.alfa_ic_stealth, 0xFF06B6D4, 0xFF6366F1);
            addCategory(CAT_ABOUT, R.drawable.alfa_ic_alfagram, AlfaFeatures.BRAND_START, AlfaFeatures.BRAND_END);
            rows.add(Row.info("Har bir bo'limni oching — ichida o'sha mavzudagi barcha sozlamalar."));

            rows.add(Row.header("Qo'llanma"));
            rows.add(Row.action("Sozlamalar bo'yicha sayohat", this::startTour));
            rows.add(Row.action("AlfaGram haqida — barcha funksiyalar", () -> presentFragment(new AlfaAboutActivity())));
            rows.add(Row.info("Har bir funksiya qayerdan yoqilishi, qanday ishlashi va qanday o'chirilishi."));

            rows.add(Row.header("Yangi"));
            rows.add(Row.action("Oy yakuni (AlfaGram Wrapped)", () -> {
                if (getParentActivity() != null) {
                    showDialog(new org.telegram.ui.Components.AlfaWrappedSheet(getParentActivity(), currentAccount));
                }
            }));
            rows.add(Row.info("Oy davomida kim bilan ko'p yozishganingiz, faol soatingiz va sevimli emojilaringiz."));
            return;
        }
        buildCategoryRows(category, rows);
    }

    private void buildCategoryRows(int cat, ArrayList<Row> out) {
        switch (cat) {
            case CAT_PRIVACY:
                out.add(Row.header("Ko'rinmaslik"));
                out.add(Row.toggle("ghostMode", "Ghost rejim (onlayn, o'qildi, yozyapti yashirin)"));
                out.add(Row.toggle("stealthStories", "Anonim story ko'rish"));
                out.add(Row.toggle("noReadReceipts", "O'qish tasdig'ini yubormaslik"));
                out.add(Row.info("Sizdan hech qanday signal ketmaydi va hech kim sizni kuzatolmaydi."));

                out.add(Row.header("Telefoningizda"));
                out.add(Row.toggle("hidePhoneInSettings", "Sozlamalarda telefonni yashirish"));
                out.add(Row.toggle("blurAppInRecents", "So'nggi ilovalar oynasida yashirish"));
                out.add(Row.action("Yashirin chatlar", () -> AlfaHiddenChatsUi.manage(this, () -> {
                    if (listAdapter != null) listAdapter.notifyDataSetChanged();
                })));
                out.add(Row.action("Maxfiy akkauntlar", () -> {
                    if (LaunchActivity.instance != null) {
                        org.telegram.messenger.AlfaChatLock.authenticate(LaunchActivity.instance, org.telegram.messenger.AlfaCyrillic.ui("Maxfiy akkauntlarni ochish"), () -> presentFragment(new AlfaHiddenAccountsActivity()));
                    }
                }));
                out.add(Row.action("PIN kod sozlash", () -> {
                    try {
                        presentFragment(new PasscodeActivity(PasscodeActivity.TYPE_SETUP_CODE));
                    } catch (Throwable ignore) {
                    }
                }));
                out.add(Row.action("Maxfiylik va akkauntni o'chirish", () -> {
                    try {
                        presentFragment(new PrivacySettingsActivity());
                    } catch (Throwable ignore) {
                    }
                }));
                out.add(Row.info("PIN — ilova ochilganda kod so'raladi. APK himoyasi: Maxfiylik va xavfsizlik → APK himoyasi."));
                break;

            case CAT_MESSAGES:
                out.add(Row.header("Xabar himoyasi"));
                out.add(Row.toggle("antiDelete", "O'chirilgan xabarlarni saqlash"));
                out.add(Row.toggle("editHistory", "Tahrir tarixini yozish"));
                out.add(Row.toggle("typingLog", "Yozdi-yubormadi jurnali"));
                out.add(Row.info("Kim yozib, o'chirsa yoki tahrirlagan bo'lsa — hammasi sizda qoladi. Xabarni bosib turib tarixni ko'ring."));

                out.add(Row.header("Xabar yuborish"));
                out.add(Row.toggle("confirmSend", "Yuborishdan oldin tasdiq"));
                out.add(Row.toggle("confirmCalls", "Qo'ng'iroqdan oldin so'rash"));
                out.add(Row.toggle("roundVideoAsk", "Dumaloq video: har safar kamerani so'rash"));
                out.add(Row.toggle("roundVideoBack", "Dumaloq video orqa kamerada"));
                out.add(Row.toggle("sendByEnter", "Enter tugmasi bilan yuborish"));
                out.add(Row.toggle("silentByDefault", "Ovozsiz yuborish"));
                out.add(Row.info("Yuborishni tezlashtiring yoki tasodifiy yuborishning oldini oling."));

                out.add(Row.header("Onlayn holat"));
                out.add(Row.toggle("alwaysOnline", "Doim onlayn"));
                out.add(Row.info(AlfaFeatures.alwaysOnline
                        ? "Fonda ishlashga ruxsat berilgan ✓. Ghost rejim bilan birga ishlamaydi: bittasi yoqilsa ikkinchisi o'chadi. Batareya biroz ko'proq sarflanadi."
                        : "Yoqish uchun avval telefon AlfaGram'ni fonda to'xtatmasligiga ruxsat berasiz (Batareya → «Cheklovlarsiz»). Ghost rejim bilan birga ishlamaydi. Batareya biroz ko'proq sarflanadi."));

                out.add(Row.header("Chat ichida"));
                out.add(Row.action(org.telegram.messenger.AlfaCyrillic.uiFormat("Ikki marta bosish: %s", org.telegram.messenger.AlfaCyrillic.ui(AlfaFeatures.DOUBLE_TAP_NAMES[AlfaFeatures.getDoubleTapAction()])), this::showDoubleTapPicker));
                out.add(Row.toggle("showMessageIds", "Xabar menyusida ID nusxalash"));
                out.add(Row.toggle("swipeToReply", "Chapga siljitib javob"));
                out.add(Row.toggle("disableStickerSuggest", "Stiker taklifini o'chirish"));
                out.add(Row.toggle("fastSendAnimation", "Tez yuborish animatsiyasi"));
                out.add(Row.info("Xabarni bosib ushlang — menyuda «ID nusxalash» chiqadi."));
                break;

            case CAT_CHATS:
                out.add(Row.header("Papkalar"));
                out.add(Row.toggle("autoFolders", "Avto papkalar"));
                if (AlfaFeatures.autoFolders) {
                    out.add(Row.action("Papkalarni tanlash", () -> AlfaAutoFolders.showPicker(this)));
                }
                out.add(Row.info("Shaxsiy, Guruhlar, Kanallar, Botlar va O'qilmagan papkalari. Ular faqat AlfaGram'da, shu telefonda ko'rinadi. Keraksiz papkani «Papkalarni tanlash»dan olib tashlang yoki chatlar ro'yxatida papkani bosib turib «O'chirish»ni tanlang."));

                out.add(Row.header("Ro'yxat"));
                out.add(Row.toggle("hideStories", "Storylar qatorini yashirish"));
                out.add(Row.toggle("hideMuted", "Ovozsiz chatlarni yashirish"));
                out.add(Row.toggle("compactChats", "Ixcham (2 qatorli) chat ro'yxati"));
                out.add(Row.toggle("hideNewsTab", "«Yangiliklar» tabini yashirish"));
                out.add(Row.toggle("hideAllChatsTab", "«Barcha chatlar» jildini yashirish"));
                if (org.telegram.ui.Components.AlfaNewYearSpan.isSeason()) {
                    out.add(Row.toggle("hideNewYearDecor", "Yangi yil bezagini o'chirish"));
                }
                out.add(Row.toggle("openLastChat", "Ochilganda so'nggi chatga o'tish"));
                out.add(Row.toggle("rememberFolder", "Oxirgi jildni eslab qolish"));

                out.add(Row.header("Surish"));
                out.add(Row.action(org.telegram.messenger.AlfaCyrillic.uiFormat("Chapga surish: %s", org.telegram.messenger.AlfaCyrillic.ui(org.telegram.messenger.AlfaSwipe.name(org.telegram.messenger.AlfaSwipe.leftAction()))), () -> showSwipePicker(false)));
                out.add(Row.action(org.telegram.messenger.AlfaCyrillic.uiFormat("O'ngga surish: %s", org.telegram.messenger.AlfaCyrillic.ui(org.telegram.messenger.AlfaSwipe.name(org.telegram.messenger.AlfaSwipe.rightAction()))), () -> showSwipePicker(true)));
                out.add(Row.info("Chatni o'ng chetdan chapga yoki chap chetdan o'ngga torting — tanlangan amal bajariladi. O'rtadan surish papkani almashtiradi."));
                break;

            case CAT_UNLOCK:
                out.add(Row.header("Saqlash va forward"));
                out.add(Row.toggle("unrestrictedSave", "Cheklovlarsiz saqlash/forward"));
                out.add(Row.toggle("keepSelfDestructing", "Bir martalik media o'chmasin"));
                out.add(Row.toggle("allowScreenshots", "Skrinshotga ruxsat"));
                out.add(Row.toggle("unlimitedPins", "Cheksiz qadash"));
                out.add(Row.toggle("forwardWithoutAuthor", "Forward — muallifsiz"));
                out.add(Row.toggle("forwardWithoutReply", "Forward — izohsiz"));
                out.add(Row.info("Telegram'ning standart cheklovlarini olib tashlash."));

                out.add(Row.header("Media"));
                out.add(Row.toggle("autoSaveVoice", "Barcha ovozli xabarlarni saqlash"));
                out.add(Row.toggle("autoSaveVideoNotes", "Barcha dumaloq videolarni saqlash"));
                out.add(Row.info("Kelgan media avtomatik telefoningizga tushiriladi."));

                out.add(Row.header("Reklama"));
                out.add(Row.toggle("blockTelegramAds", "Telegram reklamalarini bloklash"));
                out.add(Row.toggle("hideSponsoredMessages", "\"Homiylik\" xabarlarni yashirish"));
                break;

            case CAT_LOOK:
                out.add(Row.header("Til"));
                out.add(Row.toggle("cyrillicUi", "Kirill alifbosi (Ўзбекча)"));
                out.add(Row.toggle("sendCyrillic", "Lotincha yozsam, kirillda yuborilsin"));
                out.add(Row.toggle("newLatinUi", "Yangi alifbo (Ş Ç Ö Ğ)"));
                out.add(Row.toggle("sendNewLatin", "Yangi alifboda yuborilsin"));
                out.add(Row.info("Kirillni Sozlamalar → Til → «Ўзбекча (кирилл)» orqali ham tanlash mumkin. Xabarni bosib ushlab, matnni kirill ↔ lotinga o'girish ham mumkin."));

                out.add(Row.header("Ko'rinish"));
                out.add(Row.action("Ilova ikonkasini tanlash", () -> presentFragment(new ThemeActivity(ThemeActivity.THEME_TYPE_BASIC))));
                out.add(Row.toggle("showIdInProfile", "Profilda ID ko'rinsin"));
                out.add(Row.toggle("hideSeenTicks", "Ko'rildi belgisini yashirish"));
                out.add(Row.toggle("disableAnimations", "Barcha animatsiyalarni o'chirish"));
                out.add(Row.info("Ikonkalar: Oq, Qora, Oltin, Binafsha, Neon — hammasi bepul."));
                break;

            case CAT_TRACK:
                out.add(Row.header("Onlayn tarixi"));
                out.add(Row.toggle("onlineTracker", "Kontaktlar onlayn tarixini yozish"));
                out.add(Row.info("Profil → ⋮ → «Onlayn tarixi»: kontakt qachon va qancha vaqt onlayn bo'lgani."));

                out.add(Row.header("Profil o'zgarishlari"));
                out.add(Row.toggle("profileLog", "Username, rasm va raqam o'zgarishlarini yozish"));
                out.add(Row.action("Profil o'zgarishlarini ko'rish", () -> presentFragment(new AlfaProfileLogActivity())));
                out.add(Row.info("Kontaktlar → «Profil o'zgarishlari» bo'limida ham bor (pastda «Kontaktlar» tabi bo'lsa). Ma'lumot faqat telefoningizda saqlanadi."));
                break;

            case CAT_ABOUT:
                out.add(Row.header("AlfaGram"));
                out.add(Row.action("Do'stlarga ulashish", this::shareAlfaGram));
                out.add(Row.action("Yangi nimalar?", () -> org.telegram.messenger.AlfaWhatsNew.show(this, true)));
                out.add(Row.action("Yordam guruhi (@alfagram_chat)", () -> openLink("https://t.me/alfagram_chat")));
                out.add(Row.action("Sayt: alfagram.uz", () -> openLink("https://alfagram.uz")));

                out.add(Row.header("Hujjatlar"));
                out.add(Row.action("Maxfiylik siyosati", () -> openLink("https://alfagram.uz/privacy")));
                out.add(Row.action("Hisob va ma'lumotlarni o'chirish", () -> openLink("https://alfagram.uz/delete-account")));

                out.add(Row.header("Dasturchilar uchun"));
                out.add(Row.toggle("debugLogs", "Nosozlik jurnali"));
                String version = "";
                try {
                    android.content.Context c = org.telegram.messenger.ApplicationLoader.applicationContext;
                    version = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
                } catch (Throwable ignore) {
                }
                out.add(Row.info(org.telegram.messenger.AlfaCyrillic.uiFormat("AlfaGram %s — Telegram API asosidagi norasmiy klient. Telegram bilan bog'liq emas.", version)));
                break;
        }
    }

    private static CharSequence[] alfaUiArray(String[] src) {
        CharSequence[] out = new CharSequence[src.length];
        for (int i = 0; i < src.length; i++) out[i] = org.telegram.messenger.AlfaCyrillic.ui(src[i]);
        return out;
    }

    /** Chapga/o'ngga surish amalini tanlash. */
    private void showSwipePicker(boolean isRight) {
        org.telegram.messenger.AlfaSwipe.showPicker(this, isRight, () -> {
            buildRows();
            if (listAdapter != null) listAdapter.notifyDataSetChanged();
        });
    }

    /** Ikki marta bosish amalini tanlash oynasi. */
    private void showDoubleTapPicker() {
        if (getParentActivity() == null) return;
        org.telegram.ui.ActionBar.AlertDialog.Builder builder = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
        builder.setTitle(org.telegram.messenger.AlfaCyrillic.ui("Xabarni ikki marta bosganda"));
        builder.setItems(alfaUiArray(AlfaFeatures.DOUBLE_TAP_NAMES), (dialog, which) -> {
            AlfaFeatures.setDoubleTapAction(which);
            buildRows();
            if (listAdapter != null) listAdapter.notifyDataSetChanged();
        });
        showDialog(builder.create());
    }

    /** AlfaGram havolasini do'stlarga yuborish. */
    private void shareAlfaGram() {
        try {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_SEND);
            intent.setType("text/plain");
            intent.putExtra(android.content.Intent.EXTRA_TEXT, org.telegram.messenger.AlfaCyrillic.ui(
                    "Men AlfaGram'dan foydalanaman — Ghost rejim, o'chirilgan xabarlarni ko'rish, onlayn tarix, kirill alifbosi va boshqa ko'plab qulayliklar. Yuklab oling: ") + "https://alfagram.uz");
            getParentActivity().startActivity(android.content.Intent.createChooser(intent, org.telegram.messenger.AlfaCyrillic.ui("Do'stlarga ulashish")));
        } catch (Throwable ignore) {
        }
    }

    private void openLink(String url) {
        try {
            org.telegram.messenger.browser.Browser.openUrl(getParentActivity(), url);
        } catch (Throwable ignore) {
        }
    }

    @Override
    public View createView(Context context) {
        buildRows();

        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(org.telegram.messenger.AlfaCyrillic.ui(categoryTitle(category)));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        fragmentView = new FrameLayout(context);
        FrameLayout frameLayout = (FrameLayout) fragmentView;
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        RecyclerListView listView = alfaListView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context));
        listView.setAdapter(listAdapter = new ListAdapter(context));
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        listView.setOnItemClickListener((view, position) -> {
            if (position < 0 || position >= rows.size()) return;
            Row row = rows.get(position);
            if (row.type == TYPE_CATEGORY) {
                presentFragment(new AlfaSettingsActivity(row.category));
                return;
            }
            if (row.type == TYPE_ACTION) {
                if (row.action != null) row.action.run();
                return;
            }
            if (row.type != TYPE_SWITCH) return;
            if (!isAllowed(row.key)) {
                showRemoteDisabled();
                return;
            }
            if ("apkGuard".equals(row.key) && currentValue(row.key)) {
                // AlfaGram: himoyani o'chirishdan oldin ogohlantirish
                org.telegram.messenger.AlfaApkGuard.confirmDisable(this, () -> {
                    AlfaFeatures.setFlag("apkGuard", false);
                    if (view instanceof TextCheckCell) {
                        ((TextCheckCell) view).setChecked(currentValue("apkGuard"));
                    }
                });
                return;
            }
            if ("alwaysOnline".equals(row.key) && !currentValue("alwaysOnline") && !alfaIgnoringBattery()) {
                // ruxsatsiz yoqilmaydi: avval «Cheklovlarsiz», qaytganda (onResume) o'zi yoqiladi
                alfaAskBatteryFirst();
                return;
            }
            final boolean alfaGhostBefore = AlfaFeatures.ghostMode;
            AlfaFeatures.setFlag(row.key, !currentValue(row.key));
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(currentValue(row.key));
            }
            if ("alwaysOnline".equals(row.key)) {
                if (currentValue("alwaysOnline")) {
                    alfaAfterAlwaysOnlineOn(alfaGhostBefore && !AlfaFeatures.ghostMode);
                }
                // ruxsat qatori va izoh yangilansin
                AndroidUtilities.runOnUIThread(() -> {
                    buildRows();
                    if (listAdapter != null) listAdapter.notifyDataSetChanged();
                }, 250);
            }
            if ("autoFolders".equals(row.key)) {
                // «Papkalarni tanlash» qatori ko'rinsin / yo'qolsin
                AndroidUtilities.runOnUIThread(() -> {
                    buildRows();
                    if (listAdapter != null) listAdapter.notifyDataSetChanged();
                }, 250);
            }
            if ("cyrillicUi".equals(row.key) || "newLatinUi".equals(row.key) || "sendCyrillic".equals(row.key) || "sendNewLatin".equals(row.key)) {
                // alifbo almashdi — shu ekran matnlari ham darhol yangilansin
                AndroidUtilities.runOnUIThread(() -> {
                    buildRows();
                    if (actionBar != null) actionBar.setTitle(org.telegram.messenger.AlfaCyrillic.ui(categoryTitle(category)));
                    if (listAdapter != null) listAdapter.notifyDataSetChanged();
                }, 250);
            }
            if (isQuickKey(row.key)) {
                // tezkor kafellar ham yangilansin
                int quickPos = indexOfType(TYPE_QUICK);
                if (quickPos >= 0) listAdapter.notifyItemChanged(quickPos);
            }
        });

        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        alfaCheckAlwaysOnline();
        // Boshqa joyda (masalan Ghost tugmasi) yoki server o'zgartirgan holat ko'rinsin; bo'lim hisoblagichlari ham
        if (listAdapter != null) {
            buildRows();
            listAdapter.notifyDataSetChanged();
        }
    }

    /** Server bu funksiyani o'chirib qo'ymaganmi. */
    private static boolean isAllowed(String key) {
        return AlfaFeatures.isRemoteAllowed(key);
    }

    // ── AlfaGram: «Doim onlayn» — fonda ishlash (batareya optimallashtirish) ruxsati ──
    private static boolean alfaIgnoringBattery() {
        if (android.os.Build.VERSION.SDK_INT < 23) {
            return true;
        }
        try {
            android.os.PowerManager pm = (android.os.PowerManager) ApplicationLoader.applicationContext.getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isIgnoringBatteryOptimizations(ApplicationLoader.applicationContext.getPackageName());
        } catch (Throwable t) {
            return true;
        }
    }

    // ruxsat sozlamasiga yuborilgan vaqt (prefs'da — MIUI ilovani sozlamada turganda yopib yuborsa ham qaytganda yoqiladi)
    private static final String AO_WAIT_KEY = "alfaAoWaitAt";

    private static boolean alfaWaitingBattery() {
        long at = org.telegram.messenger.MessagesController.getGlobalMainSettings().getLong(AO_WAIT_KEY, 0);
        return at != 0 && System.currentTimeMillis() - at < 15 * 60 * 1000L;
    }

    private static void alfaSetWaitingBattery(boolean on) {
        android.content.SharedPreferences.Editor e = org.telegram.messenger.MessagesController.getGlobalMainSettings().edit();
        if (on) e.putLong(AO_WAIT_KEY, System.currentTimeMillis());
        else e.remove(AO_WAIT_KEY);
        e.apply();
    }

    /** «Doim onlayn» yoqilmoqchi, lekin ruxsat yo'q: tushuntirib, sozlamaga yuboradi. */
    private void alfaAskBatteryFirst() {
        if (getParentActivity() == null) return;
        final boolean xiaomi = "xiaomi".equalsIgnoreCase(android.os.Build.MANUFACTURER) || "redmi".equalsIgnoreCase(android.os.Build.BRAND) || "poco".equalsIgnoreCase(android.os.Build.BRAND);
        String msg = "«Doim onlayn» faqat telefon AlfaGram'ni fonda to'xtatmasa ishlaydi. Avval ruxsat bering, qaytganingizda funksiya o'zi yoqiladi.\n\n"
                + (xiaomi
                ? "Ochilgan oynada: «Batareya» → «Cheksiz» (No restrictions) ni tanlang, keyin ortga qayting."
                : "Ochilgan oynada: Batareya → «Cheklovlarsiz» (yoki «Optimallashtirmaslik»).");
        org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
        b.setTitle(org.telegram.messenger.AlfaCyrillic.ui("Avval ruxsat bering"));
        b.setMessage(org.telegram.messenger.AlfaCyrillic.ui(msg));
        b.setPositiveButton(org.telegram.messenger.AlfaCyrillic.ui("Sozlamani ochish"), (d, w) -> {
            alfaSetWaitingBattery(true);
            if (!alfaOpenBatterySettings()) alfaSetWaitingBattery(false);
        });
        b.setNegativeButton(org.telegram.messenger.AlfaCyrillic.ui("Bekor qilish"), null);
        showDialog(b.create());
    }

    /** Sozlamadan qaytganda: ruxsat berilgan bo'lsa yoqamiz; ruxsat olib qo'yilgan bo'lsa — o'chiramiz. */
    private void alfaCheckAlwaysOnline() {
        boolean ok = alfaIgnoringBattery();
        if (alfaWaitingBattery()) {
            alfaSetWaitingBattery(false);
            if (ok) {
                final boolean ghostBefore = AlfaFeatures.ghostMode;
                AlfaFeatures.setFlag("alwaysOnline", true);
                if (!AlfaFeatures.alwaysOnline) {
                    showRemoteDisabled();   // server vaqtincha o'chirgan
                    return;
                }
                alfaBulletin(ghostBefore && !AlfaFeatures.ghostMode
                        ? "«Doim onlayn» yoqildi ✓ Ghost rejim o'chirildi"
                        : "«Doim onlayn» yoqildi ✓");
            } else {
                alfaBulletin("Ruxsat berilmadi — «Doim onlayn» yoqilmadi");
            }
        } else if (AlfaFeatures.getUserPref("alwaysOnline") && !ok) {
            AlfaFeatures.setFlag("alwaysOnline", false);
            alfaBulletin("Fonda ishlash ruxsati olib qo'yilgan — «Doim onlayn» o'chirildi");
        }
    }

    private void alfaBulletin(String text) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                org.telegram.ui.Components.BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip,
                        org.telegram.messenger.AlfaCyrillic.ui(text)).show();
            } catch (Throwable ignore) {
            }
        }, 300);
    }

    private void alfaAfterAlwaysOnlineOn(boolean ghostTurnedOff) {
        if (ghostTurnedOff) {
            try {
                org.telegram.ui.Components.BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip,
                    org.telegram.messenger.AlfaCyrillic.ui("Ghost rejim o'chirildi — «Doim onlayn» bilan birga ishlamaydi")).show();
            } catch (Throwable ignore) {
            }
        }
        if (alfaIgnoringBattery() || getParentActivity() == null) {
            return;
        }
        final String xiaomiHint = "xiaomi".equalsIgnoreCase(android.os.Build.MANUFACTURER) || "redmi".equalsIgnoreCase(android.os.Build.BRAND) || "poco".equalsIgnoreCase(android.os.Build.BRAND)
                ? "\n\nXiaomi / Redmi / POCO: shu oynada «Avtomatik ishga tushirish»ni ham yoqing."
                : "";
        org.telegram.ui.ActionBar.AlertDialog.Builder b = new org.telegram.ui.ActionBar.AlertDialog.Builder(getParentActivity());
        b.setTitle(org.telegram.messenger.AlfaCyrillic.ui("Fonda ishlashga ruxsat"));
        b.setMessage(org.telegram.messenger.AlfaCyrillic.ui("«Doim onlayn» to'liq ishlashi uchun telefon AlfaGram'ni fonda to'xtatmasligi kerak.\n\nOchilgan oynada: Batareya → «Cheklovlarsiz» (yoki «Optimallashtirmaslik»).") + org.telegram.messenger.AlfaCyrillic.ui(xiaomiHint));
        b.setPositiveButton(org.telegram.messenger.AlfaCyrillic.ui("Ruxsat berish"), (d, w) -> { alfaOpenBatterySettings(); });
        b.setNegativeButton(org.telegram.messenger.AlfaCyrillic.ui("Keyinroq"), null);
        showDialog(b.create());
    }

    private boolean alfaOpenBatterySettings() {
        final android.app.Activity a = getParentActivity();
        if (a == null) {
            return false;
        }
        // Ilova ma'lumotlari sahifasi: Android 12+ da «Batareya → Cheklovlarsiz», Xiaomi'da «Avtomatik ishga tushirish» ham shu yerda
        try {
            android.content.Intent i = new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", a.getPackageName(), null));
            a.startActivity(i);
            return true;
        } catch (Throwable t) {
            try {
                a.startActivity(new android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                return true;
            } catch (Throwable ignore) {
                return false;
            }
        }
    }

    private void showRemoteDisabled() {
        try {
            org.telegram.ui.Components.BulletinFactory.of(this).createSimpleBulletin(R.raw.chats_infotip,
                org.telegram.messenger.AlfaCyrillic.ui("Bu funksiya vaqtincha o'chirilgan")).show();
        } catch (Throwable ignore) {
        }
    }

    private static boolean isQuickKey(String key) {
        for (String k : QUICK_KEYS) if (k.equals(key)) return true;
        return false;
    }

    // ── Tanishtiruv (spotlight): bosh sahifa birinchi ochilganda yoki «Qo'llanma» → «Sozlamalar bo'yicha sayohat» ──
    private static final String TOUR_PREF = "alfaSettingsTourV1";
    private RecyclerListView alfaListView;
    private org.telegram.ui.Components.AlfaSpotlightTour tour;

    private int indexOfCategory(int cat) {
        for (int i = 0; i < rows.size(); i++) {
            Row r = rows.get(i);
            if (r.type == TYPE_CATEGORY && r.category == cat) return i;
        }
        return -1;
    }

    private static org.telegram.ui.Components.AlfaSpotlightTour.Step tourStep(int from, int to, String title, String text) {
        return new org.telegram.ui.Components.AlfaSpotlightTour.Step(from, to,
                org.telegram.messenger.AlfaCyrillic.ui(title), org.telegram.messenger.AlfaCyrillic.ui(text));
    }

    private void startTour() {
        if (category != CAT_MAIN || alfaListView == null || getParentActivity() == null || (tour != null && tour.isShowing())) {
            return;
        }
        ApplicationLoader.applicationContext.getSharedPreferences("alfa_features", 0).edit().putBoolean(TOUR_PREF, true).apply();
        ArrayList<org.telegram.ui.Components.AlfaSpotlightTour.Step> steps = new ArrayList<>();
        int hero = indexOfType(TYPE_HERO);
        if (hero >= 0) {
            steps.add(tourStep(hero, hero, "AlfaGram sozlamalari",
                    "AlfaGram'ning barcha qo'shimcha imkoniyatlari shu yerda. Keling, qisqacha ko'rib chiqamiz."));
        }
        int quick = indexOfType(TYPE_QUICK);
        if (quick >= 0) {
            steps.add(tourStep(Math.max(0, quick - 1), Math.min(rows.size() - 1, quick + 1), "Tezkor tugmalar",
                    "Ghost rejim, anonim story va «o'qildi» belgisini bir bosishda yoqing yoki o'chiring."));
        }
        int priv = indexOfCategory(CAT_PRIVACY), msgs = indexOfCategory(CAT_MESSAGES);
        if (priv >= 0 && msgs >= 0) {
            steps.add(tourStep(priv, msgs, "Maxfiylik va xabarlar",
                    "Ghost rejim, yashirin chatlar, o'chirilgan xabarlar va tahrir tarixi shu bo'limlarda."));
        }
        int chats = indexOfCategory(CAT_CHATS), unlock = indexOfCategory(CAT_UNLOCK);
        if (chats >= 0 && unlock >= 0) {
            steps.add(tourStep(chats, unlock, "Chatlar va cheklovlarsiz",
                    "Avto papkalar, surish amallari, saqlash, forward va reklama sozlamalari."));
        }
        int look = indexOfCategory(CAT_LOOK), about = indexOfCategory(CAT_ABOUT);
        if (look >= 0 && about >= 0) {
            steps.add(tourStep(look, about, "Ko'rinish, kuzatuv va ilova",
                    "Kirill alifbosi, ikonka, onlayn tarixi va profil o'zgarishlari. O'ngdagi «3/5» — bo'limda nechta funksiya yoqilgani."));
        }
        int help = -1;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).type == TYPE_HEADER && org.telegram.messenger.AlfaCyrillic.ui("Qo'llanma").equals(rows.get(i).title)) { help = i; break; }
        }
        if (help >= 0) {
            int end = help;
            while (end + 1 < rows.size() && rows.get(end + 1).type != TYPE_HEADER) end++;
            steps.add(tourStep(help, end, "Yordam",
                    "Bu tanishtiruvni istalgan vaqtda shu yerdan qayta ko'rishingiz mumkin."));
        }
        tour = org.telegram.ui.Components.AlfaSpotlightTour.show(getParentActivity(), alfaListView, steps, () -> tour = null);
    }

    @Override
    public void onTransitionAnimationEnd(boolean isOpen, boolean backward) {
        super.onTransitionAnimationEnd(isOpen, backward);
        if (isOpen && !backward && category == CAT_MAIN
                && !ApplicationLoader.applicationContext.getSharedPreferences("alfa_features", 0).getBoolean(TOUR_PREF, false)) {
            AndroidUtilities.runOnUIThread(this::startTour, 300);
        }
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (tour != null && tour.isShowing()) {
            if (invoked) tour.finish();
            return false;
        }
        return super.onBackPressed(invoked);
    }

    @Override
    public void onPause() {
        super.onPause();
        if (tour != null) {
            tour.removeNow();
            tour = null;
        }
    }

    private int indexOfType(int type) {
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).type == type) return i;
        return -1;
    }

    private static android.graphics.drawable.GradientDrawable gradient(int[] colors, float radiusDp) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR, colors);
        d.setCornerRadius(AndroidUtilities.dp(radiusDp));
        return d;
    }

    /** Gradient bosh karta: belgi + "AlfaGram <versiya>" + izoh. */
    private View createHero(Context context) {
        FrameLayout wrap = new FrameLayout(context);
        wrap.setPadding(AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(14), AndroidUtilities.dp(6));

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(AndroidUtilities.dp(18), AndroidUtilities.dp(18), AndroidUtilities.dp(18), AndroidUtilities.dp(18));
        card.setBackground(gradient(new int[] { AlfaFeatures.BRAND_START, AlfaFeatures.BRAND_END }, 22));
        wrap.addView(card, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        ImageView icon = new ImageView(context);
        // ilovaning haqiqiy logotipi (oldin umumiy "uchqun" belgisi edi)
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageResource(R.drawable.alfa_logo);
        android.graphics.drawable.GradientDrawable iconBg = new android.graphics.drawable.GradientDrawable();
        iconBg.setColor(0x26FFFFFF);
        iconBg.setCornerRadius(AndroidUtilities.dp(16));
        icon.setBackground(iconBg);
        icon.setPadding(AndroidUtilities.dp(3), AndroidUtilities.dp(3), AndroidUtilities.dp(3), AndroidUtilities.dp(3));
        card.addView(icon, LayoutHelper.createLinear(52, 52));

        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        card.addView(texts, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 14, 0, 0, 0));

        String version = "";
        try {
            version = " " + context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Throwable ignore) {
        }
        TextView title = new TextView(context);
        title.setText("AlfaGram" + version);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        title.setTypeface(AndroidUtilities.bold());
        texts.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText(org.telegram.messenger.AlfaCyrillic.ui("Yashirin funksiyalar · bepul"));
        subtitle.setTextColor(0xFFEFF6FF);
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        texts.addView(subtitle, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));
        // o'ngda qimirlaydigan ✨, logo esa sakrab chiqadi
        card.addView(org.telegram.ui.Components.AlfaAnim.emoji(context, "✨", 40), LayoutHelper.createLinear(40, 40, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));
        org.telegram.ui.Components.AlfaAnim.popIn(icon, 60);
        return wrap;
    }

    /** Tezkor kafellar qatori: bosilganda bayroq almashadi. */
    private View createQuickRow(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(AndroidUtilities.dp(9), AndroidUtilities.dp(4), AndroidUtilities.dp(9), AndroidUtilities.dp(12));
        for (int i = 0; i < QUICK_KEYS.length; i++) {
            LinearLayout tile = new LinearLayout(context);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            tile.setPadding(0, AndroidUtilities.dp(14), 0, AndroidUtilities.dp(12));
            ImageView icon = new ImageView(context);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            tile.addView(icon, LayoutHelper.createLinear(24, 24));
            TextView name = new TextView(context);
            name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            name.setTypeface(AndroidUtilities.bold());
            name.setGravity(Gravity.CENTER);
            tile.addView(name, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
            TextView state = new TextView(context);
            state.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            state.setGravity(Gravity.CENTER);
            tile.addView(state, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
            final int index = i;
            tile.setOnClickListener(v -> {
                String key = QUICK_KEYS[index];
                if (!isAllowed(key)) {
                    showRemoteDisabled();
                    return;
                }
                AlfaFeatures.setFlag(key, !currentValue(key));
                try {
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP, android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                } catch (Throwable ignore) {
                }
                org.telegram.ui.Components.AlfaAnim.bounce(v);
                AndroidUtilities.runOnUIThread(() -> {
                    if (listAdapter != null) {
                        listAdapter.notifyDataSetChanged();
                    }
                }, 140);
            });
            row.addView(tile, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 5, 0, 5, 0));
        }
        return row;
    }

    private void bindQuickRow(LinearLayout row) {
        for (int i = 0; i < row.getChildCount() && i < QUICK_KEYS.length; i++) {
            LinearLayout tile = (LinearLayout) row.getChildAt(i);
            boolean on = currentValue(QUICK_KEYS[i]);
            boolean allowed = isAllowed(QUICK_KEYS[i]);
            tile.setAlpha(allowed ? 1f : 0.5f);
            if (on) {
                tile.setBackground(gradient(QUICK_GRADIENTS[i], 18));
            } else {
                android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                bg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                bg.setCornerRadius(AndroidUtilities.dp(18));
                tile.setBackground(bg);
            }
            ImageView icon = (ImageView) tile.getChildAt(0);
            icon.setImageResource(QUICK_ICONS[i]);
            icon.setColorFilter(on ? 0xFFFFFFFF : Theme.getColor(Theme.key_windowBackgroundWhiteGrayText), PorterDuff.Mode.SRC_IN);
            TextView name = (TextView) tile.getChildAt(1);
            name.setText(org.telegram.messenger.AlfaCyrillic.ui(QUICK_TITLES[i]));
            name.setTextColor(on ? 0xFFFFFFFF : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            TextView state = (TextView) tile.getChildAt(2);
            state.setText(org.telegram.messenger.AlfaCyrillic.ui(!allowed ? "Vaqtincha o'chiq" : on ? "Yoqilgan" : "O'chiq"));
            state.setTextColor(on ? 0xFFEFF6FF : Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        }
    }

    /** Switch foydalanuvchi tanlovini ko'rsatadi (server cheklovi alohida — isAllowed). */
    private boolean currentValue(String key) {
        return AlfaFeatures.getUserPref(key);
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context mContext;
        ListAdapter(Context context) { mContext = context; }

        @Override public int getItemCount() { return rows.size(); }

        @Override public int getItemViewType(int position) { return rows.get(position).type; }

        @Override public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int t = holder.getItemViewType();
            return t == TYPE_SWITCH || t == TYPE_ACTION || t == TYPE_CATEGORY;
        }

        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
            View v;
            switch (viewType) {
                case TYPE_HEADER:
                    v = new HeaderCell(mContext);
                    v.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case TYPE_INFO:
                    v = new TextInfoPrivacyCell(mContext);
                    v.setBackground(Theme.getThemedDrawableByKey(mContext, R.drawable.greydivider_bottom, Theme.key_windowBackgroundGrayShadow));
                    break;
                case TYPE_ACTION:
                    v = new org.telegram.ui.Cells.TextCell(mContext);
                    v.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
                case TYPE_HERO:
                    v = createHero(mContext);
                    break;
                case TYPE_CATEGORY: {
                    org.telegram.ui.Cells.TextCell cell = new org.telegram.ui.Cells.TextCell(mContext);
                    cell.heightDp = 60;
                    cell.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    v = cell;
                    break;
                }
                case TYPE_QUICK:
                    v = createQuickRow(mContext);
                    break;
                default:
                    v = new TextCheckCell(mContext);
                    v.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
                    break;
            }
            v.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(v);
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder holder, int position) {
            Row row = rows.get(position);
            switch (row.type) {
                case TYPE_HEADER:
                    ((HeaderCell) holder.itemView).setText(row.title);
                    break;
                case TYPE_INFO:
                    ((TextInfoPrivacyCell) holder.itemView).setText(row.info);
                    break;
                case TYPE_ACTION:
                    ((org.telegram.ui.Cells.TextCell) holder.itemView).setText(row.title, false);
                    break;
                case TYPE_QUICK:
                    bindQuickRow((LinearLayout) holder.itemView);
                    break;
                case TYPE_CATEGORY: {
                    org.telegram.ui.Cells.TextCell cell = (org.telegram.ui.Cells.TextCell) holder.itemView;
                    boolean nextIsCategory = position + 1 < rows.size() && rows.get(position + 1).type == TYPE_CATEGORY;
                    // AlfaGram: sanagich har chizishda qayta hisoblanadi (tezkor tugma bosilganda ham yangilansin)
                    cell.setTextAndValueAndColorfulIcon(row.title, categoryCounter(row.category), false, row.icon, row.color1, row.color2, nextIsCategory);
                    cell.setSubtitle(row.info);
                    break;
                }
                case TYPE_SWITCH:
                    TextCheckCell c = (TextCheckCell) holder.itemView;
                    boolean nextIsSwitch = position + 1 < rows.size() && rows.get(position + 1).type == TYPE_SWITCH;
                    String alfaSubtitle = toggleSubtitle(row.key);
                    if (alfaSubtitle != null) {
                        c.setTextAndValueAndCheck(row.title, org.telegram.messenger.AlfaCyrillic.ui(alfaSubtitle), currentValue(row.key), true, nextIsSwitch);
                    } else {
                        c.setTextAndCheck(row.title, currentValue(row.key), nextIsSwitch);
                    }
                    c.setEnabled(isAllowed(row.key), null);
                    break;
            }
        }
    }
}
