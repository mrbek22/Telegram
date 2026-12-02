package org.telegram.ui.Components;

import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.DialogsActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.regex.Pattern;

import static org.telegram.messenger.AndroidUtilities.dp;

/**
 * AlfaGram: "Uzatish" tugmasi bosilganda 3 xil tanlov:
 *  1) Uzatish — Telegram'ning oddiy forward'i;
 *  2) Havola bilan birga uzatish — xabar nusxasi (muallifsiz) + oxirida asl xabar havolasi (t.me/...);
 *  3) Maxsus uzatish — matn/izohni tahrirlab, nusxa sifatida yuborish (bitta xabar).
 * Nusxa media'ni qayta yuklamaydi — server'dagi rasm/hujjat havolasi bilan yuboriladi
 * (SendMessagesHelper.processForwardFromMyName kabi), shuning uchun himoyalangan chatlarda ishlamaydi.
 */
public final class AlfaForward {

    private static final int CAPTION_LIMIT = 1024;
    private static final int TEXT_LIMIT = 4096;
    private static final Pattern LINK_PATTERN = Pattern.compile("(?i)(https?://\\S+|www\\.\\S+|t\\.me/\\S+|@[A-Za-z0-9_]{4,})");

    private AlfaForward() {
    }

    /**
     * @param normal  oddiy forward (Telegram'niki)
     * @param onSent  nusxa yuborilgach (masalan, belgilashni tozalash)
     * @return true — menyu ko'rsatildi; false — tanlov yo'q (chaqiruvchi oddiy forward qilsin)
     */
    public static boolean showMenu(BaseFragment fragment, View anchor, ArrayList<MessageObject> messages, Runnable normal, Runnable onSent) {
        if (fragment == null || anchor == null || messages == null || messages.isEmpty() || !canCopy(fragment.getCurrentAccount(), messages)) {
            return false;
        }
        final int account = fragment.getCurrentAccount();
        final ArrayList<MessageObject> msgs = new ArrayList<>(messages);
        Collections.sort(msgs, (a, b) -> Integer.compare(a.getId(), b.getId()));
        boolean withLink = true;
        for (MessageObject m : msgs) {
            if (linkFor(account, m) == null) {
                withLink = false;
                break;
            }
        }
        boolean custom = msgs.size() == 1 && canCustom(msgs.get(0));
        if (!withLink && !custom) {
            return false;
        }
        ItemOptions o = ItemOptions.makeOptions(fragment, anchor);
        o.add(R.drawable.msg_forward, AlfaCyrillic.ui("Uzatish"), normal);
        if (withLink) {
            o.add(R.drawable.msg_link, AlfaCyrillic.ui("Havola bilan birga uzatish"), () -> pickAndSend(fragment, msgs, true, null, onSent));
        }
        if (custom) {
            o.add(R.drawable.msg_edit, AlfaCyrillic.ui("Maxsus uzatish"), () -> showEditor(fragment, msgs.get(0), onSent));
        }
        o.show();
        return true;
    }

    // ── tekshiruvlar ──

    private static boolean canCopy(int account, ArrayList<MessageObject> messages) {
        for (MessageObject m : messages) {
            if (m == null || m.messageOwner == null || m.getId() <= 0 || DialogObject.isEncryptedDialog(m.getDialogId())) {
                return false;
            }
            if (m.messageOwner.noforwards || MessagesController.getInstance(account).isPeerNoForwardsRaw(m.getDialogId())) {
                return false; // himoyalangan kontentni havola orqali nusxalab bo'lmaydi
            }
            if (m.isPoll() || m.isTodo() || m.isInvoice() || m.isDice() || m.isSponsored()) {
                return false;
            }
            TLRPC.MessageMedia media = MessageObject.getMedia(m.messageOwner);
            if (media != null && media.ttl_seconds != 0) {
                return false;
            }
        }
        return true;
    }

    /** Izoh (caption) qo'yish mumkinmi: rasm, video, fayl, ovoz, musiqa — ha; stiker, dumaloq video — yo'q. */
    private static boolean canCaption(MessageObject m) {
        TLRPC.MessageMedia media = MessageObject.getMedia(m.messageOwner);
        if (media == null || media instanceof TLRPC.TL_messageMediaEmpty || media instanceof TLRPC.TL_messageMediaWebPage) {
            return true; // matnli xabar
        }
        if (media.photo instanceof TLRPC.TL_photo) {
            return true;
        }
        if (media.document instanceof TLRPC.TL_document) {
            return !m.isSticker() && !m.isAnimatedSticker() && !m.isRoundVideo() && !m.isAnimatedEmoji();
        }
        return false;
    }

    private static boolean isTextMessage(MessageObject m) {
        TLRPC.MessageMedia media = MessageObject.getMedia(m.messageOwner);
        return media == null || media instanceof TLRPC.TL_messageMediaEmpty || media instanceof TLRPC.TL_messageMediaWebPage;
    }

    private static boolean canCustom(MessageObject m) {
        return canCaption(m) && (isTextMessage(m) ? !TextUtils.isEmpty(m.messageOwner.message) : true);
    }

    /** Asl xabarning ochiq havolasi: ochiq kanal/guruh — t.me/username/ID, yopiq — t.me/c/ID/ID. Shaxsiy chat — null. */
    public static String linkFor(int account, MessageObject m) {
        long did = m.getDialogId();
        if (!DialogObject.isChatDialog(did)) {
            return null;
        }
        TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-did);
        if (chat == null || !ChatObject.isChannel(chat)) {
            return null; // oddiy (eski) guruhlarda xabar havolasi yo'q
        }
        String username = ChatObject.getPublicUsername(chat);
        if (!TextUtils.isEmpty(username)) {
            return "https://t.me/" + username + "/" + m.getId();
        }
        return "https://t.me/c/" + chat.id + "/" + m.getId();
    }

    // ── chat tanlash va yuborish ──

    private static void pickAndSend(BaseFragment fragment, ArrayList<MessageObject> msgs, boolean appendLink, String customText, Runnable onSent) {
        Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_FORWARD);
        args.putInt("messagesCount", msgs.size());
        args.putBoolean("canSelectTopics", false);
        DialogsActivity picker = new DialogsActivity(args);
        final int account = fragment.getCurrentAccount();
        picker.setDelegate((dialogsFragment, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
            for (MessagesStorage.TopicKey key : dids) {
                long did = key.dialogId;
                if (message != null && message.length() > 0) {
                    SendMessagesHelper.getInstance(account).sendMessage(SendMessagesHelper.SendMessageParams.of(message.toString(), did, null, null, null, true, null, null, null, notify, scheduleDate, scheduleRepeatPeriod, null, false));
                }
                for (MessageObject m : msgs) {
                    String text;
                    ArrayList<TLRPC.MessageEntity> entities;
                    if (customText != null) {
                        text = customText;
                        entities = customText.equals(m.messageOwner.message) ? m.messageOwner.entities : null;
                    } else {
                        text = m.messageOwner.message;
                        entities = m.messageOwner.entities;
                    }
                    String link = appendLink ? linkFor(account, m) : null;
                    sendCopy(account, m, did, text, entities, link, notify, scheduleDate, scheduleRepeatPeriod);
                }
            }
            dialogsFragment.finishFragment();
            if (onSent != null) {
                onSent.run();
            }
            try {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.forward, AlfaCyrillic.ui(dids.size() == 1 ? "Uzatildi" : "Tanlangan chatlarga uzatildi")).show();
            } catch (Throwable e) {
                FileLog.e(e);
            }
            return true;
        });
        fragment.presentFragment(picker);
    }

    private static String join(String text, String link) {
        if (link == null) {
            return text == null ? "" : text;
        }
        return TextUtils.isEmpty(text) ? link : text + "\n\n" + link;
    }

    /** Nusxa (muallifsiz) yuborish. link != null bo'lsa — matn/izoh oxiriga qo'shiladi (sig'masa — alohida xabar). */
    private static void sendCopy(int account, MessageObject m, long did, String text, ArrayList<TLRPC.MessageEntity> entities, String link, boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
        SendMessagesHelper helper = SendMessagesHelper.getInstance(account);
        TLRPC.MessageMedia media = MessageObject.getMedia(m.messageOwner);
        ArrayList<TLRPC.MessageEntity> ents = entities != null && !entities.isEmpty() ? new ArrayList<>(entities) : null;
        String separateLink = null;
        try {
            if (isTextMessage(m)) {
                String full = join(text, link);
                if (full.length() > TEXT_LIMIT) {
                    full = text;
                    separateLink = link;
                }
                TLRPC.WebPage webPage = media instanceof TLRPC.TL_messageMediaWebPage ? media.webpage : null;
                helper.sendMessage(SendMessagesHelper.SendMessageParams.of(full, did, null, null, webPage, true, ents, null, null, notify, scheduleDate, scheduleRepeatPeriod, null, false));
            } else if (canCaption(m)) {
                String caption = join(text, link);
                if (caption.length() > CAPTION_LIMIT) {
                    caption = text == null ? "" : text;
                    separateLink = link;
                }
                if (media.photo instanceof TLRPC.TL_photo) {
                    SendMessagesHelper.SendMessageParams p = SendMessagesHelper.SendMessageParams.of((TLRPC.TL_photo) media.photo, null, did, null, null, caption, ents, null, null, notify, scheduleDate, scheduleRepeatPeriod, 0, m, false);
                    helper.sendMessage(p);
                } else {
                    SendMessagesHelper.SendMessageParams p = SendMessagesHelper.SendMessageParams.of((TLRPC.TL_document) media.document, null, m.messageOwner.attachPath, did, null, null, caption, ents, null, null, notify, scheduleDate, scheduleRepeatPeriod, 0, m, null, false);
                    helper.sendMessage(p);
                }
            } else {
                // stiker, dumaloq video, joylashuv, kontakt... — izohsiz nusxa, havola alohida
                helper.processForwardFromMyName(m, did, 0, 0, null);
                separateLink = link;
            }
            if (separateLink != null) {
                helper.sendMessage(SendMessagesHelper.SendMessageParams.of(separateLink, did, null, null, null, true, null, null, null, notify, scheduleDate, scheduleRepeatPeriod, null, false));
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    // ── Maxsus uzatish: matnni tahrirlash oynasi ──

    private static void showEditor(BaseFragment fragment, MessageObject m, Runnable onSent) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        final int account = fragment.getCurrentAccount();
        final String original = m.messageOwner.message == null ? "" : m.messageOwner.message;
        final String link = linkFor(account, m);
        final boolean isText = isTextMessage(m);
        final int limit = isText ? TEXT_LIMIT : CAPTION_LIMIT;

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);

        TextView hint = new TextView(context);
        hint.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        hint.setText(AlfaCyrillic.ui(isText
                ? "Matnni o'zgartiring — xabar sizning nomingizdan (muallifsiz) yuboriladi."
                : "Izohni o'zgartiring — media sizning nomingizdan (muallifsiz) yuboriladi."));
        layout.addView(hint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 4, 24, 8));

        EditTextBoldCursor edit = new EditTextBoldCursor(context);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        edit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        edit.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        edit.setHint(AlfaCyrillic.ui(isText ? "Xabar matni" : "Izoh (bo'sh qolishi mumkin)"));
        edit.setCursorColor(Theme.getColor(Theme.key_dialogTextBlack));
        edit.setCursorSize(dp(20));
        edit.setCursorWidth(1.5f);
        edit.setLineColors(Theme.getColor(Theme.key_dialogInputField), Theme.getColor(Theme.key_dialogInputFieldActivated), Theme.getColor(Theme.key_text_RedBold));
        edit.setBackground(null);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        edit.setMaxLines(8);
        edit.setGravity(Gravity.TOP | Gravity.LEFT);
        edit.setPadding(0, dp(6), 0, dp(6));
        edit.setText(original);
        edit.setSelection(edit.length());
        layout.addView(edit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 0, 24, 6));

        LinearLayout tools = new LinearLayout(context);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.addView(toolButton(context, "Asl matn", () -> {
            edit.setText(original);
            edit.setSelection(edit.length());
        }), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        tools.addView(toolButton(context, "Havolalarni olib tashlash", () -> {
            String s = LINK_PATTERN.matcher(edit.getText().toString()).replaceAll("");
            s = s.replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n").trim();
            edit.setText(s);
            edit.setSelection(edit.length());
        }), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        if (link != null) {
            tools.addView(toolButton(context, "+ Manba", () -> {
                String s = edit.getText().toString();
                if (!s.contains(link)) {
                    edit.setText(join(s.trim(), link));
                    edit.setSelection(edit.length());
                }
            }), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        }
        android.widget.HorizontalScrollView toolsScroll = new android.widget.HorizontalScrollView(context);
        toolsScroll.setHorizontalScrollBarEnabled(false);
        toolsScroll.addView(tools);
        layout.addView(toolsScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 20, 0, 20, 4));

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(AlfaCyrillic.ui("Maxsus uzatish"));
        builder.setView(layout);
        builder.setNegativeButton(AlfaCyrillic.ui("Bekor qilish"), null);
        builder.setPositiveButton(AlfaCyrillic.ui("Keyingi"), (d, w) -> {
            String text = edit.getText().toString();
            if (isText && text.trim().isEmpty()) {
                return;
            }
            if (text.length() > limit) {
                text = text.substring(0, limit);
            }
            ArrayList<MessageObject> one = new ArrayList<>();
            one.add(m);
            pickAndSend(fragment, one, false, text, onSent);
        });
        AlertDialog dialog = builder.create();
        fragment.showDialog(dialog);
        edit.requestFocus();
        AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(edit), 200);
    }

    private static TextView toolButton(Context context, String text, Runnable r) {
        TextView t = new TextView(context);
        t.setText(AlfaCyrillic.ui(text));
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        t.setTextColor(Theme.getColor(Theme.key_dialogTextBlue));
        t.setPadding(dp(12), dp(7), dp(12), dp(7));
        t.setBackground(Theme.createRoundRectDrawable(dp(16), Theme.multAlpha(Theme.getColor(Theme.key_dialogTextBlue), 0.12f)));
        t.setOnClickListener(v -> r.run());
        return t;
    }
}
