package me.clan.plugin

import org.bukkit.scheduler.BukkitRunnable
import java.time.Instant

/**
 * Runs asynchronously on a fixed interval. Collects all metrics, builds the
 * payload, fires in-game operator alerts locally, and POSTs to the ingest service.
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
            val serverMetrics = metrics.collectServerMetrics()
            val players      = metrics.collectPlayers()
            val pluginList   = if (plugin.config.getBoolean("expose_plugins", false))
                                   metrics.collectPlugins() else null

            val sessionList  = sessions.flushSessions()
            val (deathCount, pvpKillCount) = deaths.flushCounts()
            val chatCount    = chat.flushCount()

            // In-game alerts — checks thresholds and schedules a sync task if needed
            alertManager.checkAndAlert(serverMetrics)

            val payload = HeartbeatPayload(
                plugin_token      = token,
                timestamp         = Instant.now().toString(),
                server_metrics    = serverMetrics,
                players           = players,
                plugins           = pluginList,
                sessions          = sessionList,
                deaths            = deathCount,
                pvp_kills         = pvpKillCount,
                chat_messages     = chatCount,
                startup_timestamp = if (isFirstHeartbeat) startupTimestamp else null
            )

            isFirstHeartbeat = false
            client.send(payload)

        } catch (e: Exception) {
            plugin.logger.warning("clan.me: Heartbeat error — ${e.javaClass.simpleName}: ${e.message}")
        }
    }
}
