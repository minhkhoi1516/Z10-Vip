package com.z10cam.hooks.origin.compat.neorigin;

import android.content.Context;
import android.content.res.Resources;
import android.os.LocaleList;
import java.util.Locale;

/**
 * Exact 1:1 port of NeOrigin CoreLocale.
 */
public class CoreLocale {
    public static final String LANG_EN = "en";
    public static final String LANG_RU = "ru";
    public static final String LANG_VI = "vi";

    public static String getLanguage(Context context) {
        String lang;
        Locale locale = null;
        if (context != null) {
            try {
                Resources res = context.getResources();
                if (res != null && res.getConfiguration() != null) {
                    LocaleList locales = res.getConfiguration().getLocales();
                    if (locales != null && !locales.isEmpty()) {
                        locale = locales.get(0);
                    }
                }
            } catch (Throwable th) {
            }
        }
        if (locale == null) {
            try {
                LocaleList sysLocales = Resources.getSystem().getConfiguration().getLocales();
                if (sysLocales != null && !sysLocales.isEmpty()) {
                    locale = sysLocales.get(0);
                }
            } catch (Throwable th2) {
            }
        }
        if (locale == null) {
            try {
                locale = Locale.getDefault();
            } catch (Throwable th3) {
            }
        }
        if (locale != null && (lang = locale.getLanguage()) != null) {
            String lang2 = lang.toLowerCase(Locale.ROOT);
            if ("vi".equals(lang2)) {
                return "vi";
            }
            if ("ru".equals(lang2) || "be".equals(lang2) || "uk".equals(lang2) || "kk".equals(lang2)) {
                return "ru";
            }
        }
        return "en";
    }

    public static String getFlashlightIslandContent(Context ctx) {
        String lang = getLanguage(ctx);
        return "vi".equals(lang) ? "BẬT" : "ru".equals(lang) ? "ВКЛ" : "ON";
    }

    public static String getFlashlightTitle(Context ctx) {
        String lang = getLanguage(ctx);
        return "vi".equals(lang) ? "Đèn pin đang bật" : "ru".equals(lang) ? "Фонарик активен" : "Flashlight active";
    }

    public static String getFlashlightDesc(Context ctx) {
        String lang = getLanguage(ctx);
        return "vi".equals(lang) ? "Chạm vào đảo để tắt" : "ru".equals(lang) ? "Нажмите на островок для выключения" : "Tap island to turn off";
    }

    public static String getFlashlightOffToast(Context ctx) {
        String lang = getLanguage(ctx);
        return "vi".equals(lang) ? "Đã tắt đèn pin" : "ru".equals(lang) ? "Фонарик выключен" : "Flashlight turned off";
    }

    public static String getPrivacyText(Context ctx, boolean mic, boolean cam) {
        String lang = getLanguage(ctx);
        if (mic && cam) {
            return "ru".equals(lang) ? "Камера·микро" : "Camera · Mic";
        }
        if (cam) {
            return "ru".equals(lang) ? "Камера" : "Camera";
        }
        return "vi".equals(lang) ? "Micro" : "ru".equals(lang) ? "Микрофон" : "Microphone";
    }

    public static String getModuleInstalledText(Context ctx, String moduleName) {
        String lang = getLanguage(ctx);
        boolean hasName = moduleName != null && !moduleName.trim().isEmpty();
        String name = hasName ? moduleName.trim() : "";
        if ("vi".equals(lang)) {
            return hasName ? "Đã cài đặt mô-đun " + name : "Đã cài đặt mô-đun";
        }
        if ("ru".equals(lang)) {
            return hasName ? "Установлен модуль " + name : "Установлен модуль";
        }
        return hasName ? "Installed module " + name : "Module installed";
    }

    public static String getChargingWirelessTitle(Context ctx, int percent) {
        String lang = getLanguage(ctx);
        return "vi".equals(lang) ? "Sạc không dây • " + percent + "%" : "ru".equals(lang) ? "Беспроводная • " + percent + "%" : "Wireless • " + percent + "%";
    }

    public static String getChargingNormalTitle(Context ctx, int percent) {
        String lang = getLanguage(ctx);
        return "vi".equals(lang) ? "Đang sạc • " + percent + "%" : "ru".equals(lang) ? "Зарядка • " + percent + "%" : "Charging • " + percent + "%";
    }

    public static String getChargingPercentText(Context ctx, int percent) {
        String lang = getLanguage(ctx);
        return "vi".equals(lang) ? percent + "% đã sạc" : "ru".equals(lang) ? percent + "% заряжено" : percent + "% charged";
    }

    public static String getBluetoothDefaultName(Context ctx) {
        String lang = getLanguage(ctx);
        return "vi".equals(lang) ? "Tai nghe" : "ru".equals(lang) ? "Наушники" : "Headphones";
    }

    public static String getBluetoothConnectedText(Context ctx) {
        String lang = getLanguage(ctx);
        return "vi".equals(lang) ? "Đã kết nối" : "ru".equals(lang) ? "Подключено" : "Connected";
    }

    public static String getOtpCopiedToast(Context ctx, String code) {
        String lang = getLanguage(ctx);
        return "vi".equals(lang) ? "Đã sao chép mã " + code + "!" : "ru".equals(lang) ? "Код " + code + " скопирован!" : "Code " + code + " copied!";
    }

    public static String getOtpIslandContent(Context ctx, String code) {
        String lang = getLanguage(ctx);
        return "vi".equals(lang) ? "Mã: " + code : "ru".equals(lang) ? "Код: " + code : "Code: " + code;
    }
}
