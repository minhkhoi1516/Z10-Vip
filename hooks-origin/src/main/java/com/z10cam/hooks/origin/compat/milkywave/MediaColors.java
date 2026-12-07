package com.z10cam.hooks.origin.compat.milkywave;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import java.util.List;

/**
 * Exact 1:1 port of MilkyWave MediaColors (dev.milkywave.MediaColors).
 */
final class MediaColors {
    private static boolean haveSeedForTrack;
    private static String lastKey;
    private static int misses;
    private static volatile int seed;

    private MediaColors() {
    }

    static int seed() {
        return seed;
    }

    static void refresh(Context ctx) {
        MediaMetadata md;
        int s;
        try {
            MediaSessionManager msm = (MediaSessionManager) ctx.getSystemService("media_session");
            if (msm == null) {
                return;
            }
            List<MediaController> sessions = msm.getActiveSessions(null);
            MediaController playing = null;
            for (MediaController c : sessions) {
                PlaybackState st = c.getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING) {
                    playing = c;
                    break;
                }
            }
            if (playing == null || (md = playing.getMetadata()) == null) {
                return;
            }
            String key = playing.getPackageName() + "|"
                    + md.getString("android.media.metadata.MEDIA_ID") + "|"
                    + md.getString("android.media.metadata.TITLE") + "|"
                    + md.getString("android.media.metadata.ALBUM");
            boolean sameTrack = key.equals(lastKey);
            if (!sameTrack || (!haveSeedForTrack && misses < 4)) {
                if (!sameTrack) {
                    lastKey = key;
                    misses = 0;
                    haveSeedForTrack = false;
                }
                Bitmap art = findArt(ctx, md);
                if (art == null || (s = dominant(art)) == 0) {
                    misses++;
                    if (misses >= 2) {
                        seed = 0;
                    }
                    return;
                }
                seed = s;
                haveSeedForTrack = true;
            }
        } catch (Throwable th) {
        }
    }

    private static Bitmap findArt(Context ctx, MediaMetadata md) {
        Bitmap bmp = md.getBitmap("android.media.metadata.ALBUM_ART");
        if (bmp == null) {
            bmp = md.getBitmap("android.media.metadata.ART");
        }
        if (bmp == null) {
            bmp = md.getBitmap("android.media.metadata.DISPLAY_ICON");
        }
        if (bmp != null) {
            return bmp;
        }
        String[] uriKeys = {
            "android.media.metadata.ALBUM_ART_URI",
            "android.media.metadata.ART_URI",
            "android.media.metadata.DISPLAY_ICON_URI"
        };
        for (String key : uriKeys) {
            Bitmap bmp2 = loadUri(ctx, md.getString(key));
            if (bmp2 != null) {
                return bmp2;
            }
        }
        return null;
    }

    private static Bitmap loadUri(Context ctx, String uriString) {
        if (uriString == null || uriString.isEmpty()) {
            return null;
        }
        try {
            Uri uri = Uri.parse(uriString);
            String scheme = uri.getScheme();
            if (!"content".equals(scheme) && !"file".equals(scheme) && !"android.resource".equals(scheme)) {
                return null;
            }
            ImageDecoder.Source src = ImageDecoder.createSource(ctx.getContentResolver(), uri);
            return ImageDecoder.decodeBitmap(src, (decoder, info, source) -> {
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                decoder.setTargetSize(64, 64);
            });
        } catch (Throwable th) {
            return null;
        }
    }

    static int dominant(Bitmap src) {
        Bitmap bmp = src;
        if (bmp.getConfig() == Bitmap.Config.HARDWARE && (bmp = bmp.copy(Bitmap.Config.ARGB_8888, false)) == null) {
            return 0;
        }
        Bitmap small = Bitmap.createScaledBitmap(bmp, 32, 32, true);
        int[] px = new int[1024];
        small.getPixels(px, 0, 32, 0, 0, 32, 32);
        double[] wsum = new double[12];
        double[] rs = new double[12];
        double[] gs = new double[12];
        double[] bs = new double[12];
        double ar = 0.0d;
        double ag = 0.0d;
        double ab = 0.0d;
        int counted = 0;
        float[] hsv = new float[3];
        for (int p : px) {
            if (Color.alpha(p) >= 200) {
                counted++;
                ar += Color.red(p);
                ag += Color.green(p);
                ab += Color.blue(p);
                Color.colorToHSV(p, hsv);
                if (hsv[1] >= 0.18f && hsv[2] >= 0.18f) {
                    double w = hsv[1] * (hsv[2] + 0.4d);
                    int sector = ((int) (hsv[0] / 30.0f)) % 12;
                    wsum[sector] += w;
                    rs[sector] += Color.red(p) * w;
                    gs[sector] += Color.green(p) * w;
                    bs[sector] += Color.blue(p) * w;
                }
            }
        }
        if (counted == 0) {
            return 0;
        }
        int best = 0;
        for (int i = 1; i < 12; i++) {
            if (wsum[i] > wsum[best]) {
                best = i;
            }
        }
        if (wsum[best] < counted * 0.03d) {
            return Color.rgb((int) (ar / counted), (int) (ag / counted), (int) (ab / counted));
        }
        return Color.rgb((int) (rs[best] / wsum[best]), (int) (gs[best] / wsum[best]), (int) (bs[best] / wsum[best]));
    }
}
