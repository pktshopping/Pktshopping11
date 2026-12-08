package com.example.data

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale

private val Context.pktPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pktshopping_preferences"
)

enum class AppLanguage(val code: String, val badgeLabel: String, val nativeName: String) {
    ENGLISH(code = "en", badgeLabel = "EN", nativeName = "English"),
    TAMIL(code = "ta", badgeLabel = "தமிழ்", nativeName = "தமிழ்");

    fun toggled(): AppLanguage = if (this == ENGLISH) TAMIL else ENGLISH

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

class LanguagePreferencesRepository(private val context: Context) {
    private val languageKey = stringPreferencesKey("selected_language")

    val selectedLanguage: Flow<AppLanguage> = context.pktPreferencesDataStore.data.map { prefs ->
        val saved = prefs[languageKey]
        if (saved != null) {
            AppLanguage.fromCode(saved)
        } else {
            val deviceLang = Locale.getDefault().language
            if (deviceLang.equals("ta", ignoreCase = true)) AppLanguage.TAMIL else AppLanguage.ENGLISH
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.pktPreferencesDataStore.edit { prefs ->
            prefs[languageKey] = language.code
        }
    }
}

/**
 * Provides a localized Android Context matching the user's selected in-app language
 * (English or Tamil) so every UI string resolves directly from res/values/strings.xml
 * and res/values-ta/strings.xml without restarting the Activity or losing WebView state.
 */
@Composable
fun rememberLocalizedContext(language: AppLanguage): Context {
    val baseContext = LocalContext.current
    return remember(baseContext, language) {
        val locale = Locale.forLanguageTag(language.code)
        val config = Configuration(baseContext.resources.configuration)
        config.setLocale(locale)
        baseContext.createConfigurationContext(config)
    }
}
