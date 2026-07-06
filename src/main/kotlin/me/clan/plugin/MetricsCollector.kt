package me.clan.plugin

import org.bukkit.Bukkit
import org.bukkit.Difficulty
import java.lang.management.ManagementFactory
import java.util.concurrent.atomic.AtomicLong

/** Snapshot of Bukkit world/player state collected on the main thread. */
data class SyncSnapshot(
    val entityCounts: Map<String, Int>,
    val chunkCounts: Map<String, Int>,
    val playersPerWorld: Map<String, Int>,
    val defaultWorldDifficulty: String,
    val defaultWorldPvp: Boolean,
    val players: List<PlayerInfo>
)

class MetricsCollector(
    private val sparkBridge: SparkBridge? = null,
    // Computed once at startup (config files don't change at runtime) —
    // see ProxyDetector. Cached here so collectServerMetrics() stays
    // async-safe (no Bukkit/file I/O on the async heartbeat thread).
    private val behindProxy: Boolean = false,
) {

    // Track GC time between heartbeats to calculate pressure %
    private val lastGcTimeMs = AtomicLong(0L)
    private val lastSampleTimeMs = AtomicLong(System.currentTimeMillis())

    /** Must be called on the main thread — snapshots all Bukkit world and player state. */
    fun collectSyncSnapshot(): SyncSnapshot {
        val worlds = Bukkit.getWorlds()
        val defaultWorld = worlds.firstOrNull()
        val players = Bukkit.getOnlinePlayers().map { PlayerInfo(it.uniqueId.toString(), it.name) }
        return SyncSnapshot(
            entityCounts = worlds.associate { it.name to it.entities.size },
            chunkCounts = worlds.associate { it.name to it.loadedChunks.size },
            playersPerWorld = worlds.associate { it.name to it.players.size },
            defaultWorldDifficulty = (defaultWorld?.difficulty ?: Difficulty.NORMAL).name.lowercase(),
            defaultWorldPvp = defaultWorld?.pvp ?: true,
            players = players
        )
    }

    /** Safe to call from any thread — uses snapshot for world data, reads thread-safe server properties directly. */
    fun collectServerMetrics(snapshot: SyncSnapshot): ServerMetrics {
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / 1_048_576L).toInt()
        val maxMb = (rt.maxMemory() / 1_048_576L).toInt()
        val server = Bukkit.getServer()

        // Collect native values first
        val nativeTps1m  = getTps(0)
        val nativeTps5m  = getTps(1)
        val nativeTps15m = getTps(2)
        val nativeMspt   = getMspt()

        // Attempt spark enrichment — stays null on servers without spark
        val spark = sparkBridge?.collect()

        val metricsSource = if (spark != null) "spark" else "native"

        return ServerMetrics(
            tps_1m  = spark?.tps1m  ?: nativeTps1m,
            tps_5m  = spark?.tps5m  ?: nativeTps5m,
            tps_15m = spark?.tps15m ?: nativeTps15m,
            mspt    = spark?.msptMean ?: nativeMspt,
            memory_used_mb  = usedMb,
            memory_max_mb   = maxMb,
            entity_counts   = snapshot.entityCounts,
            chunk_counts    = snapshot.chunkCounts,
            players_per_world = snapshot.playersPerWorld,
            gc_pressure_percent = getGcPressure(),
            cpu_system_percent = spark?.cpuSystemPercent,
            mspt_p95 = spark?.msptP95,
            mspt_p99 = spark?.msptP99,
            metrics_source = metricsSource,
            config  = ServerConfig(
                difficulty = snapshot.defaultWorldDifficulty,
                pvp = snapshot.defaultWorldPvp,
                default_game_mode = server.defaultGameMode.name.lowercase(),
                view_distance = server.viewDistance,
                simulation_distance = try { server.simulationDistance } catch (_: Throwable) { server.viewDistance },
                online_mode = server.onlineMode,
                behind_proxy = behindProxy
            )
        )
    }

    fun collectPlugins(): List<PluginInfo> =
        Bukkit.getPluginManager().plugins.map { PluginInfo(it.name, it.description.version) }

    // --- private helpers ---

    private fun getTps(index: Int): Double? {
        // Standard path: Bukkit getTPS() API (Paper + Spigot 1.15+)
        try {
            val m = Bukkit.getServer().javaClass.getMethod("getTPS")
            @Suppress("UNCHECKED_CAST")
            val arr = m.invoke(Bukkit.getServer()) as? DoubleArray
            val v = arr?.getOrNull(index)?.coerceAtMost(20.0)?.takeUnless { it.isNaN() || it < 0 }
            if (v != null) return v
        } catch (_: Throwable) {}
        // Fallback: NMS MinecraftServer.recentTps field (older Spigot builds)
        return try {
            val nmsServer = Bukkit.getServer().javaClass.getMethod("getServer")
                .invoke(Bukkit.getServer()) ?: return null
            var cls: Class<*>? = nmsServer.javaClass
            var field: java.lang.reflect.Field? = null
            while (cls != null && field == null) {
                field = try { cls.getDeclaredField("recentTps") } catch (_: NoSuchFieldException) { null }
                cls = cls.superclass
            }
            field?.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val arr = field?.get(nmsServer) as? DoubleArray
            arr?.getOrNull(index)?.coerceAtMost(20.0)?.takeUnless { it.isNaN() || it < 0 }
        } catch (_: Throwable) { null }
    }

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
}
