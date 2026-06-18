package me.clan.plugin

import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent

/**
 * Sends a one-line privacy notice to each player on join informing them that
 * session data is forwarded to clan.me, with the opt-out URL as plain text.
 * (Spigot build — no Adventure API, so the link is not clickable.)
 */
class JoinNoticeListener(private val plugin: ClanMePlugin) : Listener {

    // §7 = gray, §b = aqua, §r = reset
    private val notice = "§7[clan.me] Session data is sent to clan.me. Visit §bclan.me/optout§r to opt out."

    @EventHandler(priority = EventPriority.MONITOR)
    fun onJoin(e: PlayerJoinEvent) {
        val player = e.player
        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            player.sendMessage(notice)
        }, 1L)
    }
}
