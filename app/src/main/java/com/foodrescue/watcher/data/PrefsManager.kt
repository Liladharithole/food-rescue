package com.foodrescue.watcher.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists watcher configuration locally using SharedPreferences.
 */
class PrefsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isWatcherEnabled: Boolean
        get() = prefs.getBoolean(KEY_WATCHER_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_WATCHER_ENABLED, value).apply()

    var keywordsCsv: String
        get() {
            val saved = prefs.getString(KEY_KEYWORDS, DEFAULT_KEYWORDS) ?: DEFAULT_KEYWORDS
            if (saved == LEGACY_DEFAULT_KEYWORDS) {
                prefs.edit().putString(KEY_KEYWORDS, DEFAULT_KEYWORDS).apply()
                return DEFAULT_KEYWORDS
            }
            return saved
        }
        set(value) = prefs.edit().putString(KEY_KEYWORDS, value).apply()

    var cooldownSeconds: Int
        get() = prefs.getInt(KEY_COOLDOWN_SECONDS, DEFAULT_COOLDOWN_SECONDS)
        set(value) = prefs.edit().putInt(KEY_COOLDOWN_SECONDS, value.coerceAtLeast(5)).apply()

    var maxPriceInr: Int
        get() = prefs.getInt(KEY_MAX_PRICE_INR, 0)
        set(value) = prefs.edit().putInt(KEY_MAX_PRICE_INR, value.coerceAtLeast(0)).apply()

    var webhookUrl: String
        get() = prefs.getString(KEY_WEBHOOK_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_WEBHOOK_URL, value.trim()).apply()

    var autoRefreshEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_REFRESH, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_REFRESH, value).apply()

    var autoRefreshIntervalSeconds: Int
        get() = prefs.getInt(KEY_AUTO_REFRESH_INTERVAL, DEFAULT_REFRESH_SECONDS)
        set(value) = prefs.edit().putInt(KEY_AUTO_REFRESH_INTERVAL, value.coerceAtLeast(5)).apply()

    var ocrFallbackEnabled: Boolean
        get() = prefs.getBoolean(KEY_OCR_FALLBACK, true)
        set(value) = prefs.edit().putBoolean(KEY_OCR_FALLBACK, value).apply()

    fun parsedKeywords(): List<String> =
        keywordsCsv.split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

    fun registerChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        private const val PREFS_NAME = "food_rescue_prefs"
        private const val KEY_WATCHER_ENABLED = "watcher_enabled"
        private const val KEY_KEYWORDS = "keywords_csv"
        private const val KEY_COOLDOWN_SECONDS = "cooldown_seconds"
        private const val KEY_MAX_PRICE_INR = "max_price_inr"
        private const val KEY_WEBHOOK_URL = "webhook_url"
        private const val KEY_AUTO_REFRESH = "auto_refresh_enabled"
        private const val KEY_AUTO_REFRESH_INTERVAL = "auto_refresh_interval_seconds"
        private const val KEY_OCR_FALLBACK = "ocr_fallback_enabled"

        private const val LEGACY_DEFAULT_KEYWORDS =
            "an order was just cancelled, reduce food wastage, claim at just, food rescue, rescue order"
        const val DEFAULT_KEYWORDS =
            "an order was just cancelled, reduce food wastage"
        const val DEFAULT_COOLDOWN_SECONDS = 120
        const val DEFAULT_REFRESH_SECONDS = 30
    }
}
