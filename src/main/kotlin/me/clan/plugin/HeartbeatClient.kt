package me.clan.plugin

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.LinkedBlockingDeque
import java.util.logging.Logger

class HeartbeatClient(
    private val ingestUrl: String,
    private val logger: Logger
) {

    private val json = Json { encodeDefaults = true }

    private val http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build()

    // Stores serialised payloads that failed to send; capped at 10 entries (~10 min backlog)
    private val buffer = LinkedBlockingDeque<String>(10)

    fun send(payload: HeartbeatPayload) {
        val body = json.encodeToString(payload)

        // Drain any buffered payloads first (oldest first, one attempt each — no retry for stale data)
        val buffered = mutableListOf<String>()
        buffer.drainTo(buffered)
        for (item in buffered) {
            if (!sendOnce(item)) {
                // Ingest still down — re-buffer this item and stop trying
                buffer.offerFirst(item)
                bufferPayload(body)  // Also buffer the current payload
                return
            }
        }

        // Send current payload with up to 2 retry attempts
        if (!sendWithRetry(body)) {
            bufferPayload(body)
        }
    }

    private fun bufferPayload(body: String) {
        if (!buffer.offerLast(body)) {
            // Buffer full — drop oldest and add current
            buffer.pollFirst()
            buffer.offerLast(body)
            logger.warning("clan.me: Heartbeat buffer full; oldest payload dropped")
        }
        logger.fine("clan.me: Heartbeat buffered (${buffer.size} pending)")
    }

    private fun sendWithRetry(body: String): Boolean {
        val delaysMs = listOf(0L, 5_000L)
        for ((attempt, delay) in delaysMs.withIndex()) {
            if (delay > 0) {
                try { Thread.sleep(delay) } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return false
                }
            }
            val status = tryPost(body)
            when {
                status == 200 || status == 201 || status == 204 -> return true
                status == 401 -> {
                    logger.warning("clan.me: Invalid plugin_token — check config.yml")
                    return false  // Don't retry auth failures
                }
                attempt < delaysMs.size - 1 ->
                    logger.fine("clan.me: Heartbeat attempt ${attempt + 1} failed (HTTP $status), retrying in ${delaysMs[attempt + 1] / 1000}s...")
            }
        }
        logger.warning("clan.me: Heartbeat failed after ${delaysMs.size} attempts")
        return false
    }

    private fun sendOnce(body: String): Boolean {
        val status = tryPost(body)
        return status in 200..299
    }

    private fun tryPost(body: String): Int {
        return try {
            val request = HttpRequest.newBuilder()
                .uri(URI.create(ingestUrl))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .timeout(Duration.ofSeconds(10))
                .build()
            http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
        } catch (_: Exception) {
            -1
        }
    }
}
