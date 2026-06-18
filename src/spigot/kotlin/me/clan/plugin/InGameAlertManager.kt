package me.clan.plugin

import org.bukkit.Bukkit

/**
 * Broadcasts in-game alert messages returned by the clan.me ingest service.
 * (Spigot build — uses legacy §-colour codes instead of Adventure Components.)
 */
class InGameAlertManager(private val plugin: ClanMePlugin) {

    fun broadcastAlerts(alerts: List<InGameAlert>) {
        if (!plugin.config.getBoolean("in_game_alerts.enabled", true)) return
        if (alerts.isEmpty()) return

        // §c=red §6=gold §a=green §e=yellow §r=reset
        val messages = alerts.map { alert ->
            val color = when (alert.color) {
                "red"   -> "§c"
                "gold"  -> "§6"
                "green" -> "§a"
                else    -> "§e"
            }
            "${color}[clan.me]§r ${alert.message}"
        }

        Bukkit.getScheduler().runTask(plugin, Runnable {
            val ops = Bukkit.getOnlinePlayers().filter { it.isOp }
            if (ops.isEmpty()) return@Runnable
            for (message in messages) {
                ops.forEach { it.sendMessage(message) }
            }
        })
    }
}
