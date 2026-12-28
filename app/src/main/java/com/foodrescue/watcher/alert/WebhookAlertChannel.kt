package com.foodrescue.watcher.alert

import android.content.Context
import com.foodrescue.watcher.model.DealAlert
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException

/**
 * Forwards deal alerts to an external HTTP webhook (e.g., ntfy.sh or a custom relay).
 */
class WebhookAlertChannel(
    private val webhookUrlProvider: () -> String
) : AlertChannel {

    private val httpClient = OkHttpClient()

    override fun send(context: Context, alert: DealAlert) {
        val url = webhookUrlProvider().trim()
        if (url.isBlank()) return

        val message = "${alert.title} (${alert.sourceName})\n${alert.snippet}"
        val request = Request.Builder()
            .url(url)
            .post(message.toRequestBody("text/plain; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                // Best-effort remote relay.
            }

            override fun onResponse(call: Call, response: Response) {
                response.close()
            }
        })
    }
}
