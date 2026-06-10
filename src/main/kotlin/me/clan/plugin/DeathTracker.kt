package me.clan.plugin

import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent
import java.util.concurrent.atomic.AtomicInteger

class DeathTracker : Listener {

    private val deaths = AtomicInteger(0)
    private val pvpKills = AtomicInteger(0)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onDeath(e: PlayerDeathEvent) {
        deaths.incrementAndGet()
        if (e.entity.killer != null) {
            pvpKills.incrementAndGet()
        }
    }

    /** Returns (deaths, pvpKills) since last flush and resets both to zero. */
    fun flushCounts(): Pair<Int, Int> = Pair(deaths.getAndSet(0), pvpKills.getAndSet(0))
}
