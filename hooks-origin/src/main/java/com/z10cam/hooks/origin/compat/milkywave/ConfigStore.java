package com.z10cam.hooks.origin.compat.milkywave;

import android.content.Context;
import com.z10cam.core.model.OriginSystemConfig;
import com.z10cam.hooks.origin.OriginConfigHolder;

/**
 * Live config store for exact 1:1 MilkyWave port backed by Z10 Vip's OriginConfigHolder.
 * Returns the SAME Config instance reference while unchanged so WaveView's `c != this.cfg`
 * fast identity check behaves 100% identically to original MilkyWave.
 */
final class ConfigStore {
    private static volatile Config cached = new Config();

    private ConfigStore() {
    }

    static void ensure(Context context) {
        get();
    }

    static Config get() {
        OriginSystemConfig src = OriginConfigHolder.current();
        Config next = new Config();
        next.enabled = src.getMilkyWaveEnabled();
        next.style = Config.clamp(src.getMilkyWaveStyle(), 0, 1);
        next.colorSource = Config.clamp(src.getMilkyWaveColorSource(), 0, 2);
        next.customColor = ((int) (src.getMilkyWaveCustomColorArgb() & 0xFFFFFFL)) | 0xFF000000;
        next.heightPct = Config.clamp(src.getMilkyWaveHeightPct(), 10, 60);
        next.gainPct = Config.clamp(src.getMilkyWaveGainPct(), 30, 300);
        next.alphaPct = Config.clamp(src.getMilkyWaveAlphaPct(), 0, 100);
        next.bars = Config.clamp(src.getMilkyWaveBars(), 8, 64);

        Config cur = cached;
        if (cur.sameAs(next)) {
            return cur;
        }
        cached = next;
        return next;
    }
}
