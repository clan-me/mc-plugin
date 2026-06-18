package me.clan.plugin

import io.papermc.paper.event.player.AsyncChatEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import java.util.concurrent.atomic.AtomicInteger

class ChatTracker : Listener {

    private val messages = AtomicInteger(0)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onChat(e: AsyncChatEvent) {
        messages.incrementAndGet()
    }

    /** Returns message count since last flush and resets to zero. */
    fun flushCount(): Int = messages.getAndSet(0)
}
