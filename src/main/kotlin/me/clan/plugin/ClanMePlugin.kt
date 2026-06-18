package me.clan.plugin

import org.bukkit.plugin.java.JavaPlugin

class ClanMePlugin : JavaPlugin() {

    companion object {
        lateinit var instance: ClanMePlugin
            private set
    }

    private var heartbeatTask: HeartbeatTask? = null

    override fun onEnable() {
        instance = this
        saveDefaultConfig()

        // Join notice is independent of heartbeat — always register it
        server.pluginManager.registerEvents(JoinNoticeListener(this), this)

        val token = config.getString("plugin_token", "").orEmpty().trim()
        if (token.isBlank() || token == "YOUR_PLUGIN_TOKEN_HERE") {
            logger.warning("====================================")
            logger.warning("clan.me: Plugin token not configured")
            logger.warning("Set plugin_token in plugins/clan_me/config.yml")
            logger.warning("Get your token at: https://clan.me/dashboard")
            logger.warning("====================================")
            return  // Heartbeat won't start without a valid token
        }

        val intervalS  = config.getInt("heartbeat_interval_s", 60).coerceIn(30, 120)
        val ingestUrl  = config.getString("ingest_url", "").takeIf { !it.isNullOrBlank() }
            ?: "https://ingest.clan.me/api/v1/ingest/heartbeat"

        val metrics  = MetricsCollector()
        val sessions = SessionTracker()
        val deaths   = DeathTracker()
        val chat     = ChatTracker()
        val alerts   = InGameAlertManager(this)
        val client   = HeartbeatClient(ingestUrl, logger)

        // Register heartbeat-dependent event listeners
        server.pluginManager.registerEvents(sessions, this)
        server.pluginManager.registerEvents(deaths, this)
        server.pluginManager.registerEvents(chat, this)

        // Start the heartbeat — first fires after 1 second, then every intervalS seconds
        val periodTicks = intervalS * 20L
        heartbeatTask = HeartbeatTask(this, metrics, sessions, deaths, chat, alerts, client, token)
            .also { it.runTaskTimerAsynchronously(this, 20L, periodTicks) }

        logger.info("clan.me plugin enabled — token: ${token.take(8)}..., interval: ${intervalS}s, ingest: $ingestUrl")

        // Version check — no-op until Modrinth project ID is set
        UpdateChecker(description.version, logger).checkAsync()
    }

    override fun onDisable() {
        heartbeatTask?.cancel()
        logger.info("clan.me plugin disabled")
    }
}
