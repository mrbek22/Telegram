package org.telegram.ui;

import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import org.telegram.messenger.AlfaAccountsPrivacy;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;

import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.IconBackgroundColors;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;

/**
 * AlfaGram — "Akkauntlarni boshqarish": barcha kirilgan akkauntlar ro'yxati.
 * Sozlamalardagi "Hisoblar" bo'limida faqat SETTINGS_LIMIT ta akkaunt ko'rinadi, qolganlari shu yerda.
 */
public class AlfaAccountsActivity extends UniversalFragment {

    public static final int SETTINGS_LIMIT = 3;

    private static final int BUTTON_ADD_ACCOUNT = 1;

    @Override
    protected CharSequence getTitle() {
        return AlfaCyrillic.ui("Akkauntlarni boshqarish");
    }

    @Override
    public void onResume() {
        super.onResume();
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(false);
        }
    }

    /** Kirilgan akkauntlar, kirish vaqti bo'yicha (joriy akkaunt ham); maxfiylari chiqmaydi. */
    public static ArrayList<Integer> getAccounts(int exclude) {
        return getAccounts(exclude, false);
    }

    /** includeHidden — «Maxfiy akkauntlar» sahifasi uchun hammasi. */
    public static ArrayList<Integer> getAccounts(int exclude, boolean includeHidden) {
        ArrayList<Integer> accounts = new ArrayList<>();
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (UserConfig.getInstance(a).isClientActivated() && a != exclude && (includeHidden || a == UserConfig.selectedAccount || !org.telegram.messenger.AlfaAccountsPrivacy.isHidden(a))) {
                accounts.add(a);
            }
        }
        org.telegram.messenger.AlfaAccountOrder.sort(accounts); // AlfaGram: foydalanuvchi tartibi
        return accounts;
    }

    /** Bo'sh akkaunt o'rniga kirish oynasini ochadi. */
    public static void addAccount(BaseFragment fragment) {
        for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (!UserConfig.getInstance(a).isClientActivated()) {
                fragment.presentFragment(new LoginActivity(a));
                return;
            }
        }
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        ArrayList<Integer> others = getAccounts(currentAccount);

        items.add(UItem.asHeader(AlfaCyrillic.ui("Joriy akkaunt")));
        items.add(SettingsActivity.AccountCell.Factory.ofGear(0, currentAccount));
        items.add(UItem.asShadow(null));

        if (!others.isEmpty()) {
            items.add(UItem.asHeader(AlfaCyrillic.ui("Boshqa akkauntlar") + " (" + others.size() + ")"));
            reorderable = others.size() >= 2;
            if (reorderable) {
                adapter.reorderSectionStart();
            }
            for (int i = 0; i < others.size(); i++) {
                items.add(SettingsActivity.AccountCell.Factory.ofGear(i + 1, others.get(i)));
            }
            if (reorderable) {
                adapter.reorderSectionEnd();
            }
            items.add(UItem.asShadow(null));
        }

        if (UserConfig.getActivatedAccountsCount() < UserConfig.MAX_ACCOUNT_COUNT) {
            items.add(SettingsActivity.SettingCell.Factory.of(BUTTON_ADD_ACCOUNT, IconBackgroundColors.GREEN.top, IconBackgroundColors.GREEN.bottom, org.telegram.messenger.R.drawable.settings_invite, AlfaCyrillic.ui("Akkaunt qo'shish")));
        }
        items.add(UItem.asShadow(AlfaCyrillic.uiFormat("AlfaGram'da %d tagacha akkaunt qo'shish mumkin.", UserConfig.MAX_ACCOUNT_COUNT) + "\n" + AlfaCyrillic.ui("⚙ — akkauntni sozlash: asosiy qilish, to'xtatish, bosh ekranga chiqarish, nomi, mavzusi, yashirish, chiqish.")));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.instanceOf(SettingsActivity.AccountCell.Factory.class)) {
            final int account = item.intValue;
            // o'ngdagi ⚙ bosildi — akkaunt sozlamalari
            boolean gear = org.telegram.messenger.LocaleController.isRTL ? x < AndroidUtilities.dp(64) : x > view.getWidth() - AndroidUtilities.dp(64);
            if (gear) {
                showAccountMenu(account, view);
                return;
            }
            if (account == currentAccount) {
                finishFragment();
            } else if (LaunchActivity.instance != null) {
                LaunchActivity.instance.switchToAccount(account, true);
            }
        } else if (item.instanceOf(SettingsActivity.SettingCell.Factory.class) && item.id == BUTTON_ADD_ACCOUNT) {
            addAccount(this);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        if (item.instanceOf(SettingsActivity.AccountCell.Factory.class)) {
            // AlfaGram: bosib turib surish — tartib; surilmasa — menyu
            if (reorderable && listView != null && listView.itemTouchHelper != null && view.getParent() == listView) {
                androidx.recyclerview.widget.RecyclerView.ViewHolder holder = listView.getChildViewHolder(view);
                if (holder != null && listView.adapter.isReorderItem(holder.getAdapterPosition())) {
                    dragAccount = item.intValue;
                    dragMoved = false;
                    listView.itemTouchHelper.startDrag(holder);
                    return true;
                }
            }
            showAccountMenu(item.intValue, view);
            return true;
        }
        return false;
    }

    // AlfaGram: akkaunt tartibi
    private boolean reorderable;
    private int dragAccount = -1;
    private boolean dragMoved;

    @Override
    protected void onListCreated(org.telegram.ui.Components.UniversalRecyclerView list) {
        list.listenReorder(this::onAccountsReordered);
        list.setReorderLongPressEnabled(false);
        list.allowReorder(true);
    }

    private void onAccountsReordered(int sectionId, ArrayList<UItem> sectionItems) {
        dragMoved = true;
        ArrayList<Integer> visible = new ArrayList<>();
        for (UItem it : sectionItems) {
            if (it != null && it.instanceOf(SettingsActivity.AccountCell.Factory.class)) {
                visible.add(it.intValue);
            }
        }
        org.telegram.messenger.AlfaAccountOrder.applyVisibleOrder(visible);
    }

    @Override
    protected void onListReorderEnd(androidx.recyclerview.widget.RecyclerView.ViewHolder viewHolder) {
        final int account = dragAccount;
        final boolean moved = dragMoved;
        dragAccount = -1;
        dragMoved = false;
        if (account < 0 || listView == null) {
            return;
        }
        if (moved) {
            listView.post(() -> {
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(false);
                }
            });
        } else if (viewHolder != null && viewHolder.itemView.isAttachedToWindow()) {
            showAccountMenu(account, viewHolder.itemView);
        }
    }

    private void refresh() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private void bulletin(String text) {
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, AlfaCyrillic.ui(text)).show();
    }

    /** ⚙ menyusi: asosiy, to'xtatish, bosh ekranga, nomini o'zgartirish, mavzu, yashirish, chiqish. */
    private void showAccountMenu(int account, View view) {
        final boolean isCurrent = account == currentAccount;
        final boolean primary = AlfaAccountsPrivacy.isPrimary(account);
        final boolean paused = AlfaAccountsPrivacy.isPaused(account);
        ItemOptions o = ItemOptions.makeOptions(this, view);
        o.add(R.drawable.msg_home, AlfaCyrillic.ui(primary ? "Asosiy akkauntdan olib tashlash" : "Asosiy akkaunt sifatida tanlash"), () -> {
            AlfaAccountsPrivacy.setPrimary(account, !primary);
            bulletin(primary ? "Asosiy akkaunt olib tashlandi" : "Ilova ochilganda shu akkaunt ochiladi");
        });
        if (!isCurrent) {
            o.add(paused ? R.drawable.msg_unmute : R.drawable.msg_mute, AlfaCyrillic.ui(paused ? "Akkauntni qayta yoqish" : "Akkauntni ishdan to'xtatish"), () -> {
                AlfaAccountsPrivacy.setPaused(account, !paused);
                bulletin(paused ? "Akkaunt qayta yoqildi" : "Akkaunt to'xtatildi: bildirishnoma kelmaydi");
            });
        }
        o.add(R.drawable.msg_shareout, AlfaCyrillic.ui("Bosh ekranga chiqarish"), () -> addHomeShortcut(account));
        o.add(R.drawable.msg_edit, AlfaCyrillic.ui("Akkaunt nomini o'zgartirish"), () -> showRename(account));
        o.add(R.drawable.msg_palette, AlfaCyrillic.ui("Akkaunt mavzusi"), () -> showThemePicker(account));
        if (!isCurrent) {
            o.add(R.drawable.msg_secret, AlfaCyrillic.ui("Yashirish"), () -> {
                AlfaAccountsPrivacy.setHidden(account, true);
                refresh();
                bulletin("Akkaunt maxfiy akkauntlarga o'tdi");
            });
        }
        o.add(R.drawable.msg_leave, AlfaCyrillic.ui("Chiqish"), true, () -> confirmLogout(account));
        o.show();
    }

    private String displayName(int account) {
        String alias = AlfaAccountsPrivacy.alias(account);
        if (alias != null) {
            return alias;
        }
        TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
        return user != null ? UserObject.getUserName(user) : "AlfaGram";
    }

    private void showRename(int account) {
        if (getParentActivity() == null) {
            return;
        }
        Context context = getParentActivity();
        EditTextBoldCursor edit = new EditTextBoldCursor(context);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        edit.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        edit.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint));
        edit.setHint(AlfaCyrillic.ui("Masalan: Ish, Do'kon, Shaxsiy"));
        edit.setCursorColor(Theme.getColor(Theme.key_dialogTextBlack));
        edit.setCursorSize(AndroidUtilities.dp(20));
        edit.setCursorWidth(1.5f);
        edit.setLineColors(Theme.getColor(Theme.key_dialogInputField), Theme.getColor(Theme.key_dialogInputFieldActivated), Theme.getColor(Theme.key_text_RedBold));
        edit.setSingleLine(true);
        edit.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(6));
        String alias = AlfaAccountsPrivacy.alias(account);
        edit.setText(alias != null ? alias : "");
        edit.setSelection(edit.length());
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        TextView info = new TextView(context);
        info.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        info.setTextColor(Theme.getColor(Theme.key_dialogTextGray2));
        info.setText(AlfaCyrillic.ui("Bu nom faqat sizga, shu telefonda ko'rinadi. Bo'sh qoldirsangiz — asl ism."));
        layout.addView(info, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 24, 4, 24, 4));
        layout.addView(edit, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 24, 4, 24, 4));
        AlertDialog.Builder b = new AlertDialog.Builder(context);
        b.setTitle(AlfaCyrillic.ui("Akkaunt nomi"));
        b.setView(layout);
        b.setNegativeButton(AlfaCyrillic.ui("Bekor qilish"), null);
        b.setPositiveButton(AlfaCyrillic.ui("Saqlash"), (d, w) -> {
            AlfaAccountsPrivacy.setAlias(account, edit.getText().toString());
            refresh();
        });
        showDialog(b.create());
        edit.requestFocus();
        AndroidUtilities.runOnUIThread(() -> AndroidUtilities.showKeyboard(edit), 200);
    }

    private void showThemePicker(int account) {
        if (getParentActivity() == null) {
            return;
        }
        final ArrayList<Theme.ThemeInfo> themes = new ArrayList<>();
        for (Theme.ThemeInfo t : Theme.themes) {
            if (t != null && t.info == null) { // o'rnatilgan mavzular (bulutdagi yuklanmaganlar emas)
                themes.add(t);
            }
        }
        String current = AlfaAccountsPrivacy.theme(account);
        CharSequence[] names = new CharSequence[themes.size() + 1];
        names[0] = (current == null ? "✓ " : "") + AlfaCyrillic.ui("Umumiy mavzu (o'zgarmaydi)");
        for (int i = 0; i < themes.size(); i++) {
            Theme.ThemeInfo t = themes.get(i);
            names[i + 1] = (t.getKey().equals(current) ? "✓ " : "") + t.getName();
        }
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(AlfaCyrillic.ui("Akkaunt mavzusi"));
        b.setItems(names, (d, which) -> {
            if (which == 0) {
                AlfaAccountsPrivacy.setTheme(account, null);
                bulletin("Bu akkaunt umumiy mavzuda");
                return;
            }
            Theme.ThemeInfo t = themes.get(which - 1);
            AlfaAccountsPrivacy.setTheme(account, t.getKey());
            if (account == currentAccount) {
                AlfaAccountsPrivacy.applyThemeFor(account);
            }
            bulletin("Shu akkauntga o'tganda mavzu o'zi almashadi");
        });
        showDialog(b.create());
    }

    private void addHomeShortcut(int account) {
        Context context = ApplicationLoader.applicationContext;
        try {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                bulletin("Telefoningiz bosh ekranga yorliq qo'shishni qo'llamaydi");
                return;
            }
            // AlfaGram: maxfiy akkaunt bosh ekranda ko'rinmasin (yorliq uni parolsiz ochardi)
            if (org.telegram.messenger.AlfaAccountsPrivacy.isHidden(account)) {
                bulletin("Maxfiy akkaunt uchun yorliq qo'shib bo'lmaydi");
                return;
            }
            Intent intent = new Intent(context, LaunchActivity.class);
            intent.setAction("alfa.OPEN_ACCOUNT." + account);
            intent.putExtra("currentAccount", account);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            ShortcutInfoCompat shortcut = new ShortcutInfoCompat.Builder(context, "alfa_acc_" + UserConfig.getInstance(account).getClientUserId())
                    .setShortLabel(displayName(account))
                    .setIcon(IconCompat.createWithBitmap(avatarBitmap(account)))
                    .setIntent(intent)
                    .build();
            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null);
        } catch (Throwable e) {
            FileLog.e(e);
            bulletin("Yorliq qo'shib bo'lmadi");
        }
    }

    private static Bitmap avatarBitmap(int account) {
        int size = AndroidUtilities.dp(58);
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        TLRPC.User user = UserConfig.getInstance(account).getCurrentUser();
        Bitmap photo = null;
        try {
            if (user != null && user.photo != null && user.photo.photo_small != null) {
                File f = FileLoader.getInstance(account).getPathToAttach(user.photo.photo_small, true);
                if (f != null && f.exists()) {
                    photo = BitmapFactory.decodeFile(f.getAbsolutePath());
                }
            }
        } catch (Throwable ignore) {
        }
        if (photo != null) {
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            BitmapShader shader = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            float scale = size / (float) Math.min(photo.getWidth(), photo.getHeight());
            m.setScale(scale, scale);
            shader.setLocalMatrix(m);
            paint.setShader(shader);
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        } else {
            AvatarDrawable avatar = new AvatarDrawable();
            avatar.setInfo(account, user);
            avatar.setBounds(0, 0, size, size);
            avatar.draw(canvas);
        }
        return bitmap;
    }

    private void confirmLogout(int account) {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(getParentActivity());
        b.setTitle(AlfaCyrillic.ui("Akkauntdan chiqish"));
        b.setMessage(AlfaCyrillic.uiFormat("«%s» akkauntidan chiqasizmi? Qayta kirish uchun telefon raqami va kod kerak bo'ladi.", displayName(account)));
        b.setNegativeButton(AlfaCyrillic.ui("Bekor qilish"), null);
        b.setPositiveButton(AlfaCyrillic.ui("Chiqish"), (d, w) -> {
            AlfaAccountsPrivacy.setPrimary(account, false);
            AlfaAccountsPrivacy.setHidden(account, false);
            AlfaAccountsPrivacy.setPaused(account, false);
            AlfaAccountsPrivacy.setTheme(account, null);
            AlfaAccountsPrivacy.setAlias(account, null);
            MessagesController.getInstance(account).performLogout(1);
            AndroidUtilities.runOnUIThread(this::refresh, 500);
        });
        AlertDialog dialog = b.create();
        showDialog(dialog);
        TextView button = (TextView) dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        if (button != null) {
            button.setTextColor(Theme.getColor(Theme.key_text_RedBold));
        }
    }
}
