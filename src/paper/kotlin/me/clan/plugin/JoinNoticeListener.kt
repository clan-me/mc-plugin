package me.clan.plugin

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent

/**
 * Sends a one-line privacy notice to each player on join informing them that
 * session data is forwarded to clan.me, with a clickable link to the opt-out page.
 */
class JoinNoticeListener(private val plugin: ClanMePlugin) : Listener {

    private val notice: Component = Component.empty()
        .append(Component.text("[clan.me] ", NamedTextColor.GRAY))
        .append(Component.text("Session data is sent to clan.me. ", NamedTextColor.GRAY))
        .append(
            Component.text("clan.me/optout")
                .color(NamedTextColor.AQUA)
                .decorate(TextDecoration.UNDERLINED)
                .clickEvent(ClickEvent.openUrl("https://clan.me/optout"))
                .hoverEvent(HoverEvent.showText(Component.text("Click to open the opt-out page")))
        )
        .append(Component.text(" to opt out.", NamedTextColor.GRAY))

    @EventHandler(priority = EventPriority.MONITOR)
    fun onJoin(e: PlayerJoinEvent) {
        val player = e.player
        // 1-tick delay so the notice appears after the server's join broadcast
        plugin.server.scheduler.runTaskLater(plugin, Runnable {
            player.sendMessage(notice)
        }, 1L)
    }
}
