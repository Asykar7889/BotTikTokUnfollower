package com.local.tiktokunfollower.data

import android.content.Context
import android.content.SharedPreferences

class AppPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getMaxLimit(): Int =
        prefs.getInt(KEY_MAX_LIMIT, DEFAULT_MAX_LIMIT).coerceIn(MIN_LIMIT, MAX_LIMIT)

    fun setMaxLimit(limit: Int) {
        prefs.edit().putInt(KEY_MAX_LIMIT, limit.coerceIn(MIN_LIMIT, MAX_LIMIT)).apply()
    }

    fun getMinDelaySeconds(): Float =
        prefs.getFloat(KEY_MIN_DELAY, DEFAULT_MIN_DELAY).coerceIn(MIN_DELAY_MIN, MIN_DELAY_MAX)

    fun getMaxDelaySeconds(): Float {
        val min = getMinDelaySeconds()
        return prefs.getFloat(KEY_MAX_DELAY, DEFAULT_MAX_DELAY)
            .coerceIn(maxOf(min, MAX_DELAY_MIN), MAX_DELAY_MAX)
    }

    fun setDelayRange(minSeconds: Float, maxSeconds: Float) {
        val safeMin = minSeconds.coerceIn(MIN_DELAY_MIN, MIN_DELAY_MAX)
        val safeMax = maxSeconds.coerceIn(maxOf(safeMin, MAX_DELAY_MIN), MAX_DELAY_MAX)
        prefs.edit()
            .putFloat(KEY_MIN_DELAY, safeMin)
            .putFloat(KEY_MAX_DELAY, safeMax)
            .apply()
    }

    fun isFloatingControlEnabled(): Boolean =
        prefs.getBoolean(KEY_FLOATING_CONTROL, true)

    fun setFloatingControlEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FLOATING_CONTROL, enabled).apply()
    }

    fun getWhitelist(): Set<String> =
        prefs.getStringSet(KEY_WHITELIST, emptySet())?.toSet() ?: emptySet()

    fun setWhitelist(entries: Set<String>) {
        prefs.edit().putStringSet(KEY_WHITELIST, entries.toSet()).apply()
    }

    companion object {
        private const val PREFS_NAME = "tiktok_unfollower_prefs"
        private const val KEY_MAX_LIMIT = "max_limit"
        private const val KEY_MIN_DELAY = "min_delay_seconds"
        private const val KEY_MAX_DELAY = "max_delay_seconds"
        private const val KEY_FLOATING_CONTROL = "floating_control_enabled"
        private const val KEY_WHITELIST = "whitelist"

        const val MIN_LIMIT = 5
        const val MAX_LIMIT = 100
        const val DEFAULT_MAX_LIMIT = 100

        const val MIN_DELAY_MIN = 0.5f
        const val MIN_DELAY_MAX = 5.0f
        const val MAX_DELAY_MIN = 0.8f
        const val MAX_DELAY_MAX = 6.0f
        const val DEFAULT_MIN_DELAY = 0.8f
        const val DEFAULT_MAX_DELAY = 1.6f
    }
}
