package com.z10cam.hooks.origin.rom

import android.util.Log
import com.z10cam.hooks.origin.OriginConfigHolder
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Unlocks PD2453's hardware iQOO Q1 Display IC (`iQOO0301` / `nt72325`) Video Display Enhancement
 * (Video MEMC frame interpolation + Video AI Super Resolution `AISR` + Video `SDR2HDR`) beyond
 * the 4 hardcoded Chinese apps in `/system/etc/vivo_displayic_policy.xml`
 * (`qqlive`, `qiyi`, `youku`, `tv.danmaku.bili`) to global & Vietnam video/streaming/player apps.
 *
 * Safety & Hardware Integrity:
 * - Preserves stock 41°C hardware thermal safety cutoff (`mTemperature >= 41`) untouched.
 * - Never overwrites existing XML entries (such as `com.android.camera` / `control_by_app == 1`).
 * - Respects user per-app off lists (`mMemcAppSwitchOffList`, `mAisrAppSwitchOffList`, `mSdr2hdrAppSwitchOffList`)
 *   so disabling any individual app in OriginOS Display Settings continues to work.
 * - Never interferes with GameCube Q1 MEMC (`gameMemcFps != 0` / `isInGameMode()`).
 */
object Q1VideoEnhanceUnlockHook {

    private val installed = AtomicBoolean(false)

    private val VIDEO_ENHANCE_PACKAGES: Set<String> = linkedSetOf(
        // YouTube & community clients
        "com.google.android.youtube",
        "app.revanced.android.youtube",
        "app.rvx.android.youtube",
        "com.vanced.android.youtube",
        "org.schabi.newpipe",
        "org.polymorphicshade.tubular",
        "com.google.android.apps.youtube.music",
        // Global streaming & anime
        "com.netflix.mediaclient",
        "com.disney.disneyplus",
        "com.amazon.avod.thirdpartyclient",
        "com.crunchyroll.crunchyroid",
        "com.hbo.hbonow",
        "com.wbd.stream",
        "tv.twitch.android.app",
        "com.bstar.intl",
        "com.bilibili.app.in",
        "com.iq.i18n",
        "com.tencent.qqlivei18n",
        "com.youku.international",
        "com.viu.phone",
        "com.apple.atve.androidtv.appletv",
        // Vietnam streaming & TV
        "com.fplay.activity",
        "com.vieon.app",
        "com.viettel.tv360",
        "com.vtv.vtvgo",
        "vn.vtv.vtvgo",
        "com.galaxy.play",
        "com.vng.zingtv",
        "com.kplus.android",
        // Local & network media players
        "org.videolan.vlc",
        "com.mxtech.videoplayer.ad",
        "com.mxtech.videoplayer.pro",
        "is.xyz.mpv",
        "org.courville.nova",
        "com.plexapp.android",
        "org.jellyfin.mobile",
        "com.mb.android",
        "org.xbmc.kodi",
        "com.video.player.videoplayer",
        "com.bsplayer.bspandroid.free",
        "com.vivo.video",
        "com.vivo.gallery",
        // Short-form video & social media
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.ss.android.ugc.aweme",
        "com.facebook.katana",
        "com.instagram.android",
        "com.twitter.android",
        "com.reddit.frontpage",
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "tw.nekomimi.nekogram",
        "nekox.messenger",
        "org.thunderdog.challegram",
        // Browsers (fullscreen web video)
        "com.android.chrome",
        "com.brave.browser",
        "com.microsoft.emmx",
        "org.mozilla.firefox",
        "com.kiwibrowser.browser",
        "com.opera.browser",
        "com.sec.android.app.sbrowser",
        "com.vivo.browser",
        "com.quark.browser",
        "com.UCMobile.intl",
    )

    fun hookSystemServer(module: XposedModule, classLoader: ClassLoader) {
        if (!installed.compareAndSet(false, true)) return

        var hookedCount = 0

        // 1. DisplayEnhanceNovaWhiteList.loadXmlResource(String) — populate global video app whitelist & Settings list
        runCatching {
            val wlCls = Class.forName(
                "com.android.server.display.color.displayenhance.DisplayEnhanceNovaWhiteList",
                false,
                classLoader,
            )
            val fLock = findField(wlCls, "mSupportPkgLock")
            val fPkgMap = findField(wlCls, "mPackageWhiteListMap")
            val fMemcList = findField(wlCls, "mSupportMemcPkgList")
            val fAisrList = findField(wlCls, "mSupportAisrPkgList")
            val fSdrList = findField(wlCls, "mSupportSdr2hdrPkgList")
            val fMemcSwitch = findField(wlCls, "mMemcAppSwitch")
            val fAisrSwitch = findField(wlCls, "mAisrAppSwitch")
            val fSdrSwitch = findField(wlCls, "mSdr2hdrAppSwitch")
            val fMemcOff = findField(wlCls, "mMemcAppSwitchOffList")
            val fAisrOff = findField(wlCls, "mAisrAppSwitchOffList")
            val fSdrOff = findField(wlCls, "mSdr2hdrAppSwitchOffList")
            val mPutSupportList = runCatching {
                wlCls.getDeclaredMethod("putAppSupportList", List::class.java, String::class.java)
                    .apply { isAccessible = true }
            }.getOrNull()

            wlCls.declaredMethods
                .filter { it.name == "loadXmlResource" && it.parameterCount == 1 }
                .forEach { m ->
                    m.isAccessible = true
                    module.hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept { chain ->
                            val res = chain.proceed()
                            val cfg = OriginConfigHolder.current()
                            if (cfg.q1VideoEnhanceAllApps) {
                                val self = chain.thisObject
                                if (self != null) {
                                    runCatching {
                                        val lock = fLock?.get(self) ?: self
                                        synchronized(lock) {
                                            injectVideoAppsIntoWhiteList(
                                                self = self,
                                                fPkgMap = fPkgMap,
                                                fMemcList = fMemcList,
                                                fAisrList = fAisrList,
                                                fSdrList = fSdrList,
                                                fMemcSwitch = fMemcSwitch,
                                                fAisrSwitch = fAisrSwitch,
                                                fSdrSwitch = fSdrSwitch,
                                                fMemcOff = fMemcOff,
                                                fAisrOff = fAisrOff,
                                                fSdrOff = fSdrOff,
                                                mPutSupportList = mPutSupportList,
                                            )
                                        }
                                    }
                                }
                            }
                            res
                        }
                    hookedCount++
                }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[Q1VideoEnhance] DisplayEnhanceNovaWhiteList hook failed: ${t.message}")
        }

        // 2. NovaUsecaseControllerV3 — ensure runtime recognition for global video apps while keeping thermal/game guards
        runCatching {
            val novaCls = Class.forName(
                "com.android.server.display.color.displayenhance.NovaUsecaseControllerV3",
                false,
                classLoader,
            )
            val fEnableIc = findField(novaCls, "ENABLE_IC")
            val fWl = findField(novaCls, "mDisplayEnhanceNovaWhiteList")
            val mIsLandscape = runCatching {
                novaCls.getDeclaredMethod("isLandscape").apply { isAccessible = true }
            }.getOrNull()

            var wlMemcSwitchField: Field? = null
            var wlAisrSwitchField: Field? = null
            var wlMemcOffField: Field? = null
            var wlAisrOffField: Field? = null
            runCatching {
                val wlCls = Class.forName(
                    "com.android.server.display.color.displayenhance.DisplayEnhanceNovaWhiteList",
                    false,
                    classLoader,
                )
                wlMemcSwitchField = findField(wlCls, "mMemcAppSwitch")
                wlAisrSwitchField = findField(wlCls, "mAisrAppSwitch")
                wlMemcOffField = findField(wlCls, "mMemcAppSwitchOffList")
                wlAisrOffField = findField(wlCls, "mAisrAppSwitchOffList")
            }

            novaCls.declaredMethods.forEach { m ->
                when (m.name) {
                    "checkPackageEnable" -> {
                        if (m.parameterCount == 1 && m.returnType == Boolean::class.javaPrimitiveType) {
                            m.isAccessible = true
                            module.hook(m)
                                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                                .intercept { chain ->
                                    val cfg = OriginConfigHolder.current()
                                    if (cfg.q1VideoEnhanceAllApps) {
                                        val pkg = chain.getArg(0) as? String
                                        val self = chain.thisObject
                                        if (pkg != null && pkg in VIDEO_ENHANCE_PACKAGES && self != null) {
                                            val icEnabled = runCatching { (fEnableIc?.get(self) as? Boolean) ?: true }
                                                .getOrDefault(true)
                                            if (icEnabled) return@intercept true
                                        }
                                    }
                                    chain.proceed()
                                }
                            hookedCount++
                        }
                    }

                    "isVideoLanscape" -> {
                        if (m.parameterCount == 1 && m.returnType == Boolean::class.javaPrimitiveType && mIsLandscape != null) {
                            m.isAccessible = true
                            module.hook(m)
                                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                                .intercept { chain ->
                                    val cfg = OriginConfigHolder.current()
                                    if (cfg.q1VideoEnhanceAllApps) {
                                        val pkg = chain.getArg(0) as? String
                                        val self = chain.thisObject
                                        if (pkg != null && pkg in VIDEO_ENHANCE_PACKAGES && self != null) {
                                            val landscape = runCatching { (mIsLandscape.invoke(self) as? Boolean) ?: false }
                                                .getOrDefault(false)
                                            return@intercept landscape
                                        }
                                    }
                                    chain.proceed()
                                }
                            hookedCount++
                        }
                    }

                    "updateUsecaseBuilder" -> {
                        if (m.parameterCount == 1) {
                            m.isAccessible = true
                            module.hook(m)
                                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                                .intercept { chain ->
                                    val cfg = OriginConfigHolder.current()
                                    if (cfg.q1VideoEnhanceAllApps) {
                                        val pkg = chain.getArg(0) as? String
                                        val self = chain.thisObject
                                        if (pkg != null && pkg in VIDEO_ENHANCE_PACKAGES && self != null) {
                                            runCatching {
                                                val wl = fWl?.get(self)
                                                if (wl != null) {
                                                    ensureSwitchEntry(wl, pkg, wlMemcSwitchField, wlMemcOffField)
                                                    ensureSwitchEntry(wl, pkg, wlAisrSwitchField, wlAisrOffField)
                                                }
                                            }
                                        }
                                    }
                                    chain.proceed()
                                }
                            hookedCount++
                        }
                    }
                }
            }
        }.onFailure { t ->
            module.log(Log.WARN, OriginLiveConfig.TAG, "[Q1VideoEnhance] NovaUsecaseControllerV3 hook failed: ${t.message}")
        }

        module.log(Log.INFO, OriginLiveConfig.TAG, "[Q1VideoEnhance] Installed $hookedCount hooks in system_server")
    }

    @Suppress("UNCHECKED_CAST")
    private fun injectVideoAppsIntoWhiteList(
        self: Any,
        fPkgMap: Field?,
        fMemcList: Field?,
        fAisrList: Field?,
        fSdrList: Field?,
        fMemcSwitch: Field?,
        fAisrSwitch: Field?,
        fSdrSwitch: Field?,
        fMemcOff: Field?,
        fAisrOff: Field?,
        fSdrOff: Field?,
        mPutSupportList: Method?,
    ) {
        val pkgMap = fPkgMap?.get(self) as? MutableMap<String, Any> ?: return
        val memcList = fMemcList?.get(self) as? MutableList<String>
        val aisrList = fAisrList?.get(self) as? MutableList<String>
        val sdrList = fSdrList?.get(self) as? MutableList<String>
        val memcSwitch = fMemcSwitch?.get(self) as? MutableMap<String, Int>
        val aisrSwitch = fAisrSwitch?.get(self) as? MutableMap<String, Int>
        val sdrSwitch = fSdrSwitch?.get(self) as? MutableMap<String, Int>
        val memcOff = (fMemcOff?.get(self) as? Collection<*>)?.toSet().orEmpty()
        val aisrOff = (fAisrOff?.get(self) as? Collection<*>)?.toSet().orEmpty()
        val sdrOff = (fSdrOff?.get(self) as? Collection<*>)?.toSet().orEmpty()

        for (pkg in VIDEO_ENHANCE_PACKAGES) {
            if (!pkgMap.containsKey(pkg)) {
                pkgMap[pkg] = HashMap<String, Any>()
            }
            if (memcList != null && !memcList.contains(pkg)) {
                memcList.add(pkg)
            }
            if (memcSwitch != null && !memcSwitch.containsKey(pkg)) {
                memcSwitch[pkg] = if (pkg in memcOff) 0 else 1
            }
            if (aisrList != null && !aisrList.contains(pkg)) {
                aisrList.add(pkg)
            }
            if (aisrSwitch != null && !aisrSwitch.containsKey(pkg)) {
                aisrSwitch[pkg] = if (pkg in aisrOff) 0 else 1
            }
            if (sdrList != null && !sdrList.contains(pkg)) {
                sdrList.add(pkg)
            }
            if (sdrSwitch != null && !sdrSwitch.containsKey(pkg)) {
                sdrSwitch[pkg] = if (pkg in sdrOff) 0 else 1
            }
        }

        if (memcList != null && mPutSupportList != null) {
            runCatching { mPutSupportList.invoke(self, memcList, "memc_apps_support_list") }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun ensureSwitchEntry(wl: Any, pkg: String, switchField: Field?, offField: Field?) {
        val switchMap = switchField?.get(wl) as? MutableMap<String, Int> ?: return
        if (!switchMap.containsKey(pkg)) {
            val offList = offField?.get(wl) as? Collection<*>
            val isOff = offList != null && offList.contains(pkg)
            switchMap[pkg] = if (isOff) 0 else 1
        }
    }

    private fun findField(cls: Class<*>, name: String): Field? = runCatching {
        cls.getDeclaredField(name).apply { isAccessible = true }
    }.getOrNull()
}
