package me.clan.plugin

import org.bukkit.Bukkit
import org.bukkit.Difficulty
import java.lang.management.ManagementFactory
import java.util.concurrent.atomic.AtomicLong

class MetricsCollector {

    // Track GC time between heartbeats to calculate pressure %
    private val lastGcTimeMs = AtomicLong(0L)
    private val lastSampleTimeMs = AtomicLong(System.currentTimeMillis())

    fun collectServerMetrics(): ServerMetrics {
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / 1_048_576L).toInt()
        val maxMb = (rt.maxMemory() / 1_048_576L).toInt()

        return ServerMetrics(
            tps_1m  = getTps(0),
            tps_5m  = getTps(1),
            tps_15m = getTps(2),
            mspt    = getMspt(),
            memory_used_mb  = usedMb,
            memory_max_mb   = maxMb,
            entity_counts   = Bukkit.getWorlds().associate { it.name to it.entityCount },
            chunk_counts    = Bukkit.getWorlds().associate { it.name to it.loadedChunks.size },
            players_per_world = Bukkit.getWorlds().associate { it.name to it.players.size },
            gc_pressure_percent = getGcPressure(),
            config  = getServerConfig()
        )
    }

    fun collectPlayers(): List<PlayerInfo> =
        Bukkit.getOnlinePlayers().map { PlayerInfo(it.uniqueId.toString(), it.name) }

    fun collectPlugins(): List<PluginInfo> =
        Bukkit.getPluginManager().plugins.map { PluginInfo(it.name, it.description.version) }

    // --- private helpers ---

    private fun getTps(index: Int): Double? = try {
        Bukkit.getServer().tps[index]
            .coerceAtMost(20.0)
            .takeUnless { it.isNaN() || it < 0 }
    } catch (_: Throwable) { null }

    private fun getMspt(): Double? = try {
        // Paper exposes getAverageTickTime() — gracefully null on Spigot
        val m = Bukkit.getServer().javaClass.getMethod("getAverageTickTime")
        (m.invoke(Bukkit.getServer()) as? Double)?.takeUnless { it.isNaN() || it < 0 }
    } catch (_: Throwable) { null }

    private fun getGcPressure(): Double? {
        val now = System.currentTimeMillis()
        val totalGcMs = ManagementFactory.getGarbageCollectorMXBeans()
            .sumOf { maxOf(it.collectionTime, 0L) }
        val prevGc = lastGcTimeMs.getAndSet(totalGcMs)
        val elapsed = now - lastSampleTimeMs.getAndSet(now)
        val delta = totalGcMs - prevGc
        return if (elapsed > 0 && delta >= 0)
            (delta.toDouble() / elapsed * 100.0).coerceIn(0.0, 100.0)
        else null
    }

    private fun getServerConfig(): ServerConfig {
        val server = Bukkit.getServer()
        val defaultWorld = Bukkit.getWorlds().firstOrNull()
        return ServerConfig(
            difficulty = (defaultWorld?.difficulty ?: Difficulty.NORMAL).name.lowercase(),
            pvp = defaultWorld?.pvp ?: true,
            default_game_mode = server.defaultGameMode.name.lowercase(),
            view_distance = server.viewDistance,
            simulation_distance = try { server.simulationDistance } catch (_: Throwable) { server.viewDistance },
            online_mode = server.onlineMode
        )
    }
}
