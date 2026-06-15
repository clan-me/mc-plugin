package me.clan.plugin

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Bukkit

/**
 * Broadcasts in-game alert messages returned by the clan.me ingest service in the
 * heartbeat response. Alert evaluation and cooldowns are handled server-side.
 */
class InGameAlertManager(private val plugin: ClanMePlugin) {

    fun broadcastAlerts(alerts: List<InGameAlert>) {
        if (!plugin.config.getBoolean("in_game_alerts.enabled", true)) return
        if (alerts.isEmpty()) return

        val ops = Bukkit.getOnlinePlayers().filter { it.isOp }
        if (ops.isEmpty()) return

        for (alert in alerts) {
            val color = when (alert.color) {
                "red"   -> NamedTextColor.RED
                "gold"  -> NamedTextColor.GOLD
                "green" -> NamedTextColor.GREEN
                else    -> NamedTextColor.YELLOW
            }
            val component = Component.text("[clan.me] ${alert.message}").color(color)
            Bukkit.getScheduler().runTask(plugin, Runnable {
                ops.forEach { it.sendMessage(component) }
            })
        }
    }
}
