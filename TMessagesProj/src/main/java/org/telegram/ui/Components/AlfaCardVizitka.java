package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.widget.ImageView;
import android.widget.LinearLayout;

import com.google.zxing.EncodeHintType;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import org.telegram.messenger.AlfaCard;
import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.TelegramQRCodeWriter;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Stories.recorder.ButtonWithCounterView;

import java.util.HashMap;

/**
 * «QR vizitka»: sahifa rangidagi chiroyli rasm — rasm, ism, havola, qisqa matn va QR kod. Peshtaxta, vizitka yoki
 * storyga qo'yish uchun; ulashish orqali saqlab olinadi.
 */
public class AlfaCardVizitka {

    public static void show(BaseFragment fragment, BackupImageView avatarView, String name, String link, AlfaCard.Card card, int accent) {
        if (fragment == null || fragment.getParentActivity() == null || link == null) return;
        Context a = fragment.getParentActivity();
        Bitmap avatar = null;
        try {
            if (avatarView != null) avatar = avatarView.getImageReceiver().getBitmap();
        } catch (Throwable ignore) {
        }
        final Bitmap image = make(name, link, card != null ? card.about : null, avatar, accent);
        if (image == null) return;

        BottomSheet sheet = new BottomSheet(a, false, fragment.getResourceProvider());
        sheet.fixNavigationBar(Theme.getColor(Theme.key_dialogBackground, fragment.getResourceProvider()));
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(12));
        ImageView preview = new ImageView(a);
        preview.setAdjustViewBounds(true);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setImageBitmap(image);
        int maxH = (int) (AndroidUtilities.displaySize.y * 0.55f);
        box.addView(preview, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        preview.setMaxHeight(maxH);

        ButtonWithCounterView share = new ButtonWithCounterView(a, true, fragment.getResourceProvider());
        share.setRoundRadius(12);
        share.setText(AlfaCyrillic.ui("Rasmni ulashish yoki saqlash"), false);
        share.setOnClickListener(v -> {
            Uri uri = AndroidUtilities.getBitmapShareUri(image, "alfagram_vizitka.png", Bitmap.CompressFormat.PNG);
            if (uri == null) return;
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("image/png");
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.putExtra(Intent.EXTRA_TEXT, link);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                AndroidUtilities.findActivity(a).startActivityForResult(Intent.createChooser(i, AlfaCyrillic.ui("QR vizitka")), 500);
            } catch (ActivityNotFoundException e) {
                FileLog.e(e);
            }
        });
        box.addView(share, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 14, 0, 0));
        sheet.setCustomView(box);
        fragment.showDialog(sheet);
    }

    /** 1080×1350 (Instagram/story uchun qulay) vizitka rasmi. */
    static Bitmap make(String name, String link, String about, Bitmap avatar, int accent) {
        try {
            final int W = 1080, H = 1350;
            Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            int[] g = AlfaCardSheet.gradient(accent);
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setShader(new LinearGradient(0, 0, W, H, g[0], g[1], Shader.TileMode.CLAMP));
            c.drawRect(0, 0, W, H, bg);

            // oq kartochka
            Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
            white.setColor(0xFFFFFFFF);
            RectF card = new RectF(72, 190, W - 72, H - 150);
            c.drawRoundRect(card, 56, 56, white);

            // rasm (kartochka ustida, yarmi tashqarida)
            float cx = W / 2f, ay = 190, ar = 118;
            c.drawCircle(cx, ay, ar + 12, white);
            if (avatar != null && !avatar.isRecycled()) {
                Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
                BitmapShader sh = new BitmapShader(avatar, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                Matrix m = new Matrix();
                float s = (ar * 2f) / Math.min(avatar.getWidth(), avatar.getHeight());
                m.setScale(s, s);
                m.postTranslate(cx - avatar.getWidth() * s / 2f, ay - avatar.getHeight() * s / 2f);
                sh.setLocalMatrix(m);
                ap.setShader(sh);
                c.drawCircle(cx, ay, ar, ap);
            } else {
                Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
                ap.setColor(accent);
                c.drawCircle(cx, ay, ar, ap);
                TextPaint ip = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                ip.setColor(0xFFFFFFFF);
                ip.setTextSize(96);
                ip.setTypeface(Typeface.DEFAULT_BOLD);
                ip.setTextAlign(Paint.Align.CENTER);
                String ini = TextUtils.isEmpty(name) ? "A" : name.substring(0, 1).toUpperCase();
                c.drawText(ini, cx, ay + 34, ip);
            }

            // ism
            TextPaint np = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            np.setColor(0xFF101418);
            np.setTextSize(64);
            np.setTypeface(Typeface.DEFAULT_BOLD);
            np.setTextAlign(Paint.Align.CENTER);
            CharSequence nm = TextUtils.ellipsize(name == null ? "" : name, np, card.width() - 120, TextUtils.TruncateAt.END);
            c.drawText(nm, 0, nm.length(), cx, 400, np);

            // havola
            TextPaint lp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            lp.setColor(accent);
            lp.setTextSize(40);
            lp.setTypeface(Typeface.DEFAULT_BOLD);
            lp.setTextAlign(Paint.Align.CENTER);
            c.drawText(link.replace("https://", ""), cx, 462, lp);

            // qisqa matn (3 qatorgacha)
            float qrTop = 520;
            if (!TextUtils.isEmpty(about)) {
                TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
                tp.setColor(0xFF5B6573);
                tp.setTextSize(36);
                int w = (int) card.width() - 140;
                StaticLayout sl = StaticLayout.Builder.obtain(about, 0, about.length(), tp, w)
                        .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(3).setEllipsize(TextUtils.TruncateAt.END).build();
                c.save();
                c.translate(cx - w / 2f, 500);
                sl.draw(c);
                c.restore();
                qrTop = 500 + sl.getHeight() + 30;
            }

            // QR
            int qrSize = (int) Math.min(520, card.bottom - 60 - qrTop);
            HashMap<EncodeHintType, Object> hints = new HashMap<>();
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 0);
            Bitmap qr = new TelegramQRCodeWriter().encode(link, qrSize, qrSize, hints, null, 0.75f, 0xFFFFFFFF, 0xFF101418);
            if (qr != null) {
                c.drawBitmap(qr, cx - qr.getWidth() / 2f, qrTop, null);
            }

            // pastki yozuv
            TextPaint fp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            fp.setColor(0xF2FFFFFF);
            fp.setTextSize(40);
            fp.setTypeface(Typeface.DEFAULT_BOLD);
            fp.setTextAlign(Paint.Align.CENTER);
            c.drawText(AlfaCyrillic.ui("Kamerani QR kodga qarating · AlfaGram"), cx, H - 70, fp);
            return bmp;
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }
}
