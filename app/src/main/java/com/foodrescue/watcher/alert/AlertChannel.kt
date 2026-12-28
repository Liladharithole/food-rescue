package com.foodrescue.watcher.alert

import android.content.Context
import com.foodrescue.watcher.model.DealAlert

/**
 * Pluggable delivery channel for deal alerts (local alarm, ntfy, Telegram, FCM, etc.).
 */
interface AlertChannel {
    fun send(context: Context, alert: DealAlert)
}
