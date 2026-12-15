package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.app.Activity;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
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

import org.telegram.messenger.AlfaCard;
import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.AlfaLink;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageLocation;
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
 * ilovaning o'zida ochiladi. Telegram ma'lumotlari (ism, rasm) + egasi AlfaGram'da qo'shgan «Men haqimda» va havolalar.
 * O'z sahifasida — «Tahrirlash».
 */
public class AlfaCardSheet extends BottomSheet {

    private final BaseFragment fragment;
    private final int account;
    private final TLRPC.User user;
    private final boolean mine;
    private final boolean fromProfile;
    private final Theme.ResourcesProvider rp;
    private final LinearLayout content;
    private boolean dismissedOnce;

    /**
     * alfagram.uz/&lt;username&gt; havolasidan: odam bo'lsa — shu oyna, kanal/guruh/bot yoki topilmasa — fallback
     * (odatdagi Telegram yo'li).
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
            loading.dismiss();
            TLRPC.User u = peerId != null && peerId > 0 ? mc.getUser(peerId) : null;
            if (u == null || u.bot || fragment.getParentActivity() == null) {
                if (fallback != null) fallback.run();
                return;
            }
            show(fragment, u, false);
        });
        loading.showDelayed();
    }

    public static void show(BaseFragment fragment, TLRPC.User user, boolean fromProfile) {
        if (fragment == null || fragment.getParentActivity() == null || user == null) return;
        new AlfaCardSheet(fragment, user, fromProfile).show();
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

    private AlfaCardSheet(BaseFragment fragment, TLRPC.User user, boolean fromProfile) {
        super(fragment.getParentActivity(), false, fragment.getResourceProvider());
        this.fragment = fragment;
        this.account = fragment.getCurrentAccount();
        this.user = user;
        this.mine = UserObject.isUserSelf(user);
        this.fromProfile = fromProfile;
        this.rp = fragment.getResourceProvider();
        fixNavigationBar(Theme.getColor(Theme.key_dialogBackground, rp));

        Activity a = fragment.getParentActivity();
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(20), dp(16), dp(12));

        // ── sarlavha: rasm, ism, @username ──
        BackupImageView avatar = new BackupImageView(a);
        avatar.setRoundRadius(dp(40));
        AvatarDrawable ad = new AvatarDrawable();
        ad.setInfo(account, user);
        avatar.setForUserOrChat(user, ad);
        root.addView(avatar, LayoutHelper.createLinear(80, 80, Gravity.CENTER_HORIZONTAL));

        TextView name = new TextView(a);
        name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        name.setTypeface(AndroidUtilities.bold());
        name.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setText(UserObject.getUserName(user));
        root.addView(name, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 0));

        String link = AlfaLink.linkFor(user);
        TextView handle = new TextView(a);
        handle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        handle.setTextColor(Theme.getColor(Theme.key_dialogTextBlue, rp));
        handle.setGravity(Gravity.CENTER);
        handle.setText(link != null ? link.replace("https://", "") : "@" + UserObject.getPublicUsername(user));
        handle.setPadding(dp(8), dp(4), dp(8), dp(4));
        handle.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, rp), Theme.RIPPLE_MASK_ROUNDRECT_6DP));
        if (link != null) {
            handle.setOnClickListener(v -> AlfaLink.show(fragment, AlfaCyrillic.ui(mine ? "Mening AlfaGram havolam" : "AlfaGram havolasi"), link, mine));
        }
        root.addView(handle, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 2, 0, 0));

        // ── AlfaGram sahifasi mazmuni (yuklanadi) ──
        content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(content, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) {{
            topMargin = dp(16);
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
                fragment.presentFragment(new AlfaCardEditActivity());
            });
        } else {
            primary.setText(AlfaCyrillic.ui("Xabar yozish"), false);
            primary.setOnClickListener(v -> {
                dismiss();
                Bundle args = new Bundle();
                args.putLong("user_id", user.id);
                fragment.presentFragment(new ChatActivity(args));
            });
        }
        root.addView(primary, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 12, 0, 0));

        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        if (!mine && !fromProfile) {
            ButtonWithCounterView profile = new ButtonWithCounterView(a, false, rp);
            profile.setRoundRadius(12);
            profile.setText(AlfaCyrillic.ui("Profil"), false);
            profile.setOnClickListener(v -> {
                dismiss();
                Bundle args = new Bundle();
                args.putLong("user_id", user.id);
                fragment.presentFragment(new ProfileActivity(args));
            });
            row.addView(profile, LayoutHelper.createLinear(0, 44, 1f, 0, 0, 8, 0));
        }
        if (link != null) {
            ButtonWithCounterView share = new ButtonWithCounterView(a, false, rp);
            share.setRoundRadius(12);
            share.setText(AlfaCyrillic.ui("Ulashish"), false);
            share.setOnClickListener(v -> AlfaLink.show(fragment, AlfaCyrillic.ui(mine ? "Mening AlfaGram havolam" : "AlfaGram havolasi"), link, mine));
            row.addView(share, LayoutHelper.createLinear(0, 44, 1f));
        }
        if (row.getChildCount() > 0) {
            root.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44, 0, 8, 0, 0));
        }

        setCustomView(root);

        AlfaCard.Card cached = AlfaCard.cached(user.id);
        if (cached != null) {
            bind(cached, null);
        } else {
            showLoading();
        }
        load();
    }

    private void load() {
        AlfaCard.fetch(user.id, (card, error) -> {
            if (dismissedOnce) return;
            if (card != null || content.getChildCount() == 0 || content.getTag() == null) {
                bind(card, error);
            }
        });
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
        if (mine) {
            // ochiq API yashirin sahifani bermaydi — egasiga o'z (haqiqiy) holatini ko'rsatamiz
            AlfaCard.Card o = AlfaCard.ownCard(fragment.getCurrentAccount());
            if (o != null) card = o;
            hiddenMine = AlfaCard.ownHidden(fragment.getCurrentAccount());
            if (hiddenMine) {
                TextView h = infoText(a, AlfaCyrillic.ui("🙈 Sahifangiz yashirilgan — uni hech kim ko'rmaydi. Ochish uchun «Tahrirlash» → «Sahifani yashirish»ni o'chiring."));
                h.setGravity(Gravity.CENTER);
                content.addView(h, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 0, 8, 12));
            }
        }

        if (card.isEmpty()) {
            if (hiddenMine) return;
            String text = mine
                    ? AlfaCyrillic.ui("Sahifangiz hali bo'sh. «Tahrirlash»ni bosib, o'zingiz haqingizda yozing va YouTube, Instagram, portfolio havolalaringizni qo'shing — ular alfagram.uz sahifangizda va AlfaGram'da ko'rinadi.")
                    : AlfaCyrillic.uiFormat("%s hali AlfaGram sahifasiga hech narsa qo'shmagan.", UserObject.getFirstName(user));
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
            content.addView(about, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 0, 8, 12));
        }

        for (AlfaCard.Link l : card.links) {
            content.addView(linkRow(a, l), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 60, 0, 0, 0, 6));
        }

        TextView note = infoText(a, mine
                ? AlfaCyrillic.ui("Buni faqat siz o'zgartira olasiz. Telegram profilingizga qo'shilmaydi.")
                : AlfaCyrillic.ui("Bu ma'lumotni egasi AlfaGram'da qo'shgan, u Telegram profilining qismi emas."));
        note.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        note.setGravity(Gravity.CENTER);
        content.addView(note, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 8, 6, 8, 0));
    }

    private View linkRow(Activity a, AlfaCard.Link l) {
        FrameLayout row = new FrameLayout(a);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(Theme.multAlpha(Theme.getColor(Theme.key_dialogTextBlack, rp), 0.06f));
        row.setBackground(bg);
        row.setForeground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector, rp), Theme.RIPPLE_MASK_ROUNDRECT_6DP));

        ImageView icon = new ImageView(a);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(AlfaCard.kindColor(l.kind));
        icon.setBackground(circle);
        icon.setScaleType(ImageView.ScaleType.CENTER);
        Drawable d = a.getResources().getDrawable(R.drawable.msg_link2).mutate();
        d.setColorFilter(new PorterDuffColorFilter(0xFFFFFFFF, PorterDuff.Mode.SRC_IN));
        icon.setImageDrawable(d);
        row.addView(icon, LayoutHelper.createFrame(36, 36, Gravity.LEFT | Gravity.CENTER_VERTICAL, 12, 0, 0, 0));

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = new TextView(a);
        t1.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        t1.setTypeface(AndroidUtilities.bold());
        t1.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        t1.setSingleLine(true);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        t1.setText(!TextUtils.isEmpty(l.title) ? l.title : AlfaCard.kindName(l.kind));
        texts.addView(t1);
        TextView t2 = new TextView(a);
        t2.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        t2.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, rp));
        t2.setSingleLine(true);
        t2.setEllipsize(TextUtils.TruncateAt.END);
        t2.setText(!TextUtils.isEmpty(l.label) ? l.label : l.url);
        texts.addView(t2);
        row.addView(texts, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT | Gravity.CENTER_VERTICAL, 60, 0, 12, 0));

        row.setOnClickListener(v -> {
            dismiss();
            Browser.openUrl(a, l.url);
        });
        row.setOnLongClickListener(v -> {
            AndroidUtilities.addToClipboard(l.url);
            BulletinFactory.of(getContainer(), rp).createSimpleBulletin(R.raw.copy, AlfaCyrillic.ui("Havola nusxalandi")).show();
            return true;
        });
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
