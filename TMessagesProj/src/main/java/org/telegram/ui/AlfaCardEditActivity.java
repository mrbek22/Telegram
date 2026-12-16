package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AlfaCard;
import org.telegram.messenger.AlfaCardStyle;
import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.AlfaLink;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.AlfaCardSheet;
import org.telegram.ui.Components.AlfaCardStatsSheet;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.util.ArrayList;

/**
 * «AlfaGram sahifam» (yoki kanal sahifasi) tahriri: jonli ko'rinish, «Men haqimda», 8 tagacha havola (tezkor
 * tugmalar, brend belgisi, nom, surib tartiblash), sahifa rangi, yashirish, statistika. Faqat egasi (imzolangan
 * tasdiq bilan; kanalda — kanal tavsifi orqali egalik isboti). Telegram profiliga tegmaydi.
 */
public class AlfaCardEditActivity extends BaseFragment {

    private final TLRPC.Chat chat;        // null — o'z sahifam
    private final String channel;

    private FrameLayout root;
    private LinearLayout form;
    private ScrollView scroll;
    private EditTextBoldCursor aboutField;
    private TextView aboutCounter;
    private LinearLayout linksBox;
    private TextView addLinkButton;
    private LinearLayout themeRow;
    private TextCheckCell hiddenCell;
    private ButtonWithCounterView saveButton;
    private LinearLayout previewLinks;
    private TextView previewAbout;
    private View previewBand;
    private TextView statsLine;
    private final ArrayList<LinkRow> rows = new ArrayList<>();
    private int theme;
    private String initialState = "";
    private boolean loaded;
    private boolean saving;
    private boolean verifying;
    private LinearLayout suggestBox;
    private boolean fullRequested;
    private final Runnable previewUpdater = this::updatePreview;

    public AlfaCardEditActivity() {
        this(null);
    }

    public AlfaCardEditActivity(TLRPC.Chat chat) {
        this.chat = chat;
        this.channel = chat != null ? ChatObject.getPublicUsername(chat) : null;
    }

    private class LinkRow {
        FrameLayout view;
        EditTextBoldCursor url;
        EditTextBoldCursor title;
        ImageView icon;
        TextView error;
        String kind = "web";
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(AlfaCyrillic.ui(chat != null ? "Kanal sahifasi" : "AlfaGram sahifam"));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1 && onBackPressed(true)) {
                    finishFragment();
                }
            }
        });

        root = new FrameLayout(context);
        ThemeBind.backgroundColor(root, Theme.key_windowBackgroundGray);
        fragmentView = root;
        showLoading(context);
        load();
        return fragmentView;
    }

    private void showLoading(Context context) {
        root.removeAllViews();
        RadialProgressView progress = new RadialProgressView(context);
        progress.setSize(dp(32));
        root.addView(progress, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 120, Gravity.TOP));
    }

    private void load() {
        AlfaCard.Result<AlfaCard.Card> done = (card, error) -> {
            if (isFinishing() || getParentActivity() == null) return;
            if (card == null) {
                if (chat != null && "not_owner".equals(error)) showVerify();
                else showError(error);
                return;
            }
            buildForm(card);
        };
        if (chat == null) AlfaCard.signIn(currentAccount, done);
        else AlfaCard.channelMine(currentAccount, channel, done);
    }

    /** Kanal egaligini birinchi marta tasdiqlash. */
    private void showVerify() {
        Context context = getParentActivity();
        root.removeAllViews();
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView t = new TextView(context);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        ThemeBind.textColor(t, Theme.key_windowBackgroundWhiteBlackText);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(dp(2), 1f);
        t.setText(AlfaCyrillic.uiFormat("Kanal sahifasini faqat kanal egasi tahrirlaydi. Tasdiqlash uchun AlfaGram @%s tavsifiga bir necha soniyaga qisqa kod qo'shadi va keyin o'zi olib tashlaydi. Obunachilarga hech narsa yuborilmaydi.", channel));
        box.addView(t, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 40, 24, 20));
        ButtonWithCounterView b = new ButtonWithCounterView(context, true, getResourceProvider());
        b.setRoundRadius(12);
        b.setText(AlfaCyrillic.ui("Tasdiqlash"), false);
        b.setOnClickListener(v -> {
            if (verifying) return;
            verifying = true;
            b.setLoading(true);
            AlfaCard.verifyChannel(currentAccount, chat, (card, error) -> {
                verifying = false;
                if (isFinishing() || getParentActivity() == null) return;
                b.setLoading(false);
                if (card == null) {
                    BulletinFactory.of(this).createErrorBulletin(error != null ? error : AlfaCyrillic.ui("Tasdiqlab bo'lmadi")).show();
                    return;
                }
                buildForm(card);
            });
        });
        box.addView(b, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 24, 0, 24, 0));
        root.addView(box, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
    }

    private void showError(String error) {
        Context context = getParentActivity();
        root.removeAllViews();
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView t = new TextView(context);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        ThemeBind.textColor(t, Theme.key_windowBackgroundWhiteGrayText);
        t.setGravity(Gravity.CENTER);
        t.setText(error != null ? error : AlfaCyrillic.ui("Yuklab bo'lmadi"));
        box.addView(t, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 40, 24, 12));
        TextView retry = new TextView(context);
        retry.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        retry.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(retry, Theme.key_windowBackgroundWhiteBlueText4);
        retry.setText(AlfaCyrillic.ui("Qayta urinish"));
        retry.setPadding(dp(16), dp(10), dp(16), dp(10));
        retry.setOnClickListener(v -> {
            showLoading(context);
            load();
        });
        box.addView(retry, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        root.addView(box, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
    }

    private LinearLayout section(Context context) {
        LinearLayout s = new LinearLayout(context);
        s.setOrientation(LinearLayout.VERTICAL);
        ThemeBind.backgroundColor(s, Theme.key_windowBackgroundWhite);
        form.addView(s, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));
        return s;
    }

    private void buildForm(AlfaCard.Card card) {
        Context context = getParentActivity();
        root.removeAllViews();
        rows.clear();
        theme = card.theme;

        scroll = new ScrollView(context);
        form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(0, 0, 0, dp(88));
        scroll.addView(form, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        // ── jonli ko'rinish ──
        LinearLayout pv = section(context);
        pv.addView(header(context, AlfaCyrillic.ui("Boshqalar shunday ko'radi")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 14, 21, 8));
        LinearLayout pcard = new LinearLayout(context);
        pcard.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable pbg = new GradientDrawable();
        pbg.setCornerRadius(dp(18));
        pbg.setColor(Theme.getColor(Theme.key_dialogBackground, getResourceProvider()));
        pbg.setStroke(dp(1), Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), 0.08f));
        pcard.setBackground(pbg);
        pcard.setClipToOutline(true);
        previewBand = new View(context);
        pcard.addView(previewBand, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44));
        BackupImageView av = new BackupImageView(context);
        av.setRoundRadius(dp(28));
        AvatarDrawable ad = new AvatarDrawable();
        String displayName;
        if (chat != null) {
            ad.setInfo(currentAccount, chat);
            av.setForUserOrChat(chat, ad);
            displayName = chat.title;
        } else {
            TLRPC.User me = UserConfig.getInstance(currentAccount).getCurrentUser();
            ad.setInfo(currentAccount, me);
            av.setForUserOrChat(me, ad);
            displayName = UserObject.getUserName(me);
        }
        pcard.addView(av, LayoutHelper.createLinear(56, 56, Gravity.CENTER_HORIZONTAL, 0, -28, 0, 0));
        TextView pname = new TextView(context);
        pname.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        pname.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(pname, Theme.key_windowBackgroundWhiteBlackText);
        pname.setGravity(Gravity.CENTER);
        pname.setSingleLine(true);
        pname.setEllipsize(TextUtils.TruncateAt.END);
        pname.setText(displayName);
        pcard.addView(pname, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 12, 6, 12, 0));
        previewAbout = new TextView(context);
        previewAbout.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        ThemeBind.textColor(previewAbout, Theme.key_windowBackgroundWhiteGrayText);
        previewAbout.setGravity(Gravity.CENTER);
        pcard.addView(previewAbout, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 4, 16, 0));
        previewLinks = new LinearLayout(context);
        previewLinks.setOrientation(LinearLayout.VERTICAL);
        pcard.addView(previewLinks, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 12, 10, 12, 8));
        pv.addView(pcard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 16, 0, 16, 10));

        String link = chat != null ? AlfaLink.BASE + channel : AlfaLink.linkFor(UserConfig.getInstance(currentAccount).getCurrentUser());
        TextView where = info(context, AlfaCyrillic.uiFormat("%s sahifasida va AlfaGram ilovasida hammaga ko'rinadi. Telegram profiliga qo'shilmaydi.",
                link != null ? link.replace("https://", "") : "alfagram.uz"));
        pv.addView(where, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 0, 21, 4));
        statsLine = new TextView(context);
        statsLine.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        statsLine.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(statsLine, Theme.key_windowBackgroundWhiteBlueText4);
        statsLine.setPadding(dp(21), dp(8), dp(21), dp(12));
        statsLine.setBackground(Theme.getSelectorDrawable(false));
        statsLine.setVisibility(View.GONE);
        statsLine.setOnClickListener(v -> AlfaCardStatsSheet.show(this, channel, AlfaCardStyle.themeColor(theme)));
        pv.addView(statsLine, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        AlfaCard.stats(currentAccount, channel, (s, error) -> {
            if (s == null || isFinishing()) return;
            statsLine.setText("📊 " + AlfaCyrillic.uiFormat("Bu hafta: %d ko'rish · %d bosish ›", s.weekViews, s.weekClicks));
            statsLine.setVisibility(View.VISIBLE);
        });

        // ── men haqimda ──
        LinearLayout ab = section(context);
        FrameLayout abHead = new FrameLayout(context);
        abHead.addView(header(context, AlfaCyrillic.ui(chat != null ? "Kanal haqida" : "Men haqimda")), LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT));
        aboutCounter = new TextView(context);
        aboutCounter.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        ThemeBind.textColor(aboutCounter, Theme.key_windowBackgroundWhiteGrayText4);
        abHead.addView(aboutCounter, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL));
        ab.addView(abHead, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 14, 21, 0));
        aboutField = field(context, AlfaCyrillic.ui(chat != null ? "Masalan: har kuni yangiliklar. Reklama uchun yozing" : "Masalan: dizayner, Toshkent. Buyurtmalar uchun yozing"), true);
        aboutField.setFilters(new InputFilter[]{new InputFilter.LengthFilter(AlfaCard.MAX_ABOUT)});
        aboutField.setText(card.about);
        aboutField.addTextChangedListener(watcher(null));
        ab.addView(aboutField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 4, 21, 12));

        // ── havolalar ──
        LinearLayout ln = section(context);
        ln.addView(header(context, AlfaCyrillic.ui("Havolalar")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 14, 21, 6));
        HorizontalScrollView chipsScroll = new HorizontalScrollView(context);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(context);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(dp(16), 0, dp(16), 0);
        chips.addView(chip(context, "youtube", "YouTube", "youtube.com/@"));
        chips.addView(chip(context, "instagram", "Instagram", "instagram.com/"));
        chips.addView(chip(context, "tiktok", "TikTok", "tiktok.com/@"));
        chips.addView(chip(context, "telegram", AlfaCyrillic.ui("Kanal"), "@"));
        chips.addView(chip(context, "web", AlfaCyrillic.ui("Sayt"), "https://"));
        chips.addView(pasteChip(context), 0);
        chipsScroll.addView(chips);
        ln.addView(chipsScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 0, 0, 0, 6));
        suggestBox = new LinearLayout(context);
        suggestBox.setOrientation(LinearLayout.VERTICAL);
        ln.addView(suggestBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        linksBox = new LinearLayout(context);
        linksBox.setOrientation(LinearLayout.VERTICAL);
        ln.addView(linksBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        for (AlfaCard.Link l : card.links) {
            addLinkRow(context, l.url, l.title, false);
        }

        addLinkButton = new TextView(context);
        addLinkButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        addLinkButton.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(addLinkButton, Theme.key_windowBackgroundWhiteBlueText4);
        addLinkButton.setText("+ " + AlfaCyrillic.ui("Havola qo'shish"));
        addLinkButton.setPadding(dp(21), dp(12), dp(21), dp(12));
        addLinkButton.setBackground(Theme.getSelectorDrawable(false));
        addLinkButton.setOnClickListener(v -> addLinkRow(context, "", "", true));
        ln.addView(addLinkButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        ln.addView(info(context, AlfaCyrillic.ui("Tepadagi tugmalar bilan tez qo'shing. @username yozsangiz — Telegram havolasi bo'ladi. ≡ belgisidan ushlab surib, tartibini o'zgartiring.")),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 0, 21, 12));

        // ── sahifa rangi ──
        LinearLayout th = section(context);
        th.addView(header(context, AlfaCyrillic.ui("Sahifa rangi")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 14, 21, 8));
        themeRow = new LinearLayout(context);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < AlfaCardStyle.THEMES.length; i++) {
            final int idx = i;
            View dot = new View(context);
            dot.setOnClickListener(v -> {
                theme = idx;
                updateThemeRow();
                schedulePreview();
            });
            themeRow.addView(dot, LayoutHelper.createLinear(0, 40, 1f, 3, 0, 3, 0));
        }
        th.addView(themeRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 16, 0, 16, 14));
        updateThemeRow();

        // ── yashirish ──
        LinearLayout hd = section(context);
        hiddenCell = new TextCheckCell(context);
        hiddenCell.setTextAndValueAndCheck(AlfaCyrillic.ui("Sahifani yashirish"),
                AlfaCyrillic.ui("Yoqilsa, ma'lumotlaringiz hech kimga ko'rinmaydi (o'chirilmaydi)"), card.hidden, true, false);
        hiddenCell.setOnClickListener(v -> hiddenCell.setChecked(!hiddenCell.isChecked()));
        hd.addView(hiddenCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // ── pastda katta «Saqlash» ──
        FrameLayout bottom = new FrameLayout(context);
        ThemeBind.backgroundColor(bottom, Theme.key_windowBackgroundWhite);
        saveButton = new ButtonWithCounterView(context, true, getResourceProvider());
        saveButton.setRoundRadius(12);
        saveButton.setText(AlfaCyrillic.ui("Saqlash"), false);
        saveButton.setOnClickListener(v -> save());
        bottom.addView(saveButton, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 48, Gravity.CENTER, 16, 10, 16, 10));
        root.addView(bottom, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 68, Gravity.BOTTOM));

        updateAddButton();
        updateCounter();
        updatePreview();
        updateSuggestions();
        initialState = state();
        loaded = true;
    }

    private View chip(Context context, String kind, String label, String prefix) {
        LinearLayout c = new LinearLayout(context);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(6), 0, dp(12), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText), 0.06f));
        c.setBackground(bg);
        ImageView ic = new ImageView(context);
        ic.setImageDrawable(brand(context, kind, AlfaCardStyle.themeColor(theme)));
        c.addView(ic, LayoutHelper.createLinear(26, 26));
        TextView t = new TextView(context);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        t.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(t, Theme.key_windowBackgroundWhiteBlackText);
        t.setText(label);
        c.addView(t, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 6, 0, 0, 0));
        c.setOnClickListener(v -> {
            // bo'sh qator bo'lsa — o'shani to'ldiramiz
            LinkRow target = null;
            for (LinkRow r : rows) {
                if (r.url.getText().toString().trim().isEmpty()) {
                    target = r;
                    break;
                }
            }
            if (target == null && rows.size() >= AlfaCard.MAX_LINKS) {
                BulletinFactory.of(this).createErrorBulletin(AlfaCyrillic.ui("Ko'pi bilan 8 ta havola")).show();
                return;
            }
            if (target == null) target = addLinkRow(context, "", "", false);
            if (target == null) return;
            target.url.setText(prefix);
            target.url.setSelection(target.url.length());
            target.url.requestFocus();
            AndroidUtilities.showKeyboard(target.url);
        });
        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 36, 0, 2, 8, 2);
        c.setLayoutParams(lp);
        return c;
    }

    /** «Qo'yish»: nusxalangan havolani qo'shadi (bufer faqat bosilganda o'qiladi). */
    private View pasteChip(Context context) {
        LinearLayout c = new LinearLayout(context);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(12), 0, dp(12), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(Theme.multAlpha(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4), 0.14f));
        c.setBackground(bg);
        TextView t = new TextView(context);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        t.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(t, Theme.key_windowBackgroundWhiteBlueText4);
        t.setText("📋 " + AlfaCyrillic.ui("Qo'yish"));
        c.addView(t);
        c.setOnClickListener(v -> {
            String clip = null;
            try {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(context);
                    if (cs != null) clip = cs.toString().trim();
                }
            } catch (Throwable ignore) {
            }
            String url = clip == null ? null : AlfaCard.normalizeUrl(firstLink(clip));
            if (url == null) {
                BulletinFactory.of(this).createErrorBulletin(AlfaCyrillic.ui("Buferda havola yo'q. Avval havolani nusxalang")).show();
                return;
            }
            addSuggested(url);
        });
        c.setLayoutParams(LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 36, 0, 2, 8, 2));
        return c;
    }

    private static final java.util.regex.Pattern LINK_IN_TEXT = java.util.regex.Pattern.compile(
            "(?i)(https?://[^\\s]+|(?<![\\w.@/])(?:www\\.)?[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.(?:com|uz|ru|me|io|org|net|tv|app|dev|site|shop|store|link|bio|ly)(?![a-z0-9-])(?:/[^\\s]*)?|(?<![\\w.@])@[a-z][a-z0-9_]{3,31}(?![a-z0-9_]))");

    private static String firstLink(String text) {
        if (text.length() > 2000) {
            text = text.substring(0, 2000); // juda uzun buferda regex UI oqimini osib qo'ymasin
        }
        java.util.regex.Matcher m = LINK_IN_TEXT.matcher(text);
        return m.find() ? m.group(1).replaceAll("[).,!?»]+$", "") : text;
    }

    private boolean hasUrl(String url) {
        for (LinkRow r : rows) {
            String n = AlfaCard.normalizeUrl(r.url.getText().toString().trim());
            if (n != null && n.equalsIgnoreCase(url)) return true;
        }
        return false;
    }

    private void addSuggested(String url) {
        if (hasUrl(url)) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, AlfaCyrillic.ui("Bu havola allaqachon bor")).show();
            return;
        }
        LinkRow target = null;
        for (LinkRow r : rows) {
            if (r.url.getText().toString().trim().isEmpty() || isPrefixOnly(r.url.getText().toString().trim())) {
                target = r;
                break;
            }
        }
        if (target == null) {
            if (rows.size() >= AlfaCard.MAX_LINKS) {
                BulletinFactory.of(this).createErrorBulletin(AlfaCyrillic.ui("Ko'pi bilan 8 ta havola")).show();
                return;
            }
            target = addLinkRow(getParentActivity(), "", "", false);
            if (target == null) return;
        }
        target.url.setText(url.replaceFirst("^https://", ""));
        updateSuggestions();
    }

    /** Telegram bio'dagi (kanal tavsifidagi) havolalar va shaxsiy kanal — bir bosishda qo'shish uchun takliflar. */
    private void updateSuggestions() {
        if (suggestBox == null || getParentActivity() == null) return;
        suggestBox.removeAllViews();
        java.util.LinkedHashSet<String> found = new java.util.LinkedHashSet<>();
        String about = null;
        if (chat != null) {
            TLRPC.ChatFull cf = getMessagesController().getChatFull(chat.id);
            if (cf != null) about = cf.about;
            else if (!fullRequested) {
                fullRequested = true;
                getMessagesController().loadFullChat(chat.id, classGuid, true);
                // to'liq ma'lumot kelishi bilan (chatInfoDidLoad) yoki 2/5 soniyadan keyin qayta urinamiz
                AndroidUtilities.runOnUIThread(this::updateSuggestions, 2000);
                AndroidUtilities.runOnUIThread(this::updateSuggestions, 5000);
            }
        } else {
            long me = getUserConfig().getClientUserId();
            TLRPC.UserFull uf = getMessagesController().getUserFull(me);
            if (uf == null && !fullRequested) {
                fullRequested = true;
                // callback fullUsers'ga yozilishidan oldin keladi — biroz kutib qayta o'qiymiz
                getMessagesController().loadFullUser(getUserConfig().getCurrentUser(), classGuid, true,
                        f -> AndroidUtilities.runOnUIThread(this::updateSuggestions, 300));
            }
            if (uf != null) {
                about = uf.about;
                if (uf.personal_channel_id != 0) {
                    TLRPC.Chat pc = getMessagesController().getChat(uf.personal_channel_id);
                    String pu = pc != null ? ChatObject.getPublicUsername(pc) : null;
                    if (pu != null) found.add("https://t.me/" + pu);
                }
            }
        }
        if (!TextUtils.isEmpty(about)) {
            java.util.regex.Matcher m = LINK_IN_TEXT.matcher(about);
            while (m.find()) {
                String n = AlfaCard.normalizeUrl(m.group(1).replaceAll("[).,!?»]+$", ""));
                if (n != null) found.add(n);
            }
        }
        int shownCount = 0;
        for (String url : found) {
            if (hasUrl(url) || shownCount >= 3) continue;
            TextView t = new TextView(getParentActivity());
            t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            ThemeBind.textColor(t, Theme.key_windowBackgroundWhiteBlueText4);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setText("+ " + AlfaCyrillic.uiFormat(chat != null ? "Tavsifdan: %s" : "Bio'dan: %s", url.replaceFirst("^https?://(www\\.)?", "")));
            t.setPadding(dp(21), dp(8), dp(21), dp(8));
            t.setBackground(Theme.getSelectorDrawable(false));
            t.setOnClickListener(v -> addSuggested(url));
            suggestBox.addView(t, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            shownCount++;
        }
    }

    private Drawable brand(Context context, String kind, int webColor) {
        Drawable fb = context.getResources().getDrawable(R.drawable.msg_link2).mutate();
        return new AlfaCardStyle.BrandDrawable(kind, "web".equals(kind) ? webColor : AlfaCard.kindColor(kind), fb);
    }

    @SuppressLint("ClickableViewAccessibility")
    private LinkRow addLinkRow(Context context, String url, String title, boolean focus) {
        if (rows.size() >= AlfaCard.MAX_LINKS) return null;
        LinkRow r = new LinkRow();
        r.view = new FrameLayout(context);

        // ≡ — ushlab surish
        ImageView handle = new ImageView(context);
        handle.setScaleType(ImageView.ScaleType.CENTER);
        handle.setImageResource(R.drawable.list_reorder);
        handle.setColorFilter(new android.graphics.PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon), android.graphics.PorterDuff.Mode.SRC_IN));
        handle.setContentDescription(AlfaCyrillic.ui("Surib tartiblash"));
        r.view.addView(handle, LayoutHelper.createFrame(40, 48, Gravity.LEFT | Gravity.TOP, 6, 2, 0, 0));
        attachDrag(handle, r);

        r.icon = new ImageView(context);
        r.view.addView(r.icon, LayoutHelper.createFrame(32, 32, Gravity.LEFT | Gravity.TOP, 46, 10, 0, 0));

        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        r.url = field(context, AlfaCyrillic.ui("Havola: instagram.com/… yoki @kanal"), false);
        r.url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        r.url.setFilters(new InputFilter[]{new InputFilter.LengthFilter(300)});
        r.url.setText(url);
        r.url.addTextChangedListener(watcher(r));
        r.url.setOnFocusChangeListener((v, has) -> {
            if (!has) validate(r, false);
        });
        col.addView(r.url, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        r.title = field(context, AlfaCyrillic.ui("Nomi (ixtiyoriy), masalan: Portfolio"), false);
        r.title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        r.title.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        r.title.setText(title == null ? "" : title);
        r.title.addTextChangedListener(watcher(null));
        col.addView(r.title, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 0));
        r.error = new TextView(context);
        r.error.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        ThemeBind.textColor(r.error, Theme.key_text_RedRegular);
        r.error.setVisibility(View.GONE);
        col.addView(r.error, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        r.view.addView(col, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 88, 0, 48, 8));

        ImageView remove = new ImageView(context);
        remove.setScaleType(ImageView.ScaleType.CENTER);
        remove.setImageResource(R.drawable.msg_close);
        remove.setColorFilter(new android.graphics.PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon), android.graphics.PorterDuff.Mode.SRC_IN));
        remove.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP));
        remove.setContentDescription(AlfaCyrillic.ui("O'chirish"));
        remove.setOnClickListener(v -> {
            rows.remove(r);
            linksBox.removeView(r.view);
            updateAddButton();
            schedulePreview();
            updateSuggestions();
        });
        r.view.addView(remove, LayoutHelper.createFrame(40, 40, Gravity.RIGHT | Gravity.TOP, 0, 6, 6, 0));

        linksBox.addView(r.view, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 4));
        rows.add(r);
        updateKind(r);
        updateAddButton();
        if (focus) {
            r.url.requestFocus();
            AndroidUtilities.showKeyboard(r.url);
        }
        schedulePreview();
        return r;
    }

    /**
     * ≡ dan ushlab yuqori/pastga surish. Surish paytida qatorlar faqat siljitib ko'rsatiladi (removeView touch'ni
     * bekor qilib yuboradi), haqiqiy tartib barmoq qo'yib yuborilganda o'zgaradi.
     */
    @SuppressLint("ClickableViewAccessibility")
    private void attachDrag(View handle, LinkRow r) {
        final float[] last = new float[1];
        final int[] target = new int[1];
        handle.setOnTouchListener((v, e) -> {
            int from = rows.indexOf(r);
            if (from < 0) return false;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    try {
                        handle.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP, android.view.HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                    } catch (Throwable ignore) {
                    }
                    last[0] = e.getRawY();
                    target[0] = from;
                    r.view.animate().cancel();
                    r.view.setTranslationY(0);
                    r.view.setElevation(dp(6));
                    ThemeBind.backgroundColor(r.view, Theme.key_windowBackgroundWhite);
                    if (scroll != null) scroll.requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float ty = r.view.getTranslationY() + (e.getRawY() - last[0]);
                    last[0] = e.getRawY();
                    View first = rows.get(0).view, lastRow = rows.get(rows.size() - 1).view;
                    ty = Math.max(first.getTop() - r.view.getTop(), Math.min(lastRow.getTop() - r.view.getTop(), ty));
                    r.view.setTranslationY(ty);
                    float center = r.view.getTop() + ty + r.view.getHeight() / 2f;
                    int to = from;
                    for (int i = 0; i < rows.size(); i++) {
                        View o = rows.get(i).view;
                        if (center >= o.getTop() && center < o.getBottom() + dp(8)) {
                            to = i;
                            break;
                        }
                    }
                    target[0] = to;
                    float shift = r.view.getHeight() + dp(8);
                    for (int i = 0; i < rows.size(); i++) {
                        if (i == from) continue;
                        float want = 0;
                        if (from < to && i > from && i <= to) want = -shift;
                        else if (to < from && i >= to && i < from) want = shift;
                        View o = rows.get(i).view;
                        if (o.getTranslationY() != want) o.animate().translationY(want).setDuration(120).start();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    if (scroll != null) scroll.requestDisallowInterceptTouchEvent(false);
                    final int to = target[0];
                    // tartibni touch tugagandan keyin o'zgartiramiz
                    AndroidUtilities.runOnUIThread(() -> {
                        for (LinkRow o : rows) {
                            o.view.animate().cancel();
                            o.view.setTranslationY(0);
                        }
                        r.view.setElevation(0);
                        r.view.setBackground(null);
                        int cur = rows.indexOf(r);
                        if (cur >= 0 && to != cur && to >= 0 && to < rows.size()) {
                            rows.remove(r);
                            rows.add(to, r);
                            linksBox.removeView(r.view);
                            linksBox.addView(r.view, to);
                        }
                        schedulePreview();
                    });
                    return true;
                }
            }
            return false;
        });
    }

    private TextWatcher watcher(LinkRow r) {
        return new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (r != null) {
                    updateKind(r);
                    if (r.error.getVisibility() == View.VISIBLE) validate(r, false);
                } else {
                    updateCounter();
                }
                schedulePreview();
            }
        };
    }

    private void updateKind(LinkRow r) {
        String k = AlfaCardStyle.kindOf(r.url.getText().toString());
        r.kind = k;
        r.icon.setImageDrawable(brand(r.icon.getContext(), k, AlfaCardStyle.themeColor(theme)));
    }

    /** true — to'g'ri (yoki bo'sh). Xato bo'lsa qator ostida qizil izoh. */
    private boolean validate(LinkRow r, boolean shake) {
        String raw = r.url.getText().toString().trim();
        boolean ok = raw.isEmpty() || isPrefixOnly(raw) || AlfaCard.normalizeUrl(raw) != null;
        r.error.setText(AlfaCyrillic.ui("Havola noto'g'ri. Masalan: instagram.com/ismingiz"));
        r.error.setVisibility(ok ? View.GONE : View.VISIBLE);
        if (!ok && shake) AndroidUtilities.shakeViewSpring(r.view, -6);
        return ok;
    }

    private static boolean isPrefixOnly(String s) {
        return s.equals("@") || s.equals("https://") || s.endsWith(".com/") || s.endsWith(".com/@");
    }

    private void updateCounter() {
        if (aboutCounter != null && aboutField != null) {
            aboutCounter.setText(aboutField.length() + "/" + AlfaCard.MAX_ABOUT);
        }
    }

    private void updateThemeRow() {
        if (themeRow == null) return;
        for (int i = 0; i < themeRow.getChildCount(); i++) {
            View dot = themeRow.getChildAt(i);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(AlfaCardStyle.THEMES[i]);
            if (i == theme) {
                d.setStroke(dp(3), Theme.getColor(Theme.key_windowBackgroundWhite));
            }
            View inner = dot;
            inner.setBackground(new android.graphics.drawable.LayerDrawable(new Drawable[]{ring(i == theme ? AlfaCardStyle.THEMES[i] : 0), d}) {{
                setLayerInset(1, dp(4), dp(4), dp(4), dp(4));
            }});
            dot.setContentDescription(AlfaCyrillic.ui("Rang") + " " + (i + 1));
        }
        for (LinkRow r : rows) updateKind(r);
    }

    private Drawable ring(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0);
        if (color != 0) g.setStroke(dp(2), color);
        return g;
    }

    private void schedulePreview() {
        AndroidUtilities.cancelRunOnUIThread(previewUpdater);
        AndroidUtilities.runOnUIThread(previewUpdater, 120);
    }

    private void updatePreview() {
        if (previewLinks == null || getParentActivity() == null) return;
        int accent = AlfaCardStyle.themeColor(theme);
        GradientDrawable band = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{accent, ColorUtils.blendARGB(accent, 0xFFFFFFFF, 0.25f)});
        previewBand.setBackground(band);
        String about = aboutField != null ? aboutField.getText().toString().trim() : "";
        previewAbout.setText(about.isEmpty() ? AlfaCyrillic.ui("(matn yo'q)") : about);
        previewLinks.removeAllViews();
        int shownCount = 0;
        for (LinkRow r : rows) {
            String raw = r.url.getText().toString().trim();
            if (raw.isEmpty() || isPrefixOnly(raw)) continue;
            String norm = AlfaCard.normalizeUrl(raw);
            AlfaCard.Link l = new AlfaCard.Link();
            l.url = norm != null ? norm : raw;
            l.title = r.title.getText().toString().trim();
            l.kind = r.kind;
            previewLinks.addView(AlfaCardSheet.linkRow(getParentActivity(), l, getResourceProvider(), accent, null),
                    LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 56, 0, 0, 0, 6));
            shownCount++;
        }
        if (shownCount == 0) {
            TextView t = info(getParentActivity(), AlfaCyrillic.ui("Havolalar shu yerda ko'rinadi"));
            t.setGravity(Gravity.CENTER);
            previewLinks.addView(t, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));
        }
        if (saveButton != null) {
            saveButton.setEnabled(true);
        }
    }

    private void updateAddButton() {
        if (addLinkButton != null) {
            addLinkButton.setVisibility(rows.size() >= AlfaCard.MAX_LINKS ? View.GONE : View.VISIBLE);
        }
    }

    private EditTextBoldCursor field(Context context, String hint, boolean multiline) {
        EditTextBoldCursor f = new EditTextBoldCursor(context);
        f.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        ThemeBind.hintTextColor(f, Theme.key_windowBackgroundWhiteHintText);
        ThemeBind.textColor(f, Theme.key_windowBackgroundWhiteBlackText);
        f.setBackgroundDrawable(null);
        ThemeBind.lineColors(f, Theme.key_windowBackgroundWhiteInputField, Theme.key_windowBackgroundWhiteInputFieldActivated, Theme.key_text_RedRegular, getResourceProvider());
        f.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        if (multiline) {
            f.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            f.setMaxLines(4);
        } else {
            f.setSingleLine(true);
        }
        f.setHint(hint);
        f.setPadding(0, dp(6), 0, dp(8));
        f.setGravity(LocaleController.isRTL ? Gravity.RIGHT : Gravity.LEFT);
        ThemeBind.cursorColor(f, Theme.key_windowBackgroundWhiteBlackText);
        f.setCursorSize(dp(20));
        f.setCursorWidth(1.5f);
        return f;
    }

    private TextView header(Context context, String text) {
        TextView t = new TextView(context);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        t.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(t, Theme.key_windowBackgroundWhiteBlueHeader);
        t.setText(text);
        return t;
    }

    private TextView info(Context context, String text) {
        TextView t = new TextView(context);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        ThemeBind.textColor(t, Theme.key_windowBackgroundWhiteGrayText4);
        t.setLineSpacing(dp(2), 1f);
        t.setText(text);
        return t;
    }

    private String state() {
        StringBuilder sb = new StringBuilder();
        sb.append(aboutField != null ? aboutField.getText().toString().trim() : "").append('\u0001');
        for (LinkRow r : rows) {
            String s = r.url.getText().toString().trim();
            if (!s.isEmpty() && !isPrefixOnly(s)) sb.append(s).append('\u0003').append(r.title.getText().toString().trim()).append('\u0002');
        }
        sb.append(hiddenCell != null && hiddenCell.isChecked()).append('\u0001').append(theme);
        return sb.toString();
    }

    private void save() {
        if (!loaded || saving) return;
        AlfaCard.Card card = new AlfaCard.Card();
        card.about = aboutField.getText().toString().trim();
        LinkRow firstBad = null;
        for (LinkRow r : rows) {
            String raw = r.url.getText().toString().trim();
            if (raw.isEmpty() || isPrefixOnly(raw)) continue;
            String url = AlfaCard.normalizeUrl(raw);
            if (url == null) {
                validate(r, true);
                if (firstBad == null) firstBad = r;
                continue;
            }
            AlfaCard.Link l = new AlfaCard.Link();
            l.url = url;
            l.title = r.title.getText().toString().trim();
            card.links.add(l);
        }
        if (firstBad != null) {
            firstBad.url.requestFocus();
            scroll.smoothScrollTo(0, Math.max(0, linksBox.getTop() + firstBad.view.getTop() - dp(60)));
            return;
        }
        card.hidden = hiddenCell.isChecked();
        card.theme = theme;
        saving = true;
        saveButton.setLoading(true);
        AlfaCard.save(currentAccount, channel, card, (saved, error) -> {
            saving = false;
            if (isFinishing()) return;
            saveButton.setLoading(false);
            if (saved == null) {
                BulletinFactory.of(this).createErrorBulletin(error != null ? error : AlfaCyrillic.ui("Saqlab bo'lmadi")).show();
                return;
            }
            initialState = state();
            AndroidUtilities.hideKeyboard(fragmentView);
            // xabar shu oyna yopilgandan keyin ko'rinadigan (oldingi) oynada chiqsin
            BaseFragment last = getParentLayout() != null ? getParentLayout().getBackgroundFragment() : null;
            finishFragment();
            if (last == null) return;
            BulletinFactory.of(last).createSimpleBulletin(R.raw.contact_check, AlfaCyrillic.ui(chat != null ? "Kanal sahifasi saqlandi" : "AlfaGram sahifangiz saqlandi")).show();
        });
    }

    @Override
    public void onFragmentDestroy() {
        AndroidUtilities.cancelRunOnUIThread(previewUpdater);
        super.onFragmentDestroy();
    }

    @Override
    public boolean isSwipeBackEnabled(MotionEvent event) {
        // saqlanmagan o'zgarish bo'lsa, surib yopish ham so'rovsiz yo'qotmasin (orqaga tugmasi so'raydi)
        return !(loaded && !state().equals(initialState)) && super.isSwipeBackEnabled(event);
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (loaded && !saving && !state().equals(initialState)) {
            if (invoked) {
                AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity(), getResourceProvider());
                b.setTitle(AlfaCyrillic.ui("O'zgarishlar saqlanmadi"));
                b.setMessage(AlfaCyrillic.ui("Saqlamasdan chiqasizmi?"));
                b.setPositiveButton(AlfaCyrillic.ui("Saqlash"), (d, w) -> save());
                b.setNegativeButton(AlfaCyrillic.ui("Chiqish"), (d, w) -> {
                    initialState = state();
                    finishFragment();
                });
                showDialog(b.create());
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }
}
