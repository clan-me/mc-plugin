package me.clan.plugin

import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.AsyncPlayerChatEvent
import java.util.concurrent.atomic.AtomicInteger

class ChatTracker : Listener {

    private val messages = AtomicInteger(0)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onChat(e: AsyncPlayerChatEvent) {
        messages.incrementAndGet()
    }

    /** Returns message count since last flush and resets to zero. */
    fun flushCount(): Int = messages.getAndSet(0)
}
