package com.local.tiktokunfollower.state

import com.local.tiktokunfollower.data.AppPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AutomationStatus {
    IDLE,
    RUNNING,
    PAUSED
}

object UnfollowState {

    private val _status = MutableStateFlow(AutomationStatus.IDLE)
    val status: StateFlow<AutomationStatus> = _status.asStateFlow()

    private val _unfollowedCount = MutableStateFlow(0)
    val unfollowedCount: StateFlow<Int> = _unfollowedCount.asStateFlow()

    private val _maxLimit = MutableStateFlow(AppPreferences.DEFAULT_MAX_LIMIT)
    val maxLimit: StateFlow<Int> = _maxLimit.asStateFlow()

    private val _minDelaySeconds = MutableStateFlow(AppPreferences.DEFAULT_MIN_DELAY)
    val minDelaySeconds: StateFlow<Float> = _minDelaySeconds.asStateFlow()

    private val _maxDelaySeconds = MutableStateFlow(AppPreferences.DEFAULT_MAX_DELAY)
    val maxDelaySeconds: StateFlow<Float> = _maxDelaySeconds.asStateFlow()

    private val _floatingControlEnabled = MutableStateFlow(true)
    val floatingControlEnabled: StateFlow<Boolean> = _floatingControlEnabled.asStateFlow()

    private val _statusMessage = MutableStateFlow("Idle. Open TikTok Following list and press Start.")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _whitelist = MutableStateFlow<Set<String>>(emptySet())
    val whitelist: StateFlow<Set<String>> = _whitelist.asStateFlow()

    val sessionProcessedRows: MutableSet<String> = mutableSetOf()

    @Volatile
    private var initialized = false

    fun loadFromPreferences(prefs: AppPreferences) {
        if (initialized) return
        _maxLimit.value = prefs.getMaxLimit()
        _minDelaySeconds.value = prefs.getMinDelaySeconds()
        _maxDelaySeconds.value = prefs.getMaxDelaySeconds()
        _floatingControlEnabled.value = prefs.isFloatingControlEnabled()
        _whitelist.value = prefs.getWhitelist()
        initialized = true
    }

    fun startSession() {
        _unfollowedCount.value = 0
        _status.value = AutomationStatus.RUNNING
        _statusMessage.value = "Running... Switch to TikTok Following list."
    }

    fun pauseSession() {
        if (_status.value != AutomationStatus.RUNNING) return
        _status.value = AutomationStatus.PAUSED
        _statusMessage.value = "Paused at ${_unfollowedCount.value} / ${_maxLimit.value}."
    }

    fun resumeSession() {
        if (_status.value != AutomationStatus.PAUSED) return
        _status.value = AutomationStatus.RUNNING
        _statusMessage.value = "Resumed (${_unfollowedCount.value} / ${_maxLimit.value})."
    }

    fun togglePause() {
        when (_status.value) {
            AutomationStatus.RUNNING -> pauseSession()
            AutomationStatus.PAUSED -> resumeSession()
            AutomationStatus.IDLE -> Unit
        }
    }

    fun stopSession(reason: String) {
        _status.value = AutomationStatus.IDLE
        _statusMessage.value = reason
    }

    fun resetIfIdle() {
        if (_status.value != AutomationStatus.IDLE) return
        if (_unfollowedCount.value > 0 || sessionProcessedRows.isNotEmpty()) {
            _unfollowedCount.value = 0
            sessionProcessedRows.clear()
            _statusMessage.value = "Ready"
        }
    }

    fun incrementUnfollowed(): Int {
        var updated = 0
        _unfollowedCount.update { current ->
            updated = current + 1
            updated
        }
        return updated
    }

    fun updateStatus(message: String) {
        _statusMessage.value = message
    }

    fun setMaxLimit(limit: Int, prefs: AppPreferences) {
        val clamped = limit.coerceIn(AppPreferences.MIN_LIMIT, AppPreferences.MAX_LIMIT)
        _maxLimit.value = clamped
        prefs.setMaxLimit(clamped)
    }

    fun setDelayRange(minSeconds: Float, maxSeconds: Float, prefs: AppPreferences) {
        val safeMin = minSeconds.coerceIn(AppPreferences.MIN_DELAY_MIN, AppPreferences.MIN_DELAY_MAX)
        val safeMax = maxSeconds.coerceIn(maxOf(safeMin, AppPreferences.MAX_DELAY_MIN), AppPreferences.MAX_DELAY_MAX)
        _minDelaySeconds.value = safeMin
        _maxDelaySeconds.value = safeMax
        prefs.setDelayRange(safeMin, safeMax)
    }

    fun setFloatingControlEnabled(enabled: Boolean, prefs: AppPreferences) {
        _floatingControlEnabled.value = enabled
        prefs.setFloatingControlEnabled(enabled)
    }

    fun addToWhitelist(rawEntry: String, prefs: AppPreferences): Boolean {
        val normalized = normalizeWhitelistEntry(rawEntry)
        if (normalized.isEmpty()) return false
        val updated = _whitelist.value + normalized
        _whitelist.value = updated
        prefs.setWhitelist(updated)
        return true
    }

    fun removeFromWhitelist(entry: String, prefs: AppPreferences) {
        val updated = _whitelist.value - entry
        _whitelist.value = updated
        prefs.setWhitelist(updated)
    }

    fun normalizeWhitelistEntry(raw: String): String =
        raw.trim().removePrefix("@").trim().lowercase()

    fun isUnfollowButtonLabel(text: String?, contentDescription: String? = null): Boolean {
        val labels = listOfNotNull(text, contentDescription)
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        if (labels.isEmpty()) return false

        for (label in labels) {
            if (label in REJECTED_EXACT_LABELS) return false
            if (REJECTED_CONTAINS_LABELS.any { label.contains(it) }) return false
        }
        return labels.any { it in ALLOWED_UNFOLLOW_LABELS }
    }

    fun isConfirmationButtonLabel(text: String?): Boolean {
        val normalized = text?.trim()?.lowercase() ?: return false
        return normalized == "unfollow" || normalized == "berhenti mengikuti"
    }

    fun buildRowFingerprint(rowTexts: Iterable<String>): String =
        rowTexts.asSequence()
            .map { it.trim().lowercase() }
            .filter { text ->
                text.isNotEmpty() &&
                    text !in ALLOWED_UNFOLLOW_LABELS &&
                    text !in REJECTED_EXACT_LABELS &&
                    REJECTED_CONTAINS_LABELS.none { text.contains(it) }
            }
            .distinct()
            .joinToString("|")

    fun findRateLimitKeyword(screenTexts: Iterable<String>): String? {
        for (raw in screenTexts) {
            val lower = raw.lowercase()
            for (keyword in RATE_LIMIT_KEYWORDS) {
                if (lower.contains(keyword)) return keyword
            }
        }
        return null
    }

    fun isRowWhitelisted(rowTexts: Iterable<String>, whitelist: Set<String>): Boolean {
        if (whitelist.isEmpty()) return false
        for (raw in rowTexts) {
            val normalized = normalizeWhitelistEntry(raw)
            if (normalized.isEmpty()) continue
            if (whitelist.any { entry -> normalized == entry || normalized.contains(entry) }) {
                return true
            }
        }
        return false
    }

    private val ALLOWED_UNFOLLOW_LABELS = setOf("following", "mengikuti")
    private val REJECTED_EXACT_LABELS = setOf("follow", "ikuti")
    private val REJECTED_CONTAINS_LABELS = listOf(
        "follow back",
        "ikuti balik",
        "friends",
        "teman",
        "requested",
        "diminta"
    )
    private val RATE_LIMIT_KEYWORDS = listOf(
        "too fast",
        "terlalu cepat",
        "try again later",
        "coba lagi nanti"
    )
}
