package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AlfaCard;
import org.telegram.messenger.AlfaCardStyle;
import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;

/**
 * AlfaGram sahifasi statistikasi (faqat egasiga): bu hafta / 30 kunlik ko'rish va bosishlar, kunlik ustunlar,
 * har havola necha marta bosilgani. Bir kunda bir odam bir marta sanaladi.
 */
public class AlfaCardStatsSheet extends BottomSheet {

    private final Theme.ResourcesProvider rp;
    private final LinearLayout box;
    private final String channel;
    private final BaseFragment fragment;

    public static void show(BaseFragment fragment, String channel) {
        show(fragment, channel, -1);
    }

    /** accent — sahifa rangi (-1: kartochkadan yoki standart). */
    public static void show(BaseFragment fragment, String channel, int accent) {
        if (fragment == null || fragment.getParentActivity() == null) return;
        new AlfaCardStatsSheet(fragment, channel, accent).show();
    }

    private final int accentHint;

    private AlfaCardStatsSheet(BaseFragment fragment, String channel, int accentHint) {
        super(fragment.getParentActivity(), false, fragment.getResourceProvider());
        this.fragment = fragment;
        this.channel = channel;
        this.accentHint = accentHint;
        this.rp = fragment.getResourceProvider();
        fixNavigationBar(Theme.getColor(Theme.key_dialogBackground, rp));
        Context a = fragment.getParentActivity();

        box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(18), dp(20), dp(16));
        TextView title = new TextView(a);
        title.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        title.setTypeface(AndroidUtilities.bold());
        title.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        title.setText(AlfaCyrillic.ui("Sahifa statistikasi"));
        box.addView(title);

        ScrollView scroll = new ScrollView(a);
        scroll.addView(box);
        setCustomView(scroll);

        RadialProgressView progress = new RadialProgressView(a, rp);
        progress.setSize(dp(28));
        box.addView(progress, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 96));
        AlfaCard.stats(fragment.getCurrentAccount(), channel, (s, error) -> {
            box.removeView(progress);
            if (s == null) {
                box.addView(text(a, error != null ? error : AlfaCyrillic.ui("Yuklab bo'lmadi"), 14, false), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 0));
                return;
            }
            bind(a, s);
        });
    }

    private void bind(Context a, AlfaCard.Stats s) {
        int accent = AlfaCardStyle.themeColor(0);
        AlfaCard.Card own = channel == null ? AlfaCard.ownCard(fragment.getCurrentAccount()) : AlfaCard.cachedChannel(channel);
        if (accentHint != -1) accent = accentHint;
        else if (own != null) accent = AlfaCardStyle.themeColor(own.theme);

        LinearLayout tiles = new LinearLayout(a);
        tiles.setOrientation(LinearLayout.HORIZONTAL);
        tiles.addView(tile(a, s.weekViews, AlfaCyrillic.ui("ko'rish — bu hafta"), accent), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 0, 0, 8, 0));
        tiles.addView(tile(a, s.weekClicks, AlfaCyrillic.ui("havola bosildi — bu hafta"), accent), LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        box.addView(tiles, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 16, 0, 0));

        box.addView(text(a, AlfaCyrillic.uiFormat("30 kunda: %d ko'rish, %d bosish", s.totalViews, s.totalClicks), 13, false),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 2, 12, 0, 0));

        Chart chart = new Chart(a, s.days, accent);
        box.addView(chart, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 120, 0, 10, 0, 0));
        box.addView(text(a, AlfaCyrillic.ui("Kunlik ko'rishlar (oxirgi 14 kun); quyuqroq qismi — havola bosishlar"), 12, false),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 2, 6, 0, 0));

        if (!s.linkClicks.isEmpty()) {
            box.addView(text(a, AlfaCyrillic.ui("Havolalar (30 kun)"), 15, true), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 20, 0, 6));
            for (java.util.Map.Entry<String, Integer> e : s.linkClicks.entrySet()) {
                String url = e.getKey();
                String title = null;
                if (own != null) {
                    for (AlfaCard.Link l : own.links) {
                        if (url.equals(l.url) && !TextUtils.isEmpty(l.title)) title = l.title;
                    }
                }
                LinearLayout r = new LinearLayout(a);
                r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(Gravity.CENTER_VERTICAL);
                String shortUrl = url.replaceFirst("^https?://(www\\.)?", "");
                TextView name = text(a, title != null ? title + " · " + shortUrl : AlfaCard.kindName(AlfaCardStyle.kindOf(url)) + " · " + shortUrl, 14, false);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                name.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
                r.addView(name, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
                TextView count = text(a, String.valueOf(e.getValue() == null ? 0 : e.getValue()), 14, true);
                count.setTextColor(accent);
                r.addView(count, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 12, 0, 0, 0));
                box.addView(r, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36));
            }
        }
        box.addView(text(a, AlfaCyrillic.ui("Bir odam bir kunda bir marta sanaladi. Siz o'zingiz ochganingiz sanalmaydi."), 12, false),
                LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 2, 14, 0, 0));
    }

    private View tile(Context a, int value, String label, int accent) {
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(14), dp(12), dp(14), dp(12));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(ColorUtils.setAlphaComponent(accent, 0x22));
        t.setBackground(bg);
        TextView v = text(a, String.valueOf(value), 24, true);
        v.setTextColor(accent);
        t.addView(v);
        t.addView(text(a, label, 12, false));
        return t;
    }

    private TextView text(Context a, String s, int sp, boolean bold) {
        TextView t = new TextView(a);
        t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sp);
        if (bold) t.setTypeface(AndroidUtilities.bold());
        t.setTextColor(Theme.getColor(bold ? Theme.key_dialogTextBlack : Theme.key_dialogTextGray2, rp));
        t.setText(s);
        return t;
    }

    /** Oxirgi 14 kunlik ustunlar: ko'rish (och) va bosish (to'q) ustma-ust. */
    private static class Chart extends View {
        private final ArrayList<int[]> days;
        private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dark = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Chart(Context c, ArrayList<int[]> all, int accent) {
            super(c);
            int from = Math.max(0, all.size() - 14);
            this.days = new ArrayList<>(all.subList(from, all.size()));
            light.setColor(ColorUtils.setAlphaComponent(accent, 0x55));
            dark.setColor(accent);
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            int n = days.size();
            if (n == 0) return;
            int max = 1;
            for (int[] d : days) max = Math.max(max, Math.max(d[0], d[1]));
            float w = getWidth(), h = getHeight();
            float slot = w / n, bw = Math.min(slot * 0.62f, dp(18));
            for (int i = 0; i < n; i++) {
                float cx = slot * i + slot / 2f;
                float vh = Math.max(dp(3), h * days.get(i)[0] / (float) max);
                r.set(cx - bw / 2f, h - vh, cx + bw / 2f, h);
                canvas.drawRoundRect(r, dp(4), dp(4), light);
                if (days.get(i)[1] > 0) {
                    float ch = Math.max(dp(3), h * days.get(i)[1] / (float) max);
                    r.set(cx - bw / 2f, h - ch, cx + bw / 2f, h);
                    canvas.drawRoundRect(r, dp(4), dp(4), dark);
                }
            }
        }
    }
}
