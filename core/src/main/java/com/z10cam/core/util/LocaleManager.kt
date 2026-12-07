package com.z10cam.core.util

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.z10cam.core.model.AppLanguage

object LocaleManager {
    fun applyLanguage(language: AppLanguage) {
        val locales = if (language == AppLanguage.SYSTEM || language.tag.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(language.tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }
}
