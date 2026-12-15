package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AlfaCard;
import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.AlfaLink;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;

import java.util.ArrayList;

/**
 * «AlfaGram sahifam» tahriri: «Men haqimda» + 8 tagacha havola + yashirish. Faqat egasi (imzolangan tasdiq bilan).
 * Saqlangan ma'lumot alfagram.uz/&lt;username&gt; sahifasida va AlfaGram ilovasida ko'rinadi; Telegram profiliga tegmaydi.
 */
public class AlfaCardEditActivity extends BaseFragment {

    private static final int done_button = 1;

    private FrameLayout root;
    private LinearLayout form;
    private EditTextBoldCursor aboutField;
    private LinearLayout linksBox;
    private TextView addLinkButton;
    private TextCheckCell hiddenCell;
    private ActionBarMenuItem doneButton;
    private final ArrayList<EditTextBoldCursor> linkFields = new ArrayList<>();
    private String initialState = "";
    private boolean loaded;
    private boolean saving;

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(AlfaCyrillic.ui("AlfaGram sahifam"));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    if (onBackPressed(true)) {
                        finishFragment();
                    }
                } else if (id == done_button) {
                    save();
                }
            }
        });
        ActionBarMenu menu = actionBar.createMenu();
        doneButton = menu.addItemWithWidth(done_button, R.drawable.ic_ab_done, dp(56));
        doneButton.setContentDescription(LocaleController.getString(R.string.Done));
        doneButton.setEnabled(false);
        doneButton.setAlpha(0.4f);

        root = new FrameLayout(context);
        ThemeBind.backgroundColor(root, Theme.key_windowBackgroundWhite);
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
        AlfaCard.signIn(currentAccount, (card, error) -> {
            if (isFinishing() || getParentActivity() == null) return;
            if (card == null) {
                showError(error);
                return;
            }
            buildForm(card);
        });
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

    private void buildForm(AlfaCard.Card card) {
        Context context = getParentActivity();
        root.removeAllViews();
        linkFields.clear();

        ScrollView scroll = new ScrollView(context);
        form = new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(form, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        String link = AlfaLink.linkFor(UserConfig.getInstance(currentAccount).getCurrentUser());
        form.addView(info(context, AlfaCyrillic.uiFormat("Bu ma'lumotlar %s sahifangizda va AlfaGram ilovasida hammaga ko'rinadi. Telegram profilingizga qo'shilmaydi — uni faqat siz o'zgartira olasiz.",
                link != null ? link.replace("https://", "") : "alfagram.uz")),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 16, 21, 4));

        form.addView(header(context, AlfaCyrillic.ui("Men haqimda")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 16, 21, 0));
        aboutField = field(context, AlfaCyrillic.ui("Masalan: dizayner, Toshkent. Buyurtmalar uchun yozing"), true);
        aboutField.setFilters(new InputFilter[]{new InputFilter.LengthFilter(AlfaCard.MAX_ABOUT)});
        aboutField.setText(card.about);
        form.addView(aboutField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 4, 21, 0));

        form.addView(header(context, AlfaCyrillic.ui("Havolalar")), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 24, 21, 0));
        linksBox = new LinearLayout(context);
        linksBox.setOrientation(LinearLayout.VERTICAL);
        form.addView(linksBox, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        for (AlfaCard.Link l : card.links) {
            EditTextBoldCursor lf = addLinkRow(context, l.url);
            if (lf != null) lf.setTag(l);   // sarlavhasi saqlanib qolsin
        }
        if (card.links.isEmpty()) {
            addLinkRow(context, "");
        }

        addLinkButton = new TextView(context);
        addLinkButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        addLinkButton.setTypeface(AndroidUtilities.bold());
        ThemeBind.textColor(addLinkButton, Theme.key_windowBackgroundWhiteBlueText4);
        addLinkButton.setText("+ " + AlfaCyrillic.ui("Havola qo'shish"));
        addLinkButton.setPadding(dp(21), dp(12), dp(21), dp(12));
        addLinkButton.setBackground(Theme.getSelectorDrawable(false));
        addLinkButton.setOnClickListener(v -> {
            EditTextBoldCursor f = addLinkRow(context, "");
            if (f != null) {
                f.requestFocus();
                AndroidUtilities.showKeyboard(f);
            }
        });
        form.addView(addLinkButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
        form.addView(info(context, AlfaCyrillic.ui("YouTube, Instagram, TikTok, kanal, portfolio yoki sayt havolasi. @username yozsangiz — Telegram havolasi bo'ladi.")),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 21, 0, 21, 8));

        hiddenCell = new TextCheckCell(context);
        hiddenCell.setTextAndValueAndCheck(AlfaCyrillic.ui("Sahifani yashirish"),
                AlfaCyrillic.ui("Yoqilsa, ma'lumotlaringiz hech kimga ko'rinmaydi (o'chirilmaydi)"), card.hidden, true, false);
        hiddenCell.setOnClickListener(v -> hiddenCell.setChecked(!hiddenCell.isChecked()));
        form.addView(hiddenCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 24));

        updateAddButton();
        initialState = state();
        loaded = true;
        doneButton.setEnabled(true);
        doneButton.setAlpha(1f);
    }

    private EditTextBoldCursor addLinkRow(Context context, String value) {
        if (linkFields.size() >= AlfaCard.MAX_LINKS) return null;
        FrameLayout row = new FrameLayout(context);
        EditTextBoldCursor f = field(context, "instagram.com/…", false);
        f.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        f.setFilters(new InputFilter[]{new InputFilter.LengthFilter(300)});
        f.setText(value);
        f.setPadding(0, dp(6), dp(40), dp(8));
        row.addView(f, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 21, 0, 21, 0));

        ImageView remove = new ImageView(context);
        remove.setScaleType(ImageView.ScaleType.CENTER);
        remove.setImageResource(R.drawable.msg_close);
        remove.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_windowBackgroundWhiteGrayIcon), PorterDuff.Mode.SRC_IN));
        remove.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP));
        remove.setContentDescription(AlfaCyrillic.ui("O'chirish"));
        remove.setOnClickListener(v -> {
            linkFields.remove(f);
            linksBox.removeView(row);
            updateAddButton();
        });
        row.addView(remove, LayoutHelper.createFrame(40, 40, Gravity.RIGHT | Gravity.TOP, 0, 2, 13, 0));

        linksBox.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));
        linkFields.add(f);
        updateAddButton();
        return f;
    }

    private void updateAddButton() {
        if (addLinkButton != null) {
            addLinkButton.setVisibility(linkFields.size() >= AlfaCard.MAX_LINKS ? View.GONE : View.VISIBLE);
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
        for (EditTextBoldCursor f : linkFields) {
            String s = f.getText().toString().trim();
            if (!s.isEmpty()) sb.append(s).append('\u0002');
        }
        sb.append(hiddenCell != null && hiddenCell.isChecked());
        return sb.toString();
    }

    private void save() {
        if (!loaded || saving) return;
        AlfaCard.Card card = new AlfaCard.Card();
        card.about = aboutField.getText().toString().trim();
        for (EditTextBoldCursor f : linkFields) {
            String raw = f.getText().toString().trim();
            if (raw.isEmpty()) continue;
            String url = AlfaCard.normalizeUrl(raw);
            if (url == null) {
                AndroidUtilities.shakeViewSpring(f, -6);
                f.requestFocus();
                BulletinFactory.of(this).createErrorBulletin(AlfaCyrillic.ui("Havola noto'g'ri: ") + raw).show();
                return;
            }
            AlfaCard.Link l = new AlfaCard.Link();
            l.url = url;
            if (f.getTag() instanceof AlfaCard.Link && url.equals(((AlfaCard.Link) f.getTag()).url)) {
                l.title = ((AlfaCard.Link) f.getTag()).title;   // havola o'zgarmagan — sarlavhasi qoladi
            }
            card.links.add(l);
        }
        card.hidden = hiddenCell.isChecked();
        saving = true;
        final AlertDialog progress = new AlertDialog(getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
        progress.setCanCancel(false);
        progress.showDelayed(300);
        AlfaCard.save(currentAccount, card, (saved, error) -> {
            saving = false;
            try {
                progress.dismiss();
            } catch (Throwable ignore) {
            }
            if (isFinishing()) return;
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
            BulletinFactory.of(last).createSimpleBulletin(R.raw.contact_check, AlfaCyrillic.ui("AlfaGram sahifangiz saqlandi")).show();
        });
    }

    @Override
    public boolean isSwipeBackEnabled(android.view.MotionEvent event) {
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
