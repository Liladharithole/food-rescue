package com.foodrescue.watcher.alert

import android.content.Context
import com.foodrescue.watcher.model.DealAlert

/**
 * Fans out a detected deal alert across all configured AlertChannels.
 */
class AlertDispatcher(
    private val channels: List<AlertChannel>
) {
    fun dispatch(context: Context, alert: DealAlert) {
        channels.forEach { channel ->
            channel.send(context, alert)
        }
    }
}
