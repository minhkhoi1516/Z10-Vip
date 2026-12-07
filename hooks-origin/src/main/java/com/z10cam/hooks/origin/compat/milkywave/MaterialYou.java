package com.z10cam.hooks.origin.compat.milkywave;

import android.content.Context;
import android.graphics.Color;

/**
 * Exact 1:1 port of MilkyWave MaterialYou (dev.milkywave.MaterialYou).
 */
final class MaterialYou {
    private MaterialYou() {
    }

    static final class Scheme {
        int onPrimary;
        int onPrimaryContainer;
        int onSecondaryContainer;
        int onSurface;
        int onSurfaceVariant;
        int outline;
        int primary;
        int primaryContainer;
        int secondary;
        int secondaryContainer;
        int surface;
        int surfaceContainer;
        int tertiary;

        Scheme() {
        }
    }

    public static boolean isNight(Context c) {
        int mode = c.getResources().getConfiguration().uiMode & 48;
        return mode == 32;
    }

    public static int averageColor(int[] pixels) {
        double r = 0.0d;
        double g = 0.0d;
        double b = 0.0d;
        double weight = 0.0d;
        for (int px : pixels) {
            int a = Color.alpha(px);
            if (a != 0) {
                double w = a / 255.0d;
                r += decode(Color.red(px)) * w;
                g += decode(Color.green(px)) * w;
                b += decode(Color.blue(px)) * w;
                weight += w;
            }
        }
        if (weight == 0.0d) {
            return 0;
        }
        return Color.rgb(encode(r / weight), encode(g / weight), encode(b / weight));
    }

    static int clampLightness(int color, double minL, double maxL) {
        double[] lch = toOklch(color);
        double l = Math.max(minL, Math.min(maxL, lch[0]));
        if (l == lch[0]) {
            return color | (-16777216);
        }
        double c = lch[1];
        if (!inGamut(l, c, lch[2])) {
            double lo = 0.0d;
            double hi = c;
            for (int i = 0; i < 20; i++) {
                double mid = (lo + hi) / 2.0d;
                if (inGamut(l, mid, lch[2])) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            c = lo;
        }
        double[] rgb = linearRgb(l, c, lch[2]);
        return Color.rgb(encode(rgb[0]), encode(rgb[1]), encode(rgb[2]));
    }

    public static int forLockScreen(int color) {
        return clampLightness(color, 0.68d, 0.93d);
    }

    public static Scheme fromSeed(int seed, boolean dark) {
        double[] lch = toOklch(seed);
        double hue = lch[2];
        boolean mono = lch[1] < 0.025d;
        double cPrimary = !mono ? Math.max(0.13d, Math.min(lch[1], 0.19d)) : 0.02d;
        double cSecondary = mono ? 0.012d : 0.043d;
        double cTertiary = mono ? 0.02d : 0.065d;
        double cNeutral = mono ? 0.004d : 0.011d;
        double cNeutralV = mono ? 0.008d : 0.022d;
        double hTertiary = hue + 60.0d;
        Scheme s = new Scheme();
        if (dark) {
            s.primary = tone(hue, cPrimary, 80.0d);
            s.onPrimary = tone(hue, cPrimary, 20.0d);
            s.primaryContainer = tone(hue, cPrimary, 30.0d);
            s.onPrimaryContainer = tone(hue, cPrimary, 90.0d);
            s.secondary = tone(hue, cSecondary, 80.0d);
            s.secondaryContainer = tone(hue, cSecondary, 30.0d);
            s.onSecondaryContainer = tone(hue, cSecondary, 90.0d);
            s.tertiary = tone(hTertiary, cTertiary, 80.0d);
            s.surface = tone(hue, cNeutral, 6.0d);
            s.surfaceContainer = tone(hue, cNeutral, 12.0d);
            s.onSurface = tone(hue, cNeutral, 90.0d);
            s.onSurfaceVariant = tone(hue, cNeutralV, 80.0d);
            s.outline = tone(hue, cNeutralV, 60.0d);
        } else {
            s.primary = tone(hue, cPrimary, 40.0d);
            s.onPrimary = -1;
            s.primaryContainer = tone(hue, cPrimary, 90.0d);
            s.onPrimaryContainer = tone(hue, cPrimary, 10.0d);
            s.secondary = tone(hue, cSecondary, 40.0d);
            s.secondaryContainer = tone(hue, cSecondary, 90.0d);
            s.onSecondaryContainer = tone(hue, cSecondary, 10.0d);
            s.tertiary = tone(hTertiary, cTertiary, 40.0d);
            s.surface = tone(hue, cNeutral, 98.0d);
            s.surfaceContainer = tone(hue, cNeutral, 94.0d);
            s.onSurface = tone(hue, cNeutral, 10.0d);
            s.onSurfaceVariant = tone(hue, cNeutralV, 30.0d);
            s.outline = tone(hue, cNeutralV, 50.0d);
        }
        return s;
    }

    public static int lerp(int a, int b, float t) {
        return Color.argb(
            Math.round(Color.alpha(a) + ((Color.alpha(b) - Color.alpha(a)) * t)),
            Math.round(Color.red(a) + ((Color.red(b) - Color.red(a)) * t)),
            Math.round(Color.green(a) + ((Color.green(b) - Color.green(a)) * t)),
            Math.round(Color.blue(a) + ((Color.blue(b) - Color.blue(a)) * t))
        );
    }

    public static int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private static double toneToL(double tone) {
        return tone >= 8.0d ? (16.0d + tone) / 116.0d : Math.cbrt(tone / 903.3d);
    }

    private static int tone(double hue, double chroma, double tone) {
        double c;
        if (tone <= 0.0d) {
            return -16777216;
        }
        if (tone >= 100.0d) {
            return -1;
        }
        double l = toneToL(tone);
        if (inGamut(l, chroma, hue)) {
            c = chroma;
        } else {
            double lo = 0.0d;
            double hi = chroma;
            for (int i = 0; i < 20; i++) {
                double mid = (lo + hi) / 2.0d;
                if (inGamut(l, mid, hue)) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            c = lo;
        }
        double[] rgb = linearRgb(l, c, hue);
        return Color.rgb(encode(rgb[0]), encode(rgb[1]), encode(rgb[2]));
    }

    private static boolean inGamut(double l, double c, double hue) {
        double[] rgb = linearRgb(l, c, hue);
        for (double v : rgb) {
            if (v < -1.0E-4d || v > 1.0001d) {
                return false;
            }
        }
        return true;
    }

    private static double[] linearRgb(double l, double c, double hueDeg) {
        double h = Math.toRadians(hueDeg);
        double a = Math.cos(h) * c;
        double b = Math.sin(h) * c;
        double l_ = l + (0.3963377774d * a) + (0.2158037573d * b);
        double m_ = (l - (0.1055613458d * a)) - (0.0638541728d * b);
        double s_ = (l - (0.0894841775d * a)) - (1.291485548d * b);
        double lc = l_ * l_ * l_;
        double mc = m_ * m_ * m_;
        double sc = s_ * s_ * s_;
        return new double[]{
            ((4.0767416621d * lc) - (3.3077115913d * mc)) + (0.2309699292d * sc),
            (((-1.2684380046d) * lc) + (2.6097574011d * mc)) - (0.3413193965d * sc),
            (((-0.0041960863d) * lc) - (0.7034186147d * mc)) + (1.707614701d * sc)
        };
    }

    static double[] toOklch(int color) {
        double r = decode(Color.red(color));
        double g = decode(Color.green(color));
        double b = decode(Color.blue(color));
        double l = Math.cbrt((0.4122214708d * r) + (0.5363325363d * g) + (0.0514459929d * b));
        double m = Math.cbrt((0.2119034982d * r) + (0.6806995451d * g) + (0.1073969566d * b));
        double s = Math.cbrt((0.0883024619d * r) + (0.2817188376d * g) + (0.6299787005d * b));
        double lightness = ((0.2104542553d * l) + (0.793617785d * m)) - (0.0040720468d * s);
        double a = ((1.9779984951d * l) - (2.428592205d * m)) + (0.4505937099d * s);
        double r2 = ((0.0259040371d * l) + (0.7827717662d * m)) - (0.808675766d * s);
        double hue = Math.toDegrees(Math.atan2(r2, a));
        if (hue < 0.0d) {
            hue += 360.0d;
        }
        return new double[]{lightness, Math.hypot(a, r2), hue};
    }

    private static double decode(int v) {
        double c = v / 255.0d;
        return c <= 0.04045d ? c / 12.92d : Math.pow((0.055d + c) / 1.055d, 2.4d);
    }

    private static int encode(double linear) {
        double v = Math.max(0.0d, Math.min(1.0d, linear));
        double e = v <= 0.0031308d ? 12.92d * v : (Math.pow(v, 0.4166666666666667d) * 1.055d) - 0.055d;
        return (int) Math.round(Math.max(0.0d, Math.min(1.0d, e)) * 255.0d);
    }
}
