# plugin — Claude guidance

Paper plugin patterns. Read alongside the root `CLAUDE.md`.

## Build

```bash
# Windows
cd plugin && .\gradlew.bat build

# Mac/Linux
cd plugin && ./gradlew build
```

Output: `plugin/build/libs/clanme-plugin-1.0.0.jar`. First run downloads Gradle 8.8 + Kotlin compiler (~150MB, cached). Copy JAR to server's `plugins/` folder and `/reload confirm` or restart.

## Key constraints

- **No `relocate()` in Shadow JAR.** Shadow 8.1.1's ASM can't process Java 21 class files (version 65) during relocation. Never add `relocate()` calls.
- **Java 22 compiling to Java 21 bytecode** (`sourceCompatibility`/`targetCompatibility = VERSION_21`). Do NOT use `kotlin { jvmToolchain(N) }` — requires exact JDK N installed.
- HTTP via `java.net.http.HttpClient` (Java 11+, no extra dependency).
- All Paper-specific calls in `try/catch Throwable`.

## Source files (`plugin/src/main/kotlin/me/clan/plugin/`)

| File | Role |
|---|---|
| `ClanMePlugin.kt` | Main class. Registers `JoinNoticeListener` **first** (before token check — notice must fire even on unconfigured servers), then validates token (early return if blank/placeholder), constructs components, starts `HeartbeatTask`. |
| `JoinNoticeListener.kt` | Fires on every `PlayerJoinEvent` (1-tick delay): Adventure API privacy notice with clickable link to `/optout`. Registered unconditionally before plugin-token early-return. |
| `Payload.kt` | `@Serializable` data classes: `HeartbeatPayload`, `ServerMetrics`, `ServerConfig`, `PlayerInfo`, `PluginInfo`, `SessionInfo`. Response types: `HeartbeatResponse`, `InGameAlert`. `SCHEMA_VERSION = 1`. |
| `MetricsCollector.kt` | `collectServerMetrics()` — memory from `Runtime`, TPS via `Bukkit.getServer().tps`, MSPT via reflection on `getAverageTickTime()`, GC pressure delta via `ManagementFactory`, entity/chunk counts per world. `collectPlayers()` — full player list. `collectPlugins()` — only when `expose_plugins: true`. |
| `SessionTracker.kt` | Listener for `PlayerJoinEvent`/`PlayerQuitEvent`. Active sessions in `ConcurrentHashMap<UUID, Triple<String, Instant, Boolean>>`. `flushSessions()` returns completed + in-progress and clears the completed queue. `knownUuids` detects first-ever join (`is_new_player`). |
| `DeathTracker.kt` | `PlayerDeathEvent` (ignoreCancelled). `AtomicInteger` for deaths + pvpKills. `flushCounts()` resets and returns both. |
| `ChatTracker.kt` | `AsyncChatEvent` (Paper 1.19+ modern API). `AtomicInteger` counter. `flushCount()` resets and returns. |
| `InGameAlertManager.kt` | Broadcasts `InGameAlert` messages returned in the heartbeat response to online ops via `Bukkit.getScheduler().runTask()` (main thread). Alert evaluation and cooldowns are server-side; plugin only delivers. |
| `HeartbeatClient.kt` | POSTs JSON payload. 2-attempt retry with 5s delay. `LinkedBlockingDeque<String>(10)` buffer for failed payloads. 401 skips retry. Returns `List<InGameAlert>` parsed from response body. |
| `HeartbeatTask.kt` | `BukkitRunnable`. Runs async every `intervalS` seconds (first fire 1s after enable). Collects metrics, flushes trackers, calls `client.send()`, then `alertManager.broadcastAlerts()` with the response. `startup_timestamp` only non-null on first heartbeat (restart detection). |
| `UpdateChecker.kt` | No-op until `modrinthProjectId` is set. Daemon thread, fails silently. |

## Config (`plugins/clan_me/config.yml`)

```yaml
plugin_token: "YOUR_PLUGIN_TOKEN_HERE"
heartbeat_interval_s: 60        # clamped 30–120
expose_plugins: false
in_game_alerts:
  enabled: true                  # master on/off; thresholds are set in the clan.me dashboard
ingest_url: ""                   # defaults to https://ingest.clan.me/api/v1/ingest/heartbeat
```

`saveDefaultConfig()` only creates config if absent. If a field is added, owners must delete their config or add it manually. For local testing, set `ingest_url: "http://localhost:3001/api/v1/ingest/heartbeat"`.

## `serverConfigSchema` field names

The Kotlin `ServerConfig` serialisation uses: `pvp` (not `pvp_enabled`), `default_game_mode` (not `game_mode`), and includes `simulation_distance`. The ingest Zod schema must match these exactly.
