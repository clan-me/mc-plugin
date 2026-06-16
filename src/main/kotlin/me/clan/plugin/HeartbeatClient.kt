package me.clan.plugin

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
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

    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    private val http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(10))
        .build()

    // Stores serialised payloads that failed to send; capped at 10 entries (~10 min backlog)
    private val buffer = LinkedBlockingDeque<String>(10)

    fun send(payload: HeartbeatPayload): List<InGameAlert> {
        val body = json.encodeToString(payload)

        // Drain any buffered payloads first (oldest first, one attempt each — no retry for stale data)
        val buffered = mutableListOf<String>()
        buffer.drainTo(buffered)
        for (item in buffered) {
            if (!sendOnce(item)) {
                // Ingest still down — re-buffer this item and stop trying
                buffer.offerFirst(item)
                bufferPayload(body)
                return emptyList()
            }
        }

        // Send current payload with up to 2 retry attempts; parse in-game alerts from response
        val (status, responseBody) = sendWithRetry(body)
        if (status !in 200..299 || responseBody == null) {
            if (status !in 200..299) bufferPayload(body)
            return emptyList()
        }

        return try {
            json.decodeFromString<HeartbeatResponse>(responseBody).in_game_alerts
        } catch (_: Exception) {
            emptyList()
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

    private fun sendWithRetry(body: String): Pair<Int, String?> {
        val delaysMs = listOf(0L, 5_000L)
        var lastStatus = -1
        var lastBody: String? = null
        for ((attempt, delay) in delaysMs.withIndex()) {
            if (delay > 0) {
                try { Thread.sleep(delay) } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return Pair(-1, null)
                }
            }
            val (status, responseBody) = tryPost(body)
            lastStatus = status
            lastBody = responseBody
            when {
                status in 200..299 -> return Pair(status, responseBody)
                status == 401 -> {
                    logger.warning("clan.me: Invalid plugin_token — check config.yml")
                    return Pair(status, null)
                }
                attempt < delaysMs.size - 1 -> {
                    val preview = responseBody?.take(300) ?: "(no body)"
                    logger.warning("clan.me: Heartbeat attempt ${attempt + 1} failed (HTTP $status): $preview — retrying in ${delaysMs[attempt + 1] / 1000}s")
                }
            }
        }
        val preview = lastBody?.take(300) ?: "(no body)"
        logger.warning("clan.me: Heartbeat failed after ${delaysMs.size} attempts (HTTP $lastStatus): $preview")
        return Pair(lastStatus, null)
    }

    private fun sendOnce(body: String): Boolean {
        val (status, _) = tryPost(body)
        return status in 200..299
    }

    private fun tryPost(body: String): Pair<Int, String?> {
        return try {
            val request = HttpRequest.newBuilder()
                .uri(URI.create(ingestUrl))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .timeout(Duration.ofSeconds(10))
                .build()
            val response = http.send(request, HttpResponse.BodyHandlers.ofString())
            Pair(response.statusCode(), response.body())
        } catch (e: Exception) {
            logger.warning("clan.me: Heartbeat request error: ${e.javaClass.simpleName}: ${e.message}")
            Pair(-1, null)
        }
    }
}
