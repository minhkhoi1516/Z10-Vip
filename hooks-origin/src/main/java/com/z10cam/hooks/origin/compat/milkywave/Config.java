package com.z10cam.hooks.origin.compat.milkywave;

/**
 * Exact 1:1 port of MilkyWave Config (dev.milkywave.Config).
 */
final class Config {
    static final int COLOR_ALBUM = 0;
    static final int COLOR_SYSTEM = 1;
    static final int COLOR_CUSTOM = 2;
    static final int STYLE_BARS = 0;
    static final int STYLE_WAVE = 1;
    static final int[] SWATCHES = {
        -10006364, -16752220, -16749974, -12621769,
        -8562944, -7386056, -5036514, -6799263
    };
    boolean enabled = true;
    int style = 0;
    int colorSource = 0;
    int customColor = SWATCHES[0];
    int heightPct = 30;
    int gainPct = 100;
    int alphaPct = 75;
    int bars = 32;

    boolean sameAs(Config o) {
        return o != null
                && this.enabled == o.enabled
                && this.style == o.style
                && this.colorSource == o.colorSource
                && this.customColor == o.customColor
                && this.heightPct == o.heightPct
                && this.gainPct == o.gainPct
                && this.alphaPct == o.alphaPct
                && this.bars == o.bars;
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
