package me.clan.plugin

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.logging.Logger

/**
 * Checks Modrinth for a newer plugin version on startup.
 * Runs on a daemon thread — best-effort, fails silently.
 * modrinthProjectId should be updated once the plugin is published to Modrinth.
 */
class UpdateChecker(
    private val currentVersion: String,
    private val logger: Logger,
    private val modrinthProjectId: String = ""
) {

    fun checkAsync() {
        if (modrinthProjectId.isBlank()) return  // Not yet published; skip silently

        Thread {
            try {
                val url = "https://api.modrinth.com/v2/project/$modrinthProjectId/version" +
                    "?loaders=%5B%22paper%22%5D&limit=1"

                val client = HttpClient.newHttpClient()
                val request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("User-Agent", "clan.me-plugin/$currentVersion (clan.me)")
                    .timeout(Duration.ofSeconds(10))
                    .build()

                val response = client.send(request, HttpResponse.BodyHandlers.ofString())
                if (response.statusCode() == 200) {
                    val latest = Regex(""""version_number"\s*:\s*"([^"]+)"""")
                        .find(response.body())?.groupValues?.getOrNull(1)
                    if (latest != null && latest != currentVersion) {
                        logger.warning("clan.me: Update available ($latest). Get it at https://clan.me/download")
                    }
                }
            } catch (_: Exception) {
                // Silently ignore — network may not be available at startup
            }
        }.also { it.isDaemon = true }.start()
    }
}
