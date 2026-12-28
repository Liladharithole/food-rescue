package com.foodrescue.watcher.model

/**
 * Structured representation of a detected deal, independent of source app or alert channel.
 */
data class DealAlert(
    val sourcePackage: String,
    val sourceName: String,
    val title: String,
    val snippet: String,
    val matchedKeyword: String,
    val detectedPriceInr: Int? = null,
    val timestampMs: Long = System.currentTimeMillis()
) {
    /**
     * Stable key for cooldown deduplication that ignores live countdown timers (e.g., 6:49 -> 6:48).
     */
    val signature: String
        get() {
            val normalizedSnippet = snippet
                .replace(TIMER_REGEX, "<time>")
                .replace(WHITESPACE_REGEX, " ")
                .trim()
            return "$sourcePackage|$matchedKeyword|${detectedPriceInr ?: "na"}|$normalizedSnippet"
        }

    companion object {
        private val TIMER_REGEX = Regex("""\b\d{1,2}:\d{2}\b|\b\d+\s*mins?\b""", RegexOption.IGNORE_CASE)
        private val WHITESPACE_REGEX = Regex("""\s+""")
    }
}
