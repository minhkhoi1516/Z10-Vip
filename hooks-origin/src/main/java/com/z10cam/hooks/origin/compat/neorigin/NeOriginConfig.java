package com.z10cam.hooks.origin.compat.neorigin;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import com.z10cam.core.model.OriginSystemConfig;
import com.z10cam.core.model.Z10CamConstants;
import com.z10cam.hooks.origin.OriginConfigHolder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Exact NeOrigin config constants and live in-RAM bridge backed by Z10 Vip's OriginConfigHolder.
 */
public final class NeOriginConfig {
    public static final String[] DEFAULT_PLAYERS = {
        "com.spotify.music", "com.spotify.lite", "com.apple.android.music", "ru.yandex.music",
        "com.soundcloud.android", "com.google.android.apps.youtube.music",
        "app.revanced.android.apps.youtube.music", "com.vanced.android.apps.youtube.music",
        "com.google.android.youtube", "app.revanced.android.youtube", "app.rvx.android.youtube",
        "app.morphe.android.youtube", "app.morphe.youtube", "com.vanced.android.youtube",
        "it.vfsfitvnm.vimusic", "com.zionhuang.music", "com.swn.sberzvuk",
        "com.vkontakte.android", "com.vk.vkclient", "com.maxmpz.audioplayer", "com.aimp.player",
        "deezer.android.app", "com.tidal.mobile", "com.amazon.mp3", "org.videolan.vlc",
        "com.stellio.music", "com.foobar2000.foobar2000", "in.krosbits.musicolet",
        "com.jetappfactory.jetaudio", "com.jetappfactory.jetaudioplus", "com.audiomack",
        "com.neutroncode.mp", "com.anghami", "com.pandora.android", "radiotime.player",
        "com.qobuz.music"
    };

    private static volatile OriginSystemConfig lastSource = null;
    private static volatile Bundle lastBundle = null;

    private NeOriginConfig() {
    }

    public static Set<String> getDefaultPlayersSet() {
        return new LinkedHashSet<>(Arrays.asList(DEFAULT_PLAYERS));
    }

    public static Uri islandBgUri() {
        String name = OriginConfigHolder.current().getIslandExpandedWallpaperFile();
        if (name == null || name.isEmpty()) {
            return null;
        }
        return Uri.parse("content://" + Z10CamConstants.BACKDROP_AUTHORITY + "/" + name);
    }

    public static Uri aboutBannerUri() {
        OriginSystemConfig cfg = OriginConfigHolder.current();
        if (!cfg.getAboutBannerEnabled()) {
            return null;
        }
        String name = cfg.getAboutBannerImageFile();
        if (name == null || name.isEmpty()) {
            return null;
        }
        return Uri.parse("content://" + Z10CamConstants.BACKDROP_AUTHORITY + "/" + name);
    }

    public static Bundle getConfig(Context ignored) {
        OriginSystemConfig cfg = OriginConfigHolder.current();
        if (cfg == lastSource && lastBundle != null) {
            return lastBundle;
        }
        boolean master = cfg.getMasterEnabled();
        Bundle b = new Bundle();
        b.putBoolean("island_enabled", master);
        b.putInt("island_capsule_skin", cfg.getIslandCapsuleSkin());
        b.putInt("island_glass_alpha", cfg.getIslandGlassAlpha());
        b.putBoolean("island_glass_blur", cfg.getIslandGlassBlurEnabled());
        b.putInt("island_ring_style", cfg.getIslandRingStyle());
        b.putInt("island_ring_thickness", cfg.getIslandRingThickness());
        b.putInt("island_edge_glow_style", cfg.getIslandEdgeGlowStyle());
        b.putInt("island_edge_glow_width", cfg.getIslandEdgeGlowWidth());
        b.putBoolean("island_edge_glow_expanded", cfg.getIslandEdgeGlowExpanded());
        b.putInt("island_spot_glow_style", cfg.getIslandSpotGlowStyle());
        b.putInt("island_spot_glow_size", cfg.getIslandSpotGlowSize());
        b.putInt("island_spot_glow_speed", cfg.getIslandSpotGlowSpeed());
        b.putInt("island_spot_glow_alpha", cfg.getIslandSpotGlowAlpha());
        b.putBoolean("island_spot_glow_only_music", cfg.getIslandSpotGlowOnlyMusic());
        b.putBoolean("island_spot_glow_expanded", cfg.getIslandSpotGlowExpanded());
        b.putBoolean("island_expanded_bg_enabled", cfg.getIslandExpandedWallpaperFile() != null && !cfg.getIslandExpandedWallpaperFile().isEmpty());
        b.putInt("island_expanded_bg_alpha", cfg.getIslandExpandedBgAlpha());
        b.putBoolean("island_downloads_enabled", cfg.getIslandDownloadProgress());
        b.putBoolean("island_download_all", cfg.getIslandDownloadAllApps());
        if (!cfg.getIslandDownloadWhitelist().isEmpty()) {
            b.putStringArrayList("island_download_packages", new ArrayList<>(cfg.getIslandDownloadWhitelist()));
        }
        if (!cfg.getIslandDownloadBlacklist().isEmpty()) {
            b.putString("island_download_blacklist", String.join(",", cfg.getIslandDownloadBlacklist()));
        }
        b.putBoolean("island_download_percent_outside", cfg.getIslandDownloadPercentOutside());
        b.putBoolean("island_download_speed_pill", cfg.getIslandDownloadSpeedPill());
        b.putBoolean("island_download_exit_anim", cfg.getIslandDownloadExitAnim());
        b.putBoolean("island_timers_enabled", cfg.getIslandSuperXNoti());
        b.putBoolean("island_calls_enabled", cfg.getIslandSuperXNoti());
        b.putBoolean("island_taxi_enabled", cfg.getIslandSuperXNoti());
        b.putBoolean("island_sms_otp_enabled", cfg.getIslandSuperXNoti());
        if (!cfg.getIslandSuperXWhitelist().isEmpty()) {
            b.putStringArrayList("island_superx_packages", new ArrayList<>(cfg.getIslandSuperXWhitelist()));
        }
        if (!cfg.getIslandSuperXBlacklist().isEmpty()) {
            b.putStringArrayList("island_superx_blacklist", new ArrayList<>(cfg.getIslandSuperXBlacklist()));
        }
        b.putBoolean("island_flashlight_enabled", cfg.getIslandSystemEvents());
        b.putBoolean("island_charging_enabled", cfg.getIslandSystemEvents());
        b.putBoolean("island_bluetooth_enabled", cfg.getIslandSystemEvents());
        b.putBoolean("island_privacy_enabled", cfg.getIslandSystemEvents());
        b.putBoolean("island_lsposed_enabled", cfg.getIslandSystemEvents());
        b.putBoolean("island_allow_all", cfg.getIslandMusicAllApps());
        if (!cfg.getIslandMusicWhitelist().isEmpty()) {
            b.putStringArrayList("island_enabled_packages", new ArrayList<>(cfg.getIslandMusicWhitelist()));
        }
        if (!cfg.getIslandMusicBlacklist().isEmpty()) {
            b.putString("island_music_blacklist", String.join(",", cfg.getIslandMusicBlacklist()));
        }
        b.putBoolean("island_allow_lockscreen", cfg.getIslandAllowLockscreenMusic());
        b.putBoolean("island_cover_flip_animation", cfg.getIslandMusicCoverFlip3d());
        b.putBoolean("aod_music_cover", master && cfg.getIslandAodAlbumArt());

        // System & CTS controls are independent from Origin Island's master toggle
        int pmMode = cfg.getPowerMenuSoftRebootMode();
        b.putBoolean("power_menu_enabled", cfg.getPowerMenuSoftRebootEnabled());
        b.putBoolean("power_slider_enabled", pmMode != 2);
        b.putBoolean("power_slider_below_reboot", pmMode == 1);
        b.putBoolean("power_long_press_enabled", pmMode == 2 || cfg.getPowerMenuSoftRebootEnabled());
        b.putString("power_slider_text", "Soft Reboot");
        b.putBoolean("power_spacing_enabled", true);
        b.putBoolean("power_tint_enabled", true);

        b.putBoolean("about_phone_enabled", cfg.getAboutBannerEnabled() || cfg.getAboutSpecSpoofEnabled());

        b.putBoolean("google_search_enabled", cfg.getCircleToSearchEnabled() || cfg.getGoogleLiveTranslateUnlock());
        b.putBoolean("google_cts_enabled", cfg.getCircleToSearchEnabled());
        b.putBoolean("google_cts_gesture_hold", cfg.getCircleToSearchGestureHold());
        b.putBoolean("google_cts_home_hold", cfg.getCircleToSearchHomeHold());
        b.putBoolean("google_live_translate_enabled", cfg.getGoogleLiveTranslateUnlock());
        // Power button 0.5s -> Gemini intentionally disabled so BlueAI + CTS work side-by-side.
        b.putBoolean("google_power_assistant", false);

        lastSource = cfg;
        lastBundle = b;
        return b;
    }
}
