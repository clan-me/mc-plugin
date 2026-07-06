package me.clan.plugin

import kotlinx.serialization.Serializable

const val SCHEMA_VERSION = 1

@Serializable
data class HeartbeatResponse(
    val ok: Boolean = false,
    val in_game_alerts: List<InGameAlert> = emptyList()
)

@Serializable
data class InGameAlert(
    val type: String,
    val message: String,
    val color: String = "yellow"
)

@Serializable
data class HeartbeatPayload(
    val plugin_token: String,
    val schema_version: Int = SCHEMA_VERSION,
    val timestamp: String,
    val server_metrics: ServerMetrics,
    val players: List<PlayerInfo>,
    val plugins: List<PluginInfo>? = null,
    val sessions: List<SessionInfo>,
    val deaths: Int,
    val pvp_kills: Int,
    val chat_messages: Int,
    val startup_timestamp: String? = null
)

@Serializable
data class ServerMetrics(
    val tps_1m: Double? = null,
    val tps_5m: Double? = null,
    val tps_15m: Double? = null,
    val mspt: Double? = null,
    val memory_used_mb: Int,
    val memory_max_mb: Int,
    val entity_counts: Map<String, Int>,
    val chunk_counts: Map<String, Int>,
    val players_per_world: Map<String, Int>? = null,
    val gc_pressure_percent: Double? = null,
    val cpu_system_percent: Double? = null,
    val mspt_p95: Double? = null,
    val mspt_p99: Double? = null,
    val metrics_source: String? = null,
    val config: ServerConfig
)

@Serializable
data class ServerConfig(
    val difficulty: String,
    val pvp: Boolean,
    val default_game_mode: String,
    val view_distance: Int,
    val simulation_distance: Int,
    val online_mode: Boolean,
    // Added in v1.5.0 for BungeeCord/Velocity network support. Defaults to
    // false and SCHEMA_VERSION stays unchanged — encodeDefaults=true always
    // sends it, and the ingest's zod schema treats it as optional, so old and
    // new plugin/ingest combinations all validate fine.
    val behind_proxy: Boolean = false
)

@Serializable
data class PlayerInfo(
    val uuid: String,
    val name: String
)

@Serializable
data class PluginInfo(
    val name: String,
    val version: String
)

@Serializable
data class SessionInfo(
    val uuid: String,
    val name: String,
    val joined_at: String,
    val left_at: String? = null,
    val duration_s: Int? = null,
    val is_new_player: Boolean
)
