package com.foodrescue.watcher.detector

import com.foodrescue.watcher.model.DealAlert

/**
 * Pluggable detector contract so new delivery apps or filtering rules can be added cleanly.
 */
interface DealDetector {
    val targetPackage: String
    val sourceName: String

    fun detect(
        visibleTexts: List<String>,
        keywords: List<String>,
        maxPriceInr: Int = 0
    ): DealAlert?
}
