package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AlfaCard;
import org.telegram.messenger.AlfaCardStyle;
import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.AlfaLink;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.browser.Browser;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.AlfaCardEditActivity;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

/**
 * AlfaGram sahifasi oynasi: alfagram.uz/&lt;username&gt; havolasi bosilganda (yoki profildagi «AlfaGram havolasi»)
 * ilovaning o'zida ochiladi. Odam yoki ochiq kanal/guruh: Telegram ma'lumotlari (ism, rasm) + egasi AlfaGram'da
 * qo'shgan «Men haqimda», havolalar va sahifa rangi. Egasiga — «Tahrirlash» va statistika.
 */
public class AlfaCardSheet extends BottomSheet {

    private final BaseFragment fragment;
    private final int account;
    private final TLRPC.User user;      // odam sahifasi
    private final TLRPC.Chat chat;      // kanal/guruh sahifasi
    private final String channel;       // kanal username (chat != null)
    private final boolean mine;
    private final boolean fromProfile;
    private final Theme.ResourcesProvider rp;
    private final LinearLayout content;
    private final GradientDrawable headerBg;
    private final TextView handle;
    private final BackupImageView avatar;
    private final TextView statsChip;
    private int accent = AlfaCardStyle.themeColor(0);
    private boolean dismissedOnce;
    private boolean viewCounted;
    private AlfaCard.Card shown;
    private AlfaCard.Card ownChannel;

    /**
     * alfagram.uz/&lt;username&gt; havolasidan: odam yoki sahifasi bor kanal bo'lsa — shu oyna; bot, sahifasiz
     * kanal yoki topilmasa — fallback (odatdagi Telegram yo'li).
     */
    public static void openFromLink(BaseFragment fragment, String username, Runnable fallback) {
        if (fragment == null || fragment.getParentActivity() == null || TextUtils.isEmpty(username)) {
            if (fallback != null) fallback.run();
            return;
        }
        final int account = fragment.getCurrentAccount();
        final MessagesController mc = MessagesController.getInstance(account);
        final AlertDialogLoading loading = new AlertDialogLoading(fragment);
        mc.getUserNameResolver().resolve(username, peerId -> {
            if (loading.cancelled) return;   // foydalanuvchi kutishni bekor qildi
            if (fragment.getParentActivity() == null) {
                loading.dismiss();
                return;
            }
            if (peerId != null && peerId > 0) {
                loading.dismiss();
                TLRPC.User u = mc.getUser(peerId);
                if (u == null || u.bot) {
                    if (fallback != null) fallback.run();
                } else {
                    show(fragment, u, false);
                }
                return;
            }
            TLRPC.Chat c = peerId != null && peerId < 0 ? mc.getChat(-peerId) : null;
            String cu = c != null ? ChatObject.getPublicUsername(c) : null;
            if (cu == null) {
                loading.dismiss();
                if (fallback != null) fallback.run();
                return;
            }
            // kanal: sahifasi bo'lsa — oyna, bo'lmasa — odatdagidek kanalning o'zi
            AlfaCard.fetchChannel(cu, (card, error) -> {
                if (loading.cancelled) return;
                loading.dismiss();
                if (fragment.getParentActivity() == null) return;
                if (card != null && !card.isEmpty()) {
                    showChannel(fragment, c, false);
                } else if (fallback != null) {
                    fallback.run();
                }
            });
        });
        loading.showDelayed();
    }

    public static void show(BaseFragment fragment, TLRPC.User user, boolean fromProfile) {
        if (fragment == null || fragment.getParentActivity() == null || user == null) return;
        new AlfaCardSheet(fragment, user, null, fromProfile).show();
    }

    public static void showChannel(BaseFragment fragment, TLRPC.Chat chat, boolean fromProfile) {
        if (fragment == null || fragment.getParentActivity() == null || chat == null || ChatObject.getPublicUsername(chat) == null) return;
        new AlfaCardSheet(fragment, null, chat, fromProfile).show();
    }

    /** O'zimning sahifam (Sozlamalar → «Mening AlfaGram havolam»). */
    public static void showMine(BaseFragment fragment) {
        if (fragment == null) return;
        TLRPC.User me = UserConfig.getInstance(fragment.getCurrentAccount()).getCurrentUser();
        if (me == null || AlfaLink.linkFor(me) == null) {
            AlfaLink.showMine(fragment); // username yo'q — o'rnatishni taklif qiladi
            return;
        }
        show(fragment, me, false);
    }

    private AlfaCardSheet(BaseFragment fragment, TLRPC.User user, TLRPC.Chat chat, boolean fromProfile) {
        super(fragment.getParentActivity(), false, fragment.getResourceProvider());
        this.fragment = fragment;
        this.account = fragment.getCurrentAccount();
        this.user = user;
        this.chat = chat;
        this.channel = chat != null ? ChatObject.getPublicUsername(chat) : null;
        // kanal sahifasini faqat kanal egasi (yaratuvchisi) tahrirlaydi
        this.mine = user != null ? UserObject.isUserSelf(user) : chat.creator;
        this.fromProfile = fromProfile;
        this.rp = fragment.getResourceProvider();
        fixNavigationBar(Theme.getColor(Theme.key_dialogBackground, rp));
        setBackgroundColor(Theme.getColor(Theme.key_dialogBackground, rp));

        Activity a = fragment.getParentActivity();
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, 0, 0, dp(12));

        // ── sarlavha: rangli tasma, rasm, ism, havola ──
        View band = new View(a);
        headerBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, gradient(accent));
        headerBg.setCornerRadii(new float[]{dp(12), dp(12), dp(12), dp(12), 0, 0, 0, 0});
        band.setBackground(headerBg);
        root.addView(band, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 76));

        FrameLayout avatarWrap = new FrameLayout(a);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Theme.getColor(Theme.key_dialogBackground, rp));
        avatarWrap.setBackground(ring);
        avatar = new BackupImageView(a);
        avatar.setRoundRadius(dp(42));
        AvatarDrawable ad = new AvatarDrawable();
        if (user != null) {
            ad.setInfo(account, user);
            avatar.setForUserOrChat(user, ad);
        } else {
            ad.setInfo(account, chat);
            avatar.setForUserOrChat(chat, ad);
        }
        avatarWrap.addView(avatar, LayoutHelper.createFrame(84, 84, Gravity.CENTER));
        root.addView(avatarWrap, LayoutHelper.createLinear(92, 92, Gravity.CENTER_HORIZONTAL, 0, -46, 0, 0));

        TextView name = new TextView(a);
        name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 21);
        name.setTypeface(AndroidUtilities.bold());
        name.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setText(user != null ? UserObject.getUserName(user) : chat.title);
        root.addView(name, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 20, 8, 20, 0));

        final String link = linkUrl();
        handle = new TextView(a);
        handle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        handle.setTypeface(AndroidUtilities.bold());
        handle.setGravity(Gravity.CENTER);
        handle.setText(link != null ? link.replace("https://", "") : "");
        handle.setPadding(dp(12), dp(5), dp(12), dp(5));
        if (link != null) {
            handle.setOnClickListener(v -> AlfaLink.show(fragment, AlfaCyrillic.ui(mine && user != null ? "Mening AlfaGram havolam" : "AlfaGram havolasi"), link, mine && user != null));
        }
        root.addView(handle, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 6, 0, 0));

        // egasiga: bu haftalik statistika (bosilsa — batafsil)
        statsChip = new TextView(a);
        statsChip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        statsChip.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, rp));
        statsChip.setGravity(Gravity.CENTER);
        statsChip.setPadding(dp(12), dp(6), dp(12), dp(6));
        statsChip.setVisibility(View.GONE);
        statsChip.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, rp), Theme.RIPPLE_MASK_ROUNDRECT_6DP));
        statsChip.setOnClickListener(v -> AlfaCardStatsSheet.show(fragment, channel, accent));
        root.addView(statsChip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 4, 0, 0));

        // ── AlfaGram sahifasi mazmuni (yuklanadi) ──
        content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(content, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) {{
            topMargin = dp(14);
            leftMargin = dp(16);
            rightMargin = dp(16);
        }});
        final int maxH = (int) (AndroidUtilities.displaySize.y * 0.45f);
        scroll.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (scroll.getHeight() > maxH) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) scroll.getLayoutParams();
                if (lp.height != maxH) {
                    lp.height = maxH;
                    lp.weight = 0;
                    scroll.setLayoutParams(lp);
                }
            }
        });

        // ── tugmalar ──
        ButtonWithCounterView primary = new ButtonWithCounterView(a, true, rp);
        primary.setRoundRadius(12);
        if (mine) {
            primary.setText(AlfaCyrillic.ui("Tahrirlash"), false);
            primary.setOnClickListener(v -> {
                dismiss();
                fragment.presentFragment(chat != null ? new AlfaCardEditActivity(chat) : new AlfaCardEditActivity());
            });
        } else if (user != null) {
            primary.setText(AlfaCyrillic.ui("Xabar yozish"), false);
            primary.setOnClickListener(v -> {
                dismiss();
                Bundle args = new Bundle();
                args.putLong("user_id", user.id);
                fragment.presentFragment(new ChatActivity(args));
            });
        } else {
            primary.setText(AlfaCyrillic.ui(ChatObject.isChannelAndNotMegaGroup(chat) ? "Kanalni ochish" : "Guruhni ochish"), false);
            primary.setOnClickListener(v -> {
                dismiss();
                Bundle args = new Bundle();
                args.putLong("chat_id", chat.id);
                fragment.presentFragment(new ChatActivity(args));
            });
        }
        root.addView(primary, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 16, 14, 16, 0));

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        if (!fromProfile && !(mine && user != null)) {
            row.addView(smallButton(a, AlfaCyrillic.ui("Profil"), v -> {
                dismiss();
                Bundle args = new Bundle();
                if (user != null) args.putLong("user_id", user.id);
                else args.putLong("chat_id", chat.id);
                fragment.presentFragment(new ProfileActivity(args));
            }), LayoutHelper.createLinear(0, 44, 1f, 0, 0, 8, 0));
        }
        if (link != null) {
            row.addView(smallButton(a, AlfaCyrillic.ui("QR vizitka"), v -> AlfaCardVizitka.show(fragment, avatar, nameText(), link, shown, accent)),
                    LayoutHelper.createLinear(0, 44, 1f, 0, 0, 8, 0));
            row.addView(smallButton(a, AlfaCyrillic.ui("Ulashish"), v -> AlfaLink.show(fragment, AlfaCyrillic.ui(mine && user != null ? "Mening AlfaGram havolam" : "AlfaGram havolasi"), link, mine && user != null)),
                    LayoutHelper.createLinear(0, 44, 1f));
        }
        if (row.getChildCount() > 0) {
            root.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44, 16, 8, 16, 0));
        }

        setCustomView(root);
        applyAccent(accent);

        AlfaCard.Card cached = user != null ? AlfaCard.cached(user.id) : AlfaCard.cachedChannel(channel);
        if (cached != null) {
            bind(cached, null);
        } else {
            showLoading();
        }
        load();
        if (mine) loadStats();
    }

    private String nameText() {
        return user != null ? UserObject.getUserName(user) : chat.title;
    }

    private String linkUrl() {
        if (user != null) return AlfaLink.linkFor(user);
        return channel != null ? AlfaLink.BASE + channel : null;
    }

    private View smallButton(Context a, String text, View.OnClickListener l) {
        ButtonWithCounterView b = new ButtonWithCounterView(a, false, rp);
        b.setRoundRadius(12);
        b.setText(text, false);
        b.setOnClickListener(l);
        return b;
    }

    static int[] gradient(int color) {
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(color, hsl);
        float[] h2 = hsl.clone();
        h2[0] = (h2[0] + 28) % 360;
        h2[2] = Math.min(0.62f, h2[2] + 0.06f);
        return new int[]{color, ColorUtils.HSLToColor(h2)};
    }

    private void applyAccent(int color) {
        accent = color;
        headerBg.setColors(gradient(color));
        handle.setTextColor(color);
        GradientDrawable chip = new GradientDrawable();
        chip.setCornerRadius(dp(14));
        chip.setColor(ColorUtils.setAlphaComponent(color, 0x22));
        handle.setBackground(chip);
    }

    private void loadStats() {
        // tasdiqlanmagan bo'lsa jim kirish qilmaymiz — statistika faqat token bor bo'lganda
        if (!AlfaCard.hasToken(account)) return;
        AlfaCard.stats(account, channel, (s, error) -> {
            if (dismissedOnce || s == null) return;
            statsChip.setText(AlfaCyrillic.uiFormat("Bu hafta: %d ko'rish · %d bosish ›", s.weekViews, s.weekClicks));
            statsChip.setVisibility(View.VISIBLE);
        });
    }

    private void load() {
        Runnable after = () -> {
            // egasi o'zini sanamaydi
            if (!mine && !viewCounted && shown != null && !shown.isEmpty()) {
                viewCounted = true;
                AlfaCard.countView(user != null ? user.id : 0, channel);
            }
        };
        AlfaCard.Result<AlfaCard.Card> cb = (card, error) -> {
            if (dismissedOnce) return;
            if (card != null || content.getChildCount() == 0 || content.getTag() == null) {
                bind(card, error);
            }
            after.run();
        };
        if (user != null) {
            AlfaCard.fetch(user.id, cb);
        } else if (mine && AlfaCard.hasToken(account)) {
            // kanal egasi: yashirin bo'lsa ham o'z sahifasini ko'radi; egaligi tasdiqlanmagan bo'lsa — ochiq ko'rinish
            AlfaCard.channelMine(account, channel, (card, error) -> {
                if (dismissedOnce) return;
                if (card != null) {
                    ownChannel = card;
                    cb.done(card, null);
                } else {
                    AlfaCard.fetchChannel(channel, cb);
                }
            });
        } else {
            AlfaCard.fetchChannel(channel, cb);
        }
    }

    private void showLoading() {
        content.removeAllViews();
        content.setTag(null);
        RadialProgressView progress = new RadialProgressView(getContext(), rp);
        progress.setSize(dp(28));
        content.addView(progress, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 72));
    }

    private void bind(AlfaCard.Card card, String error) {
        content.removeAllViews();
        Activity a = fragment.getParentActivity();
        if (a == null) return;
        content.setTag(card != null ? Boolean.TRUE : null);

        if (card == null) {
            TextView err = infoText(a, error != null ? error : AlfaCyrillic.ui("Yuklab bo'lmadi"));
            err.setGravity(Gravity.CENTER);
            content.addView(err, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 4, 8, 8));
            TextView retry = new TextView(a);
            retry.setText(AlfaCyrillic.ui("Qayta urinish"));
            retry.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            retry.setTypeface(AndroidUtilities.bold());
            retry.setTextColor(Theme.getColor(Theme.key_dialogTextBlue, rp));
            retry.setGravity(Gravity.CENTER);
            retry.setPadding(dp(12), dp(8), dp(12), dp(8));
            retry.setOnClickListener(v -> {
                showLoading();
                load();
            });
            content.addView(retry, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
            return;
        }

        boolean hiddenMine = false;
        if (mine && chat != null && ownChannel != null) {
            card = ownChannel;
            hiddenMine = card.hidden;
            if (hiddenMine) {
                TextView h = infoText(a, AlfaCyrillic.ui("🙈 Kanal sahifasi yashirilgan — uni hech kim ko'rmaydi. Ochish uchun «Tahrirlash» → «Sahifani yashirish»ni o'chiring."));
                h.setGravity(Gravity.CENTER);
                content.addView(h, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 0, 8, 12));
            }
        } else if (mine && user != null) {
            // ochiq API yashirin sahifani bermaydi — egasiga o'z (haqiqiy) holatini ko'rsatamiz
            AlfaCard.Card o = AlfaCard.ownCard(account);
            if (o != null) card = o;
            hiddenMine = AlfaCard.ownHidden(account);
            if (hiddenMine) {
                TextView h = infoText(a, AlfaCyrillic.ui("🙈 Sahifangiz yashirilgan — uni hech kim ko'rmaydi. Ochish uchun «Tahrirlash» → «Sahifani yashirish»ni o'chiring."));
                h.setGravity(Gravity.CENTER);
                content.addView(h, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 0, 8, 12));
            }
        }
        shown = card;
        applyAccent(AlfaCardStyle.themeColor(card.theme));

        if (card.isEmpty()) {
            if (hiddenMine) return;
            String text;
            if (mine) {
                text = user != null
                        ? AlfaCyrillic.ui("Sahifangiz hali bo'sh. «Tahrirlash»ni bosib, o'zingiz haqingizda yozing va YouTube, Instagram, portfolio havolalaringizni qo'shing — ular alfagram.uz sahifangizda va AlfaGram'da ko'rinadi.")
                        : AlfaCyrillic.ui("Kanal sahifasi hali bo'sh. «Tahrirlash»ni bosib, kanal haqida yozing va reklama, aloqa, boshqa kanallaringiz havolalarini qo'shing.");
            } else {
                text = AlfaCyrillic.uiFormat("%s hali AlfaGram sahifasiga hech narsa qo'shmagan.", user != null ? UserObject.getFirstName(user) : chat.title);
            }
            TextView empty = infoText(a, text);
            empty.setGravity(Gravity.CENTER);
            content.addView(empty, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 4, 8, 4));
            return;
        }

        if (!TextUtils.isEmpty(card.about)) {
            TextView about = new TextView(a);
            about.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            about.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
            about.setLineSpacing(dp(2), 1f);
            about.setGravity(Gravity.CENTER);
            about.setTextIsSelectable(true);
            about.setText(card.about);
            content.addView(about, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 0, 8, 14));
        }

        for (AlfaCard.Link l : card.links) {
            View r = linkRow(a, l, rp, accent, () -> {
                // faqat http(s) — boshqalar saqlagan havola tg://, intent:// bo'lib qolmasin
                String safe = AlfaCard.normalizeUrl(l.url);
                if (safe == null || !(safe.startsWith("https://") || safe.startsWith("http://"))) return;
                if (!mine) AlfaCard.countClick(user != null ? user.id : 0, channel, l.url);
                dismiss();
                Browser.openUrl(a, safe);
            });
            r.setOnLongClickListener(v -> {
                AndroidUtilities.addToClipboard(l.url);
                BulletinFactory.of(getContainer(), rp).createSimpleBulletin(R.raw.copy, AlfaCyrillic.ui("Havola nusxalandi")).show();
                return true;
            });
            content.addView(r, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 64, 0, 0, 0, 8));
        }

        TextView note = infoText(a, mine
                ? AlfaCyrillic.ui("Buni faqat siz o'zgartira olasiz. Telegram profilingizga qo'shilmaydi.")
                : AlfaCyrillic.ui("Bu ma'lumotni egasi AlfaGram'da qo'shgan, u Telegram profilining qismi emas."));
        note.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        note.setGravity(Gravity.CENTER);
        content.addView(note, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 6, 8, 0));
    }

    /** Havola kartochkasi: brend belgisi, nom, manzil, «↗». Tahrirlash oynasidagi ko'rinishda ham ishlatiladi. */
    public static View linkRow(Context a, AlfaCard.Link l, Theme.ResourcesProvider rp, int accent, Runnable onClick) {
        FrameLayout row = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(Theme.multAlpha(Theme.getColor(Theme.key_dialogTextBlack, rp), 0.055f));
        bg.setStroke(dp(1), ColorUtils.setAlphaComponent(accent, 0x30));
        row.setBackground(bg);
        row.setForeground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, rp), Theme.RIPPLE_MASK_ROUNDRECT_6DP));

        String kind = !TextUtils.isEmpty(l.kind) && !"web".equals(l.kind) ? l.kind : AlfaCardStyle.kindOf(l.url);
        ImageView icon = new ImageView(a);
        Drawable fallback = a.getResources().getDrawable(R.drawable.msg_link2).mutate();
        icon.setImageDrawable(new AlfaCardStyle.BrandDrawable(kind, "web".equals(kind) ? accent : AlfaCard.kindColor(kind), fallback));
        row.addView(icon, LayoutHelper.createFrame(40, 40, Gravity.LEFT | Gravity.CENTER_VERTICAL, 12, 0, 0, 0));

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = new TextView(a);
        t1.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        t1.setTypeface(AndroidUtilities.bold());
        t1.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        t1.setSingleLine(true);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        t1.setText(!TextUtils.isEmpty(l.title) ? l.title : AlfaCard.kindName(kind));
        texts.addView(t1);
        TextView t2 = new TextView(a);
        t2.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        t2.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, rp));
        t2.setSingleLine(true);
        t2.setEllipsize(TextUtils.TruncateAt.END);
        t2.setText(!TextUtils.isEmpty(l.label) ? l.label : l.url.replaceFirst("^https?://(www\\.)?", ""));
        texts.addView(t2);
        row.addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 64, 0, 44, 0));

        TextView go = new TextView(a);
        go.setText("↗");
        go.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        go.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, rp));
        row.addView(go, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 16, 0));

        if (onClick != null) row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private TextView infoText(Activity a, String text) {
        TextView t = new TextView(a);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        t.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, rp));
        t.setLineSpacing(dp(2), 1f);
        t.setText(text);
        return t;
    }

    @Override
    public void dismiss() {
        dismissedOnce = true;
        super.dismiss();
    }

    /** Odam topilguncha kichik yuklanish oynasi (tez topilsa ko'rinmaydi). */
    private static class AlertDialogLoading {
        private final BaseFragment fragment;
        private org.telegram.ui.ActionBar.AlertDialog dialog;
        private boolean done;
        boolean cancelled;

        AlertDialogLoading(BaseFragment fragment) {
            this.fragment = fragment;
        }

        void showDelayed() {
            AndroidUtilities.runOnUIThread(() -> {
                if (done || fragment.getParentActivity() == null) return;
                dialog = new org.telegram.ui.ActionBar.AlertDialog(fragment.getParentActivity(), org.telegram.ui.ActionBar.AlertDialog.ALERT_TYPE_SPINNER);
                dialog.setCanCancel(true);
                dialog.setOnCancelListener(d -> {
                    cancelled = true;
                    done = true;
                });
                dialog.show();
            }, 400);
        }

        void dismiss() {
            done = true;
            if (dialog != null) {
                try {
                    dialog.dismiss();
                } catch (Throwable ignore) {
                }
                dialog = null;
            }
        }
    }
}
