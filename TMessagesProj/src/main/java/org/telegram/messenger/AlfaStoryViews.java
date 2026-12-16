package org.telegram.messenger;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.telegram.tgnet.tl.TL_stories;

import java.util.ArrayList;

/**
 * AlfaGram — Story ko'ruvchilar tarixi.
 * Telegram Story'ni 24 soatdan keyin o'chiradi va ko'ruvchilar ro'yxati yo'qoladi.
 * Bu klass ularni o'z (alohida) SQLite bazasiga saqlaydi — Story o'chsa ham qoladi.
 * Telegram'ning asosiy bazasiga (MessagesStorage) tegmaydi.
 */
public class AlfaStoryViews extends SQLiteOpenHelper {

    private static volatile AlfaStoryViews instance;

    public static AlfaStoryViews getInstance() {
        if (instance == null) {
            synchronized (AlfaStoryViews.class) {
                if (instance == null) {
                    instance = new AlfaStoryViews(ApplicationLoader.applicationContext);
                }
            }
        }
        return instance;
    }

    private AlfaStoryViews(Context context) {
        super(context, "alfa_story_views.db", null, 2);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        // AlfaGram: v2 — kalitga dialog_id (story egasi: o'zim yoki kanal) qo'shildi; story_id faqat egasi ichida noyob
        db.execSQL("CREATE TABLE IF NOT EXISTS views (" +
                "account INTEGER, dialog_id INTEGER DEFAULT 0, story_id INTEGER, user_id INTEGER, view_date INTEGER, saved_at INTEGER, " +
                "PRIMARY KEY(account, dialog_id, story_id, user_id))");
        db.execSQL("CREATE TABLE IF NOT EXISTS stories (" +
                "account INTEGER, dialog_id INTEGER DEFAULT 0, story_id INTEGER, first_saved INTEGER, last_saved INTEGER, " +
                "PRIMARY KEY(account, dialog_id, story_id))");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            // AlfaGram: eski jadvallar yangisiga ko'chiriladi (egasi noma'lum — dialog_id=0)
            db.execSQL("ALTER TABLE views RENAME TO views_old");
            db.execSQL("ALTER TABLE stories RENAME TO stories_old");
            onCreate(db);
            db.execSQL("INSERT OR IGNORE INTO views(account, dialog_id, story_id, user_id, view_date, saved_at) SELECT account, 0, story_id, user_id, view_date, saved_at FROM views_old");
            db.execSQL("INSERT OR IGNORE INTO stories(account, dialog_id, story_id, first_saved, last_saved) SELECT account, 0, story_id, first_saved, last_saved FROM stories_old");
            db.execSQL("DROP TABLE views_old");
            db.execSQL("DROP TABLE stories_old");
        }
    }

    /** Ko'ruvchilar javobini (getStoryViewsList natijasi) saqlaydi. UI oqimidan chaqirsa bo'ladi — yozish fon navbatida. */
    public void save(int account, long dialogId, int storyId, TL_stories.StoryViewsList res) {
        if (res == null || res.views == null || storyId == 0) {
            return;
        }
        // AlfaGram: kerakli qiymatlar UI oqimida nusxalanadi, SQLite tranzaksiyasi esa fonda
        final int n = res.views.size();
        final long[] userIds = new long[n];
        final long[] dates = new long[n];
        for (int i = 0; i < n; i++) {
            TL_stories.StoryView v = res.views.get(i);
            if (v != null) {
                userIds[i] = v.user_id;
                dates[i] = v.date;
            }
        }
        Utilities.globalQueue.postRunnable(() -> saveSync(account, dialogId, storyId, userIds, dates));
    }

    private void saveSync(int account, long dialogId, int storyId, long[] userIds, long[] dates) {
        try {
            SQLiteDatabase db = getWritableDatabase();
            long now = System.currentTimeMillis();
            db.beginTransaction();
            try {
                db.execSQL("INSERT OR IGNORE INTO stories(account, dialog_id, story_id, first_saved, last_saved) VALUES(?,?,?,?,?)",
                        new Object[]{account, dialogId, storyId, now, now});
                db.execSQL("UPDATE stories SET last_saved=? WHERE account=? AND dialog_id=? AND story_id=?",
                        new Object[]{now, account, dialogId, storyId});
                for (int i = 0; i < userIds.length; i++) {
                    if (userIds[i] == 0) {
                        continue;
                    }
                    db.execSQL("INSERT OR IGNORE INTO views(account, dialog_id, story_id, user_id, view_date, saved_at) VALUES(?,?,?,?,?,?)",
                            new Object[]{account, dialogId, storyId, userIds[i], dates[i], now});
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /** AlfaGram: akkauntdan chiqilganda shu slotning barcha yozuvlari o'chadi. */
    public void deleteAccount(int account) {
        Utilities.globalQueue.postRunnable(() -> {
            try {
                SQLiteDatabase db = getWritableDatabase();
                db.execSQL("DELETE FROM views WHERE account=?", new Object[]{account});
                db.execSQL("DELETE FROM stories WHERE account=?", new Object[]{account});
            } catch (Exception e) {
                FileLog.e(e);
            }
        });
    }

    public static class ViewerRecord {
        public long userId;
        public int viewDate;
    }

    /** Saqlangan Story ID'lari (oxirgi saqlangani birinchi). */
    public ArrayList<Integer> getStoryIds(int account) {
        ArrayList<Integer> result = new ArrayList<>();
        try {
            SQLiteDatabase db = getReadableDatabase();
            Cursor c = db.rawQuery("SELECT story_id FROM stories WHERE account=? ORDER BY last_saved DESC", new String[]{String.valueOf(account)});
            while (c.moveToNext()) {
                result.add(c.getInt(0));
            }
            c.close();
        } catch (Exception e) {
            FileLog.e(e);
        }
        return result;
    }

    /** Bitta Story uchun saqlangan ko'ruvchilar (oxirgi ko'rgani birinchi). */
    public ArrayList<ViewerRecord> getViewers(int account, long dialogId, int storyId) {
        ArrayList<ViewerRecord> result = new ArrayList<>();
        try {
            SQLiteDatabase db = getReadableDatabase();
            // AlfaGram: story id faqat egasi ichida yagona — boshqa kanal/profil story'si aralashmasin (dialog_id=0 — eski yozuvlar)
            Cursor c = db.rawQuery("SELECT user_id, view_date FROM views WHERE account=? AND story_id=? AND (dialog_id=? OR dialog_id=0) ORDER BY view_date DESC",
                    new String[]{String.valueOf(account), String.valueOf(storyId), String.valueOf(dialogId)});
            while (c.moveToNext()) {
                ViewerRecord r = new ViewerRecord();
                r.userId = c.getLong(0);
                r.viewDate = c.getInt(1);
                result.add(r);
            }
            c.close();
        } catch (Exception e) {
            FileLog.e(e);
        }
        return result;
    }

    /** Umumiy statistika: nechta Story, nechta noyob ko'ruvchi saqlangan. */
    public int[] getStats(int account) {
        int stories = 0;
        int viewers = 0;
        try {
            SQLiteDatabase db = getReadableDatabase();
            Cursor c1 = db.rawQuery("SELECT COUNT(*) FROM stories WHERE account=?", new String[]{String.valueOf(account)});
            if (c1.moveToNext()) stories = c1.getInt(0);
            c1.close();
            Cursor c2 = db.rawQuery("SELECT COUNT(DISTINCT user_id) FROM views WHERE account=?", new String[]{String.valueOf(account)});
            if (c2.moveToNext()) viewers = c2.getInt(0);
            c2.close();
        } catch (Exception e) {
            FileLog.e(e);
        }
        return new int[]{stories, viewers};
    }
}
