package com.foodrescue.watcher.detector

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ZomatoFoodRescueDetectorTest {

    private val detector = ZomatoFoodRescueDetector()
    private val defaultKeywords = listOf(
        "an order was just cancelled",
        "reduce food wastage",
        "claim at just",
        "food rescue",
        "rescue order"
    )

    private val realPopupTexts = listOf(
        "An order was just cancelled.",
        "Claim at just ₹322 ₹175",
        "Freshly prepared",
        "Safely sealed",
        "7 mins",
        "View",
        "Claim in 6:49 mins and reduce food wastage"
    )

    @Test
    fun detectsRealZomatoPopupAndPicksDiscountedPrice() {
        val alert = detector.detect(realPopupTexts, defaultKeywords, maxPriceInr = 0)

        assertNotNull(alert)
        assertEquals("Zomato", alert!!.sourceName)
        assertEquals(175, alert.detectedPriceInr)
        assertEquals("Food Rescue Spotted (₹175)!", alert.title)
        assertEquals("an order was just cancelled", alert.matchedKeyword)
    }

    @Test
    fun allowsDealWhenDiscountedPriceIsWithinMaxPrice() {
        val alert = detector.detect(realPopupTexts, defaultKeywords, maxPriceInr = 200)

        assertNotNull(alert)
        assertEquals(175, alert!!.detectedPriceInr)
    }

    @Test
    fun skipsDealWhenDiscountedPriceExceedsMaxPrice() {
        val alert = detector.detect(realPopupTexts, defaultKeywords, maxPriceInr = 150)

        assertNull(alert)
    }

    @Test
    fun allowsDealWhenPriceIsNotPresentInCardText() {
        val textsWithoutPrice = listOf(
            "An order was just cancelled.",
            "Freshly prepared",
            "View"
        )
        val alert = detector.detect(textsWithoutPrice, defaultKeywords, maxPriceInr = 150)

        assertNotNull(alert)
        assertNull(alert!!.detectedPriceInr)
        assertEquals("Food Rescue Spotted!", alert.title)
    }

    @Test
    fun ignoresNormalZomatoFeedWithoutRescueKeywords() {
        val normalFeed = listOf(
            "Search for biryani, pizza...",
            "Biryani Blues",
            "₹250 for one",
            "30 mins"
        )
        val alert = detector.detect(normalFeed, defaultKeywords, maxPriceInr = 0)

        assertNull(alert)
    }

    @Test
    fun matchesCaseInsensitivelyAndProducesStableSignature() {
        val upperCasePopup = listOf(
            "AN ORDER WAS JUST CANCELLED.",
            "Claim at just Rs. 199"
        )
        val first = detector.detect(upperCasePopup, defaultKeywords, maxPriceInr = 250)
        val second = detector.detect(upperCasePopup, defaultKeywords, maxPriceInr = 250)

        assertNotNull(first)
        assertNotNull(second)
        assertEquals(199, first!!.detectedPriceInr)
        assertEquals(first.signature, second!!.signature)
    }

    @Test
    fun extractsPriceEvenWhenKeywordAppearsAfterPriceNode() {
        val bottomKeywordOnly = listOf(
            "Some cancelled order",
            "Claim at just ₹322 ₹175",
            "Claim in 6:49 mins and reduce food wastage"
        )
        val alert = detector.detect(bottomKeywordOnly, listOf("reduce food wastage"), maxPriceInr = 200)

        assertNotNull(alert)
        assertEquals(175, alert!!.detectedPriceInr)
    }

    @Test
    fun countdownTickProducesSameDeduplicationSignature() {
        val tickOne = listOf(
            "An order was just cancelled.",
            "Claim at just ₹322 ₹175",
            "7 mins",
            "Claim in 6:49 mins and reduce food wastage"
        )
        val tickTwo = listOf(
            "An order was just cancelled.",
            "Claim at just ₹322 ₹175",
            "6 mins",
            "Claim in 6:48 mins and reduce food wastage"
        )

        val first = detector.detect(tickOne, defaultKeywords, maxPriceInr = 200)
        val second = detector.detect(tickTwo, defaultKeywords, maxPriceInr = 200)

        assertNotNull(first)
        assertNotNull(second)
        assertEquals(first!!.signature, second!!.signature)
    }

    @Test
    fun ignoresZeroRupeeDeliveryFeeWhenExtractingPrice() {
        val textsWithZero = listOf(
            "An order was just cancelled.",
            "Delivery fee ₹0",
            "Claim at just ₹299 ₹180"
        )
        val alert = detector.detect(textsWithZero, defaultKeywords, maxPriceInr = 200)

        assertNotNull(alert)
        assertEquals(180, alert!!.detectedPriceInr)
    }

    @Test
    fun ignoresOwnAppNameEvenWhenBroadKeywordIsPresent() {
        val launcherTexts = listOf(
            "Food Rescue Watcher",
            "Zomato",
            "Screen 1 of 2",
            "Phone"
        )
        val alert = detector.detect(launcherTexts, listOf("food rescue", "an order was just cancelled"), maxPriceInr = 0)

        assertNull(alert)
    }
}
