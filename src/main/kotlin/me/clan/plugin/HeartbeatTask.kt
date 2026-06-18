package me.clan.plugin

import org.bukkit.Bukkit
import org.bukkit.scheduler.BukkitRunnable
import java.time.Instant
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Runs asynchronously on a fixed interval. Snapshots main-thread state first,
 * then builds the payload and POSTs to the ingest service off the main thread.
 */
class HeartbeatTask(
    private val plugin: ClanMePlugin,
    private val metrics: MetricsCollector,
    private val sessions: SessionTracker,
    private val deaths: DeathTracker,
    private val chat: ChatTracker,
    private val alertManager: InGameAlertManager,
    private val client: HeartbeatClient,
    private val token: String
) : BukkitRunnable() {

    // Sent only on the first heartbeat after plugin start — used for restart detection
    private val startupTimestamp: String = Instant.now().toString()
    private var isFirstHeartbeat = true

    override fun run() {
        try {
            // Bukkit world/player APIs must be read on the main thread.
            // Schedule a brief sync task to snapshot that state, then continue async.
            val syncFuture = CompletableFuture<SyncSnapshot>()
            Bukkit.getScheduler().runTask(plugin, Runnable {
                try {
                    syncFuture.complete(metrics.collectSyncSnapshot())
                } catch (e: Throwable) {
                    syncFuture.completeExceptionally(e)
                }
            })
            val snapshot = try {
                syncFuture.get(2, TimeUnit.SECONDS)
            } catch (_: TimeoutException) {
                plugin.logger.warning("clan.me: Main-thread snapshot timed out; skipping heartbeat")
                return
            } catch (e: Exception) {
                plugin.logger.warning("clan.me: Snapshot error — ${e.javaClass.simpleName}: ${e.message}")
                return
            }

            val serverMetrics = metrics.collectServerMetrics(snapshot)
            val pluginList   = if (plugin.config.getBoolean("expose_plugins", true))
                                   metrics.collectPlugins() else null

            val sessionList  = sessions.flushSessions()
            val (deathCount, pvpKillCount) = deaths.flushCounts()
            val chatCount    = chat.flushCount()

            val payload = HeartbeatPayload(
                plugin_token      = token,
                timestamp         = Instant.now().toString(),
                server_metrics    = serverMetrics,
                players           = snapshot.players,
                plugins           = pluginList,
                sessions          = sessionList,
                deaths            = deathCount,
                pvp_kills         = pvpKillCount,
                chat_messages     = chatCount,
                startup_timestamp = if (isFirstHeartbeat) startupTimestamp else null
            )

            isFirstHeartbeat = false
            val alerts = client.send(payload)
            alertManager.broadcastAlerts(alerts)

        } catch (e: Exception) {
            plugin.logger.warning("clan.me: Heartbeat error — ${e.javaClass.simpleName}: ${e.message}")
        }
    }
}
