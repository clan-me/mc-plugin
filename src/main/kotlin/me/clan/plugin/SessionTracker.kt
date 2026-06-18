package me.clan.plugin

import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class SessionTracker : Listener {

    // Players currently online: UUID -> (name, joinTime, isNewPlayer)
    private val activeSessions = ConcurrentHashMap<UUID, Triple<String, Instant, Boolean>>()

    // Completed sessions since last heartbeat flush
    private val completedSessions = ConcurrentHashMap.newKeySet<SessionInfo>()

    // UUIDs seen on this server (seeded from ingest API on startup; grows as players join)
    private val knownUuids = ConcurrentHashMap.newKeySet<UUID>()

    /** Called on startup with UUID list fetched from the ingest API. */
    fun seedKnownUuids(uuids: Collection<UUID>) = knownUuids.addAll(uuids)

    @EventHandler(priority = EventPriority.MONITOR)
    fun onJoin(e: PlayerJoinEvent) {
        val uuid = e.player.uniqueId
        // add() returns true when the UUID is new (wasn't in the set before)
        val isNew = knownUuids.add(uuid)
        activeSessions[uuid] = Triple(e.player.name, Instant.now(), isNew)
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onQuit(e: PlayerQuitEvent) {
        val uuid = e.player.uniqueId
        activeSessions.remove(uuid)?.let { (name, joinTime, isNew) ->
            val leftAt = Instant.now()
            completedSessions.add(SessionInfo(
                uuid = uuid.toString(),
                name = name,
                joined_at = joinTime.toString(),
                left_at = leftAt.toString(),
                duration_s = (leftAt.epochSecond - joinTime.epochSecond).toInt().coerceAtLeast(0),
                is_new_player = isNew
            ))
        }
    }

    /**
     * Returns all completed sessions + all currently active sessions (so ingest can
     * update last_seen). Clears the completed queue.
     */
    fun flushSessions(): List<SessionInfo> {
        val result = mutableListOf<SessionInfo>()

        // Drain completed (left) sessions atomically — avoids a race where a PlayerQuitEvent
        // adds to completedSessions between toList() and clear(), silently dropping the session.
        val iter = completedSessions.iterator()
        while (iter.hasNext()) {
            result.add(iter.next())
            iter.remove()
        }

        // Active sessions — included every heartbeat with left_at = null
        activeSessions.forEach { (uuid, triple) ->
            val (name, joinTime, isNew) = triple
            result.add(SessionInfo(
                uuid = uuid.toString(),
                name = name,
                joined_at = joinTime.toString(),
                left_at = null,
                duration_s = null,
                is_new_player = isNew
            ))
        }

        return result
    }
}
