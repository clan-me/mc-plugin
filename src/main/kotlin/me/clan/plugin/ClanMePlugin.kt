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

        // Detect spark before constructing SparkBridge — the guard prevents NoClassDefFoundError
        // on servers without spark (JVM only loads SparkBridge's class when instantiated).
        // Two paths: spark as a standalone plugin, or spark bundled into Paper (1.21+).
        // Class.forName avoids importing spark types here, preserving classloader isolation.
        val sparkAvailable = server.pluginManager.getPlugin("spark") != null ||
            try { Class.forName("me.lucko.spark.api.SparkProvider"); true } catch (_: Throwable) { false }
        val sparkBridge: SparkBridge? = if (sparkAvailable) {
            logger.info("clan.me: spark detected — using spark metrics")
            SparkBridge()
        } else {
            null
        }

        // Detected once at startup — spigot.yml/paper-global.yml don't change at runtime.
        val behindProxy = ProxyDetector.detect(dataFolder)
        if (behindProxy) {
            logger.info("clan.me: detected BungeeCord/Velocity proxy — online-mode=false will report as \"via proxy\"")
        }

        val metrics  = MetricsCollector(sparkBridge, behindProxy)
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

        // Version check against the published Modrinth listing (modrinth.com/plugin/clan-me)
        UpdateChecker(description.version, logger, "clan-me").checkAsync()
    }

    override fun onDisable() {
        heartbeatTask?.cancel()
        logger.info("clan.me plugin disabled")
    }
}
