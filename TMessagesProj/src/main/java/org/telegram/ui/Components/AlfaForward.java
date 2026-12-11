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
import org.telegram.messenger.MediaDataController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.CheckBoxCell;
import org.telegram.ui.DialogsActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.regex.Pattern;

import static org.telegram.messenger.AndroidUtilities.dp;

/**
 * AlfaGram: "Uzatish" tugmasi bosilganda 3 xil tanlov:
 *  1) Uzatish — sizning nomingizdan, "Forwarded" belgisiz, hech narsa qo'shilmaydi (forward + drop_author;
 *     albomlar, barcha turdagi media saqlanadi);
 *  2) Havola bilan birga uzatish — Telegram'ning oddiy forward'i (muallif va asl xabarga havola ko'rinadi);
 *  3) Maxsus uzatish — universal: matn/izohni formatlari bilan tahrirlash, qo'shimcha yozish, havolalarni
 *     olib tashlash, manba qo'shish, media'siz faqat matn yuborish (bitta xabar uchun).
 */
public final class AlfaForward {

    private static final int CAPTION_LIMIT = 1024;
    private static final int TEXT_LIMIT = 4096;
    private static final Pattern LINK_PATTERN = Pattern.compile("(?i)(https?://\\S+|www\\.\\S+|t\\.me/\\S+|@[A-Za-z0-9_]{4,})");

    private AlfaForward() {
    }

    /**
     * @param nativeForward Telegram'ning oddiy forward oqimi (muallif bilan)
     * @param onSent        biz yuborgandan keyin (masalan, belgilashni tozalash)
     * @return true — menyu ko'rsatildi; false — chaqiruvchi oddiy forward qilsin
     */
    public static boolean showMenu(BaseFragment fragment, View anchor, ArrayList<MessageObject> messages, Runnable nativeForward, Runnable onSent) {
        if (fragment == null || anchor == null || messages == null || messages.isEmpty() || !canCopy(messages)) {
            return false;
        }
        final ArrayList<MessageObject> msgs = new ArrayList<>(messages);
        Collections.sort(msgs, (a, b) -> Integer.compare(a.getId(), b.getId()));
        ItemOptions o = ItemOptions.makeOptions(fragment, anchor);
        o.add(R.drawable.msg_forward, AlfaCyrillic.ui("Uzatish"), () -> pick(fragment, msgs.size(), (dids, notify, date, repeat) -> {
            for (MessagesStorage.TopicKey key : dids) {
                SendMessagesHelper.getInstance(fragment.getCurrentAccount()).sendMessage(msgs, key.dialogId, true, false, notify, date, 0);
            }
        }, onSent));
        o.add(R.drawable.msg_link, AlfaCyrillic.ui("Havola bilan birga uzatish"), nativeForward);
        if (msgs.size() == 1 && canCustom(msgs.get(0))) {
            o.add(R.drawable.msg_edit, AlfaCyrillic.ui("Maxsus uzatish"), () -> showEditor(fragment, msgs.get(0), onSent));
        }
        o.show();
        return true;
    }

    // ── tekshiruvlar ──

    private static boolean canCopy(ArrayList<MessageObject> messages) {
        for (MessageObject m : messages) {
            if (m == null || m.messageOwner == null || m.getId() <= 0 || DialogObject.isEncryptedDialog(m.getDialogId()) || m.isSponsored()) {
                return false;
            }
        }
        return true;
    }

    private static boolean isTextMessage(MessageObject m) {
        TLRPC.MessageMedia media = MessageObject.getMedia(m.messageOwner);
        return media == null || media instanceof TLRPC.TL_messageMediaEmpty || media instanceof TLRPC.TL_messageMediaWebPage;
    }

    /** Izoh (caption) qo'yish mumkinmi: rasm, video, fayl, ovoz, musiqa — ha; stiker, dumaloq video — yo'q. */
    private static boolean canCaption(MessageObject m) {
        if (isTextMessage(m)) {
            return true;
        }
        TLRPC.MessageMedia media = MessageObject.getMedia(m.messageOwner);
        if (media.ttl_seconds != 0) {
            return false;
        }
        if (media.photo instanceof TLRPC.TL_photo) {
            return true;
        }
        if (media.document instanceof TLRPC.TL_document) {
            return !m.isSticker() && !m.isAnimatedSticker() && !m.isRoundVideo() && !m.isAnimatedEmoji();
        }
        return false;
    }

    private static boolean canCustom(MessageObject m) {
        if (m.isPoll() || m.isTodo() || m.isInvoice() || m.isDice()) {
            return false;
        }
        if (m.messageOwner.noforwards || MessagesController.getInstance(m.currentAccount).isPeerNoForwardsRaw(m.getDialogId())) {
            return false; // himoyalangan media'ni havola orqali qayta yuborib bo'lmaydi
        }
        return canCaption(m);
    }

    /** Asl xabarning havolasi: ochiq kanal/guruh — t.me/username/ID, yopiq — t.me/c/ID/ID. Shaxsiy chat — null. */
    public static String linkFor(int account, MessageObject m) {
        long did = m.getDialogId();
        if (!DialogObject.isChatDialog(did)) {
            return null;
        }
        TLRPC.Chat chat = MessagesController.getInstance(account).getChat(-did);
        if (chat == null || !ChatObject.isChannel(chat)) {
            return null;
        }
        String username = ChatObject.getPublicUsername(chat);
        if (!TextUtils.isEmpty(username)) {
            return "https://t.me/" + username + "/" + m.getId();
        }
        return "https://t.me/c/" + chat.id + "/" + m.getId();
    }

    // ── chat tanlash ──

    private interface Sender {
        void send(ArrayList<MessagesStorage.TopicKey> dids, boolean notify, int scheduleDate, int scheduleRepeatPeriod);
    }

    private static void pick(BaseFragment fragment, int count, Sender sender, Runnable onSent) {
        Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_FORWARD);
        args.putInt("messagesCount", count);
        args.putBoolean("canSelectTopics", false);
        DialogsActivity picker = new DialogsActivity(args);
        final int account = fragment.getCurrentAccount();
        picker.setDelegate((dialogsFragment, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
            if (message != null && message.length() > 0) {
                for (MessagesStorage.TopicKey key : dids) {
                    SendMessagesHelper.getInstance(account).sendMessage(SendMessagesHelper.SendMessageParams.of(message.toString(), key.dialogId, null, null, null, true, null, null, null, notify, scheduleDate, scheduleRepeatPeriod, null, false));
                }
            }
            try {
                sender.send(dids, notify, scheduleDate, scheduleRepeatPeriod);
            } catch (Throwable e) {
                FileLog.e(e);
            }
            dialogsFragment.finishFragment();
            if (onSent != null) {
                onSent.run();
            }
            // Ochiq turgan chatning o'ziga uzatilsa — chat pastga aylansin, aks holda yangi xabar
            // yozish paneli ortida qolib, «yuborilmadi» deb o'ylanadi.
            if (scheduleDate == 0 && fragment instanceof org.telegram.ui.ChatActivity) {
                final org.telegram.ui.ChatActivity chat = (org.telegram.ui.ChatActivity) fragment;
                boolean same = false;
                for (MessagesStorage.TopicKey key : dids) {
                    if (key.dialogId == chat.getDialogId()) {
                        same = true;
                        break;
                    }
                }
                if (same) {
                    AndroidUtilities.runOnUIThread(() -> {
                        try {
                            chat.scrollToLastMessage(true, false);
                        } catch (Throwable e) {
                            FileLog.e(e);
                        }
                    }, 350);
                }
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

    // ── Maxsus uzatish ──

    /** Tahrirlangan nusxa: dropMedia — faqat matn; aks holda media + yangi izoh (sig'masa — matn alohida). */
    private static void sendEdited(int account, MessageObject m, long did, String text, ArrayList<TLRPC.MessageEntity> entities, boolean dropMedia, boolean notify, int scheduleDate, int scheduleRepeatPeriod) {
        SendMessagesHelper helper = SendMessagesHelper.getInstance(account);
        TLRPC.MessageMedia media = MessageObject.getMedia(m.messageOwner);
        ArrayList<TLRPC.MessageEntity> ents = entities != null && !entities.isEmpty() ? entities : null;
        boolean hasText = !TextUtils.isEmpty(text) && !text.trim().isEmpty();
        if (dropMedia || isTextMessage(m)) {
            if (!hasText) {
                return;
            }
            TLRPC.WebPage webPage = !dropMedia && media instanceof TLRPC.TL_messageMediaWebPage ? media.webpage : null;
            helper.sendMessage(SendMessagesHelper.SendMessageParams.of(text, did, null, null, webPage, true, ents, null, null, notify, scheduleDate, scheduleRepeatPeriod, null, false));
            return;
        }
        String caption = hasText ? text : "";
        String separate = null;
        if (caption.length() > CAPTION_LIMIT) {
            separate = caption;
            caption = "";
            ents = null;
        }
        if (media.photo instanceof TLRPC.TL_photo) {
            helper.sendMessage(SendMessagesHelper.SendMessageParams.of((TLRPC.TL_photo) media.photo, null, did, null, null, caption, ents, null, null, notify, scheduleDate, scheduleRepeatPeriod, 0, m, false));
        } else {
            helper.sendMessage(SendMessagesHelper.SendMessageParams.of((TLRPC.TL_document) media.document, null, m.messageOwner.attachPath, did, null, null, caption, ents, null, null, notify, scheduleDate, scheduleRepeatPeriod, 0, m, null, false));
        }
        if (separate != null) {
            helper.sendMessage(SendMessagesHelper.SendMessageParams.of(separate, did, null, null, null, true, entities, null, null, notify, scheduleDate, scheduleRepeatPeriod, null, false));
        }
    }

    private static void showEditor(BaseFragment fragment, MessageObject m, Runnable onSent) {
        Context context = fragment.getParentActivity();
        if (context == null) {
            return;
        }
        final int account = fragment.getCurrentAccount();
        final String originalText = m.messageOwner.message == null ? "" : m.messageOwner.message;
        final ArrayList<TLRPC.MessageEntity> originalEntities = m.messageOwner.entities == null ? new ArrayList<>() : new ArrayList<>(m.messageOwner.entities);
        final String link = linkFor(account, m);
        final boolean isText = isTextMessage(m);

        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);

        TextView hint = new TextView(context);
        hint.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        hint.setText(AlfaCyrillic.ui("Xabar sizning nomingizdan yuboriladi. Matnni to'liq o'zgartiring, qo'shimcha yozing; formatlash uchun so'zni belgilang."));
        layout.addView(hint, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 4, 24, 8));

        EditTextCaption edit = new EditTextCaption(context, null);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        edit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        edit.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        edit.setHint(AlfaCyrillic.ui(isText ? "Xabar matni" : "Izoh (bo'sh qolishi mumkin)"));
        edit.setCursorColor(Theme.getColor(Theme.key_dialogTextBlack));
        edit.setCursorSize(dp(20));
        edit.setCursorWidth(1.5f);
        edit.setBackground(null);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        edit.setMaxLines(10);
        edit.setGravity(Gravity.TOP | Gravity.LEFT);
        edit.setPadding(0, dp(6), 0, dp(6));
        final Runnable resetText = () -> {
            CharSequence styled;
            try {
                styled = org.telegram.ui.Components.ChatActivityEnterView.applyMessageEntities(new ArrayList<>(originalEntities), originalText, edit.getPaint().getFontMetricsInt());
            } catch (Throwable e) {
                styled = originalText;
            }
            edit.setText(styled);
            edit.setSelection(edit.length());
        };
        resetText.run();
        layout.addView(edit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 0, 24, 6));

        LinearLayout tools = new LinearLayout(context);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.addView(toolButton(context, "Asl matn", resetText), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        tools.addView(toolButton(context, "Havolalarni olib tashlash", () -> {
            String s = LINK_PATTERN.matcher(edit.getText().toString()).replaceAll("");
            s = s.replaceAll("[ \\t]+\\n", "\n").replaceAll("\\n{3,}", "\n\n").trim();
            edit.setText(s);
            edit.setSelection(edit.length());
        }), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        if (link != null) {
            tools.addView(toolButton(context, "+ Manba", () -> {
                if (!edit.getText().toString().contains(link)) {
                    if (edit.length() > 0) {
                        edit.getText().append("\n\n");
                    }
                    edit.getText().append(link);
                    edit.setSelection(edit.length());
                }
            }), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
        }
        tools.addView(toolButton(context, "Tozalash", () -> edit.setText("")), LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        android.widget.HorizontalScrollView toolsScroll = new android.widget.HorizontalScrollView(context);
        toolsScroll.setHorizontalScrollBarEnabled(false);
        toolsScroll.addView(tools);
        layout.addView(toolsScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 20, 0, 20, 4));

        final boolean[] dropMedia = {false};
        if (!isText) {
            CheckBoxCell mediaCheck = new CheckBoxCell(context, CheckBoxCell.TYPE_CHECK_BOX_DEFAULT);
            mediaCheck.setBackground(Theme.getSelectorDrawable(false));
            mediaCheck.setText(AlfaCyrillic.ui("Media'siz, faqat matnni yuborish"), "", false, false);
            mediaCheck.setOnClickListener(v -> {
                dropMedia[0] = !dropMedia[0];
                mediaCheck.setChecked(dropMedia[0], true);
            });
            layout.addView(mediaCheck, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(AlfaCyrillic.ui("Maxsus uzatish"));
        builder.setView(layout);
        builder.setNegativeButton(AlfaCyrillic.ui("Bekor qilish"), null);
        builder.setPositiveButton(AlfaCyrillic.ui("Keyingi"), (d, w) -> {
            CharSequence[] msg = new CharSequence[]{edit.getText()};
            ArrayList<TLRPC.MessageEntity> entities = MediaDataController.getInstance(account).getEntities(msg, true);
            String text = msg[0] == null ? "" : msg[0].toString();
            boolean noMedia = dropMedia[0] || isText;
            if (noMedia && text.trim().isEmpty()) {
                return;
            }
            int limit = noMedia ? TEXT_LIMIT : CAPTION_LIMIT * 4;
            if (text.length() > limit) {
                text = text.substring(0, limit);
            }
            final String finalText = text;
            final boolean drop = dropMedia[0];
            pick(fragment, 1, (dids, notify, date, repeat) -> {
                for (MessagesStorage.TopicKey key : dids) {
                    sendEdited(account, m, key.dialogId, finalText, entities, drop, notify, date, repeat);
                }
            }, onSent);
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
