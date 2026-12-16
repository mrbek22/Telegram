package org.telegram.ui.Components;

import android.content.Intent;
import android.net.Uri;

import org.telegram.messenger.AlfaCyrillic;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.VideoEditedInfo;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ChatActivity;

/**
 * AlfaGram — galereyadagi oddiy videoni dumaloq video xabar qilib yuborish (iOS'dagi 📎 → «Dumaloq video»).
 * Video o'rtasidan kvadrat qilib kesiladi (Telegram konvertorining cropState'i bilan). Faqat 1 daqiqagacha bo'lgan
 * video qabul qilinadi — uzunrog'i qisqartirilmaydi, rad etiladi (user 2026-11-21).
 */
public class AlfaRoundVideoFromGallery {

    public static final int REQUEST_CODE = 3911;
    /** Dumaloq video tomoni (Telegram kamerasi 360 yozadi; 384 — yaqin, 16 ga karrali). */
    private static final int SIDE = 384;
    private static final long MAX_MS = 60_000L;
    private static final int BITRATE = 1_000_000;

    public static void pick(ChatActivity fragment) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("video/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            fragment.startActivityForResult(Intent.createChooser(intent, AlfaCyrillic.ui("Videoni tanlang")), REQUEST_CODE);
        } catch (Throwable e) {
            FileLog.e(e);
            BulletinFactory.of(fragment).createErrorBulletin(AlfaCyrillic.ui("Galereyani ochib bo'lmadi")).show();
        }
    }

    public static void onResult(ChatActivity fragment, Intent data) {
        if (fragment == null || data == null || data.getData() == null || fragment.getParentActivity() == null) {
            return;
        }
        final Uri uri = data.getData();
        final AlertDialog progress = new AlertDialog(fragment.getParentActivity(), AlertDialog.ALERT_TYPE_SPINNER);
        progress.setCanCancel(false);
        progress.showDelayed(300);
        Utilities.globalQueue.postRunnable(() -> {
            String path = null;
            VideoEditedInfo info = null;
            boolean tooLong = false;
            try {
                // uzun videoni butunlay nusxalab o'tirmaslik uchun davomiylik avval tekshiriladi
                if (durationFromUri(uri) > MAX_MS + 1000) {
                    throw new TooLongException();
                }
                // 1 GB dan katta fayl nusxalanmaydi (xotira to'lib qolmasin)
                path = MediaController.copyFileToCache(uri, "mp4", 1024L * 1024 * 1024);
                if (path != null) {
                    info = build(path);
                }
            } catch (TooLongException e) {
                tooLong = true;
            } catch (Throwable e) {
                FileLog.e(e);
            }
            if (path != null && (tooLong || info == null)) {
                // yaroqsiz nusxa keshda qolib, joy egallamasin
                try {
                    new java.io.File(path).delete();
                } catch (Throwable ignore) {
                }
                path = null;
            }
            final String finalPath = path;
            final VideoEditedInfo finalInfo = info;
            final boolean finalTooLong = tooLong;
            AndroidUtilities.runOnUIThread(() -> {
                try {
                    progress.dismiss();
                } catch (Throwable ignore) {
                }
                if (finalTooLong) {
                    BulletinFactory.of(fragment).createErrorBulletin(AlfaCyrillic.ui("Video 1 daqiqadan uzun. Dumaloq video faqat 1 daqiqagacha bo'lgan videodan qilinadi.")).show();
                    return;
                }
                if (finalPath == null || finalInfo == null) {
                    BulletinFactory.of(fragment).createErrorBulletin(AlfaCyrillic.ui("Bu videoni dumaloq qilib bo'lmadi")).show();
                    return;
                }
                fragment.alfaSendRoundVideo(finalPath, finalInfo);
            });
        });
    }

    /** Videoning davomiyligi (ms) nusxalamasdan; aniqlab bo'lmasa 0. */
    private static long durationFromUri(Uri uri) {
        android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
        try {
            r.setDataSource(org.telegram.messenger.ApplicationLoader.applicationContext, uri);
            String d = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            return d == null ? 0 : Long.parseLong(d);
        } catch (Throwable e) {
            return 0;
        } finally {
            try {
                r.release();
            } catch (Throwable ignore) {
            }
        }
    }

    /** Kvadrat kesish: kadr «xom» (aylantirilmagan) holatda qayta ishlanadi, aylantirish belgisi faylda qoladi. */
    private static class TooLongException extends Exception {
    }

    private static VideoEditedInfo build(String path) throws TooLongException {
        int[] params = new int[org.telegram.ui.Components.voip.AnimatedFileInfo.PARAM_NUM_COUNT];
        org.telegram.ui.Components.AnimatedFileNative.getVideoInfo(path, params, 0);
        if (params[org.telegram.ui.Components.voip.AnimatedFileInfo.PARAM_NUM_SUPPORTED_VIDEO_CODEC] == 0) {
            return null;
        }
        final int width = params[org.telegram.ui.Components.voip.AnimatedFileInfo.PARAM_NUM_WIDTH];
        final int height = params[org.telegram.ui.Components.voip.AnimatedFileInfo.PARAM_NUM_HEIGHT];
        final float durationMs = params[org.telegram.ui.Components.voip.AnimatedFileInfo.PARAM_NUM_DURATION];
        if (width <= 0 || height <= 0 || durationMs <= 0) {
            return null;
        }
        if (durationMs > MAX_MS + 500) {
            throw new TooLongException();
        }
        final long duration = (long) Math.min(durationMs, MAX_MS);
        final int framerate = params[org.telegram.ui.Components.voip.AnimatedFileInfo.PARAM_NUM_FRAMERATE];

        VideoEditedInfo info = new VideoEditedInfo();
        info.roundVideo = true;
        info.originalPath = path;
        info.originalWidth = width;
        info.originalHeight = height;
        info.rotationValue = params[org.telegram.ui.Components.voip.AnimatedFileInfo.PARAM_NUM_ROTATION];
        info.resultWidth = SIDE;
        info.resultHeight = SIDE;
        info.framerate = framerate > 0 ? Math.min(framerate, 30) : 30;
        info.bitrate = BITRATE;
        info.startTime = -1;
        // konvertor vaqtni mikrosekundda oladi
        info.endTime = -1;
        info.estimatedDuration = duration;
        info.originalDuration = (long) (durationMs * 1000);
        info.estimatedSize = Math.max(1, (long) (duration / 1000f * (BITRATE + 64_000) / 8f));

        // o'rtadan kvadrat: qisqa tomon to'liq, uzun tomon o'rtasidan shu uzunlikda.
        // Dekoder kadrni aylantirish belgisiga ko'ra burib beradi, shuning uchun nisbatlar KO'RINADIGAN o'lchamda
        // hisoblanadi (tik videoda xom 1920x1080 + 90° = ko'rinishda 1080x1920). Avval xom o'lcham olingani uchun
        // tik videolar eniga cho'zilib ketardi.
        final boolean rotated = info.rotationValue == 90 || info.rotationValue == 270;
        final int dispW = rotated ? height : width;
        final int dispH = rotated ? width : height;
        final int side = Math.min(dispW, dispH);
        MediaController.CropState crop = new MediaController.CropState();
        crop.cropPx = 0;
        crop.cropPy = 0;
        crop.cropScale = 1f;
        crop.cropRotate = 0;
        crop.cropPw = side / (float) dispW;
        crop.cropPh = side / (float) dispH;
        crop.transformWidth = SIDE;
        crop.transformHeight = SIDE;
        crop.transformRotation = 0;
        crop.mirrored = false;
        info.cropState = crop;
        return info;
    }
}
