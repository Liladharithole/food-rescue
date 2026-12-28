package com.foodrescue.watcher.data

import android.content.Context
import com.foodrescue.watcher.model.DealAlert
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stores a capped local log of recent deal detections for display in the UI.
 */
class DealHistoryStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun record(alert: DealAlert) {
        val current = getRecent().toMutableList()
        current.add(0, alert)
        val trimmed = current.take(MAX_ITEMS)

        val array = JSONArray()
        trimmed.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("sourcePackage", item.sourcePackage)
                    put("sourceName", item.sourceName)
                    put("title", item.title)
                    put("snippet", item.snippet)
                    put("matchedKeyword", item.matchedKeyword)
                    put("timestampMs", item.timestampMs)
                }
            )
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    fun getRecent(): List<DealAlert> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        DealAlert(
                            sourcePackage = obj.optString("sourcePackage"),
                            sourceName = obj.optString("sourceName"),
                            title = obj.optString("title"),
                            snippet = obj.optString("snippet"),
                            matchedKeyword = obj.optString("matchedKeyword"),
                            timestampMs = obj.optLong("timestampMs")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun clear() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    companion object {
        private const val PREFS_NAME = "food_rescue_history"
        private const val KEY_HISTORY = "recent_deals"
        private const val MAX_ITEMS = 25
    }
}
