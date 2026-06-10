package me.clan.plugin

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit
import java.util.concurrent.ConcurrentHashMap

/**
 * Checks TPS and memory thresholds locally on each heartbeat cycle and sends
 * formatted messages to online operators. No ingest round-trip required.
 * Maintains its own cooldown separately from the server-side alert system.
 */
class InGameAlertManager(private val plugin: ClanMePlugin) {

    private val lastAlertTimeMs = ConcurrentHashMap<String, Long>()
    private val cooldownMs = 5 * 60 * 1_000L  // 5 minutes per alert type

    fun checkAndAlert(metrics: ServerMetrics) {
        if (!plugin.config.getBoolean("in_game_alerts.enabled", true)) return

        val tpsThreshold = plugin.config.getDouble("in_game_alerts.tps_threshold", 16.0)
        val memThreshold = plugin.config.getDouble("in_game_alerts.memory_threshold_percent", 85.0)

        val tps5m = metrics.tps_5m
        if (tps5m != null && tps5m < tpsThreshold && canFire("tps")) {
            val worst = metrics.entity_counts.maxByOrNull { it.value }
            val worldNote = if (worst != null) " | worst world: ${worst.key} (${worst.value} entities)" else ""
            sendOpAlert(
                Component.text("[clan.me] TPS ${String.format("%.1f", tps5m)} (< $tpsThreshold)$worldNote")
                    .color(NamedTextColor.RED)
            )
        }

        if (metrics.memory_max_mb > 0) {
            val memPct = metrics.memory_used_mb.toDouble() / metrics.memory_max_mb * 100.0
            if (memPct >= memThreshold && canFire("memory")) {
                sendOpAlert(
                    Component.text(
                        "[clan.me] Memory ${String.format("%.0f", memPct)}%  " +
                        "(${metrics.memory_used_mb / 1024}/${metrics.memory_max_mb / 1024} GB)"
                    ).color(NamedTextColor.GOLD)
                )
            }
        }
    }

    private fun canFire(type: String): Boolean {
        val now = System.currentTimeMillis()
        val last = lastAlertTimeMs[type] ?: 0L
        if (now - last < cooldownMs) return false
        lastAlertTimeMs[type] = now
        return true
    }

    private fun sendOpAlert(message: Component) {
        // Chat API must be called on the main thread
        Bukkit.getScheduler().runTask(plugin, Runnable {
            Bukkit.getOnlinePlayers()
                .filter { it.isOp }
                .forEach { it.sendMessage(message) }
        })
    }
}
