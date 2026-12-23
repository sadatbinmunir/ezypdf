package com.perfectpdf.app.core.data.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.perfectPdfDataStore: DataStore<Preferences> by preferencesDataStore(name = "perfect_pdf_prefs")

class PreferencesRepository(private val dataStore: DataStore<Preferences>) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val DEFAULT_VIEW_MODE = stringPreferencesKey("default_view_mode")
        val DEFAULT_READING_TINT = stringPreferencesKey("default_reading_tint")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val DEFAULT_COMPRESSION = stringPreferencesKey("default_compression")
        val LIBRARY_SORT_ORDER = stringPreferencesKey("library_sort_order")
        val LIBRARY_IS_GRID = booleanPreferencesKey("library_is_grid")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val APP_LOCK_TIMEOUT_MS = longPreferencesKey("app_lock_timeout_ms")
        val AD_SESSION_COUNT = intPreferencesKey("ad_session_count")
        val AD_LAST_INTERSTITIAL_MS = longPreferencesKey("ad_last_interstitial_ms")
    }

    val preferencesFlow: Flow<AppPreferences> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            AppPreferences(
                themeMode = enumOrDefault(prefs[Keys.THEME_MODE], ThemeMode.DARK),
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
                defaultViewMode = enumOrDefault(prefs[Keys.DEFAULT_VIEW_MODE], DefaultViewMode.VERTICAL),
                defaultReadingTint = enumOrDefault(prefs[Keys.DEFAULT_READING_TINT], ReadingTintMode.ORIGINAL),
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
                defaultCompression = enumOrDefault(prefs[Keys.DEFAULT_COMPRESSION], CompressionLevel.MEDIUM),
                librarySortOrder = enumOrDefault(prefs[Keys.LIBRARY_SORT_ORDER], LibrarySortOrder.DATE_DESC),
                libraryIsGrid = prefs[Keys.LIBRARY_IS_GRID] ?: true,
                appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
                appLockTimeoutMs = prefs[Keys.APP_LOCK_TIMEOUT_MS] ?: 0L,
                adSessionCount = prefs[Keys.AD_SESSION_COUNT] ?: 0,
                adLastInterstitialMs = prefs[Keys.AD_LAST_INTERSTITIAL_MS] ?: 0L
            )
        }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setLibrarySortOrder(order: LibrarySortOrder) {
        dataStore.edit { it[Keys.LIBRARY_SORT_ORDER] = order.name }
    }

    suspend fun setLibraryIsGrid(isGrid: Boolean) {
        dataStore.edit { it[Keys.LIBRARY_IS_GRID] = isGrid }
    }

    suspend fun setDefaultViewMode(mode: DefaultViewMode) {
        dataStore.edit { it[Keys.DEFAULT_VIEW_MODE] = mode.name }
    }

    suspend fun setDefaultReadingTint(tint: ReadingTintMode) {
        dataStore.edit { it[Keys.DEFAULT_READING_TINT] = tint.name }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setDefaultCompression(level: CompressionLevel) {
        dataStore.edit { it[Keys.DEFAULT_COMPRESSION] = level.name }
    }

    suspend fun setAppLock(enabled: Boolean, timeoutMs: Long) {
        dataStore.edit {
            it[Keys.APP_LOCK_ENABLED] = enabled
            it[Keys.APP_LOCK_TIMEOUT_MS] = timeoutMs
        }
    }

    suspend fun incrementSessionCount(): Int {
        var newCount = 0
        dataStore.edit { prefs ->
            newCount = (prefs[Keys.AD_SESSION_COUNT] ?: 0) + 1
            prefs[Keys.AD_SESSION_COUNT] = newCount
        }
        return newCount
    }

    suspend fun setLastInterstitialTimestamp(timestampMs: Long) {
        dataStore.edit { it[Keys.AD_LAST_INTERSTITIAL_MS] = timestampMs }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}
