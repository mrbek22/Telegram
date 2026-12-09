package org.telegram.messenger;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;

/**
 * AlfaGram — tahrirlangan xabarlarning eski versiyalarini saqlaydi.
 * Har tahrirdan OLDIN eski matn shu bazaga yoziladi; foydalanuvchi keyin ko'ra oladi.
 */
public class AlfaEdits extends SQLiteOpenHelper {

    private static volatile AlfaEdits instance;

    /** Tarixi bor xabarlar kaliti: account_dialog_mid (UI oqimida tez tekshirish uchun). */
    private final java.util.Set<String> keys = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());
    private volatile boolean keysLoaded;
    private volatile boolean keysLoading;

    private static String key(int account, long dialogId, int messageId) {
        return account + "_" + dialogId + "_" + messageId;
    }

    /** Xabarning saqlangan eski versiyasi bormi (bazaga murojaatsiz). */
    public boolean hasHistory(int account, long dialogId, int messageId) {
        if (!keysLoaded) {
            loadKeysAsync();
            return false;
        }
        return keys.contains(key(account, dialogId, messageId));
    }

    private void loadKeysAsync() {
        if (keysLoading) return;
        keysLoading = true;
        Utilities.globalQueue.postRunnable(() -> {
            try {
                Cursor c = getReadableDatabase().rawQuery("SELECT DISTINCT account, dialog_id, message_id FROM edits", null);
                while (c.moveToNext()) {
                    keys.add(key(c.getInt(0), c.getLong(1), c.getInt(2)));
                }
                c.close();
            } catch (Throwable t) {
                FileLog.e(t);
            }
            keysLoaded = true;
        });
    }

    public static AlfaEdits getInstance() {
        if (instance == null) {
            synchronized (AlfaEdits.class) {
                if (instance == null) {
                    instance = new AlfaEdits(ApplicationLoader.applicationContext);
                }
            }
        }
        return instance;
    }

    private AlfaEdits(Context context) {
        super(context, "alfa_edits.db", null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS edits (" +
                "account INTEGER, dialog_id INTEGER, message_id INTEGER, " +
                "edited_at INTEGER, from_id INTEGER, text TEXT)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_edits ON edits(account, dialog_id, message_id, edited_at)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
    }

    /** Xabar tahrir qilinishidan oldin eski matnni saqlaydi. */
    public void saveBeforeEdit(int account, long dialogId, TLRPC.Message oldMessage) {
        if (oldMessage == null || oldMessage.id == 0) {
            return;
        }
        final String text = oldMessage.message;
        if (text == null || text.length() == 0) {
            return;
        }
        // Telegram'ning storage oqimi bizning bazamizni kutmasin
        SAVE_QUEUE.postRunnable(() -> saveBeforeEditSync(account, dialogId, oldMessage, text));
    }

    private static final DispatchQueue SAVE_QUEUE = new DispatchQueue("alfaEdits");

    private void saveBeforeEditSync(int account, long dialogId, TLRPC.Message oldMessage, String text) {
        try {
            SQLiteDatabase db = getWritableDatabase();
            long fromId = 0;
            if (oldMessage.from_id != null) {
                fromId = oldMessage.from_id.user_id != 0 ? oldMessage.from_id.user_id
                        : (oldMessage.from_id.channel_id != 0 ? -oldMessage.from_id.channel_id
                        : -oldMessage.from_id.chat_id);
            }
            long editedAt = System.currentTimeMillis();
            // Bir xil matnni ikki marta saqlab yubormaslik uchun oxirgisini tekshiramiz
            Cursor c = db.rawQuery("SELECT text FROM edits WHERE account=? AND dialog_id=? AND message_id=? ORDER BY edited_at DESC LIMIT 1",
                    new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(oldMessage.id)});
            String last = c.moveToNext() ? c.getString(0) : null;
            c.close();
            if (text.equals(last)) {
                return;
            }
            db.execSQL("INSERT INTO edits(account, dialog_id, message_id, edited_at, from_id, text) VALUES(?,?,?,?,?,?)",
                    new Object[]{account, dialogId, oldMessage.id, editedAt, fromId, text});
            keys.add(key(account, dialogId, oldMessage.id));
            // AlfaGram: bitta xabar uchun faqat oxirgi PER_MESSAGE_CAP versiya qoladi
            db.execSQL("DELETE FROM edits WHERE account=? AND dialog_id=? AND message_id=? AND rowid NOT IN (SELECT rowid FROM edits WHERE account=? AND dialog_id=? AND message_id=? ORDER BY edited_at DESC LIMIT " + PER_MESSAGE_CAP + ")",
                    new Object[]{account, dialogId, oldMessage.id, account, dialogId, oldMessage.id});
            // AlfaGram: umumiy limit — har 50 saqlashda bir marta tekshiriladi
            if (++savesSinceTrim >= 50) {
                savesSinceTrim = 0;
                trimGlobal(db);
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    // AlfaGram: o'sish chegaralari
    private static final int PER_MESSAGE_CAP = 20;
    private static final int GLOBAL_ROW_CAP = 20000;
    private int savesSinceTrim; // faqat SAVE_QUEUE'da

    /** AlfaGram: GLOBAL_ROW_CAP dan oshgan eng eski qatorlarni o'chiradi. Faqat SAVE_QUEUE'da. */
    private void trimGlobal(SQLiteDatabase db) {
        try {
            Cursor c = db.rawQuery("SELECT COUNT(*) FROM edits", null);
            int n = c.moveToNext() ? c.getInt(0) : 0;
            c.close();
            int extra = n - GLOBAL_ROW_CAP;
            if (extra <= 0) {
                return;
            }
            db.execSQL("DELETE FROM edits WHERE rowid IN (SELECT rowid FROM edits ORDER BY edited_at ASC LIMIT " + extra + ")");
            // kalitlar to'plamini qayta yig'amiz (o'chgan xabarlar belgisi qolmasin)
            java.util.HashSet<String> fresh = new java.util.HashSet<>();
            Cursor k = db.rawQuery("SELECT DISTINCT account, dialog_id, message_id FROM edits", null);
            while (k.moveToNext()) {
                fresh.add(key(k.getInt(0), k.getLong(1), k.getInt(2)));
            }
            k.close();
            keys.retainAll(fresh);
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    /** AlfaGram: akkauntdan chiqilganda shu slotning barcha tahrir tarixini o'chiradi. */
    public void deleteAccount(int account) {
        final String prefix = account + "_";
        keys.removeIf(k -> k.startsWith(prefix));
        SAVE_QUEUE.postRunnable(() -> {
            try {
                getWritableDatabase().execSQL("DELETE FROM edits WHERE account=?", new Object[]{account});
                keys.removeIf(k -> k.startsWith(prefix));
            } catch (Throwable t) {
                FileLog.e(t);
            }
        });
    }

    public static class Record {
        public int messageId;
        public long editedAt;
        public long fromId;
        public String text;
    }

    /** Chat uchun barcha tahrir tarixini beradi (yangi->eski). */
    public ArrayList<Record> get(int account, long dialogId) {
        ArrayList<Record> out = new ArrayList<>();
        try {
            SQLiteDatabase db = getReadableDatabase();
            Cursor c = db.rawQuery("SELECT message_id, edited_at, from_id, text FROM edits WHERE account=? AND dialog_id=? ORDER BY edited_at DESC",
                    new String[]{String.valueOf(account), String.valueOf(dialogId)});
            while (c.moveToNext()) {
                Record r = new Record();
                r.messageId = c.getInt(0);
                r.editedAt = c.getLong(1);
                r.fromId = c.getLong(2);
                r.text = c.getString(3);
                out.add(r);
            }
            c.close();
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return out;
    }

    /** Bitta xabar uchun tahrir tarixi. */
    public ArrayList<Record> getForMessage(int account, long dialogId, int messageId) {
        ArrayList<Record> out = new ArrayList<>();
        try {
            SQLiteDatabase db = getReadableDatabase();
            Cursor c = db.rawQuery("SELECT message_id, edited_at, from_id, text FROM edits WHERE account=? AND dialog_id=? AND message_id=? ORDER BY edited_at DESC",
                    new String[]{String.valueOf(account), String.valueOf(dialogId), String.valueOf(messageId)});
            while (c.moveToNext()) {
                Record r = new Record();
                r.messageId = c.getInt(0);
                r.editedAt = c.getLong(1);
                r.fromId = c.getLong(2);
                r.text = c.getString(3);
                out.add(r);
            }
            c.close();
        } catch (Throwable t) {
            FileLog.e(t);
        }
        return out;
    }

    public void clear(int account, long dialogId) {
        try {
            SQLiteDatabase db = getWritableDatabase();
            db.execSQL("DELETE FROM edits WHERE account=? AND dialog_id=?",
                    new Object[]{account, dialogId});
            String prefix = account + "_" + dialogId + "_";
            keys.removeIf(k -> k.startsWith(prefix));
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }
}
