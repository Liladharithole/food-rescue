package com.foodrescue.watcher.detector

import com.foodrescue.watcher.model.DealAlert

/**
 * Detects Food Rescue cards/pop-ups from Zomato's visible UI text nodes
 * and optionally filters by maximum discounted price in INR.
 */
class ZomatoFoodRescueDetector : DealDetector {

    override val targetPackage: String = "com.application.zomato"
    override val sourceName: String = "Zomato"

    override fun detect(
        visibleTexts: List<String>,
        keywords: List<String>,
        maxPriceInr: Int
    ): DealAlert? {
        if (visibleTexts.isEmpty() || keywords.isEmpty()) return null

        for ((index, text) in visibleTexts.withIndex()) {
            val lower = text.lowercase()
            if (lower.contains("food rescue watcher")) continue
            val matched = keywords.firstOrNull { keyword -> lower.contains(keyword) }
            if (matched != null) {
                // Inspect both before and after the matched node in case the price node appears above it.
                val start = maxOf(0, index - 4)
                val end = minOf(visibleTexts.size, index + 6)
                val contextWindow = visibleTexts.subList(start, end)

                val snippet = visibleTexts
                    .drop(index)
                    .take(4)
                    .ifEmpty { contextWindow.take(4) }
                    .joinToString(" • ")

                val lowestPrice = extractLowestPriceInr(contextWindow)

                if (maxPriceInr > 0 && lowestPrice != null && lowestPrice > maxPriceInr) {
                    return null
                }

                val title = if (lowestPrice != null) {
                    "Food Rescue Spotted (₹$lowestPrice)!"
                } else {
                    "Food Rescue Spotted!"
                }

                return DealAlert(
                    sourcePackage = targetPackage,
                    sourceName = sourceName,
                    title = title,
                    snippet = snippet,
                    matchedKeyword = matched,
                    detectedPriceInr = lowestPrice
                )
            }
        }
        return null
    }

    private fun extractLowestPriceInr(texts: List<String>): Int? {
        val prices = texts.flatMap { line ->
            PRICE_REGEX.findAll(line).mapNotNull { match ->
                match.groupValues[1].replace(",", "").toIntOrNull()
            }
        }.filter { it > 0 }
        return prices.minOrNull()
    }

    companion object {
        private val PRICE_REGEX = Regex("""(?:₹|rs\.?|inr)\s*([0-9]+(?:,[0-9]{2,3})*)""", RegexOption.IGNORE_CASE)
    }
}
