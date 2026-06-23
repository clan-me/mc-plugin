# plugin — Claude guidance

Paper plugin patterns. Read alongside the root `CLAUDE.md`.

## Build

```bash
# Paper JAR (default)
cd plugin && .\gradlew.bat build
# Output: build/libs/clanme-plugin-paper-1.4.0.jar

# Spigot JAR
cd plugin && .\gradlew.bat build -Ptarget=spigot
# Output: build/libs/clanme-plugin-spigot-1.4.0.jar
```

Note: `build/libs/clanme-plugin-1.4.0.jar` (thin, ~89KB) also appears as a side-artifact of Gradle's `jar` task. Ignore it — distribute the fat JARs above.

First run downloads Gradle 8.8 + Kotlin compiler (~150MB, cached). Copy JAR to server's `plugins/` folder and restart.

## Source structure

```
src/
  main/kotlin/me/clan/plugin/    ← 9 shared files (all platforms)
  paper/kotlin/me/clan/plugin/   ← 3 Paper-specific files (Adventure API, AsyncChatEvent)
  spigot/kotlin/me/clan/plugin/  ← 3 Spigot equivalents (§-colour codes, AsyncPlayerChatEvent)
```

The `build.gradle.kts` `buildTarget` property (`paper` default, `spigot` via `-Ptarget=spigot`) selects which platform source dir is added alongside `src/main/kotlin`. Never put platform-specific APIs in `src/main/kotlin`.

**Spigot vs Paper differences:**
- `ChatTracker`: `AsyncChatEvent` (Paper) vs `AsyncPlayerChatEvent` (Spigot)
- `JoinNoticeListener`: Adventure `Component` with clickable link (Paper) vs plain `player.sendMessage()` with §-codes (Spigot)
- `InGameAlertManager`: Adventure `NamedTextColor` (Paper) vs `§c/§6/§a/§e` prefix strings (Spigot)
- MSPT: null on Spigot (`getAverageTickTime()` is Paper-only); TPS works on both. `MetricsCollector.getTps()` tries the Bukkit `getTPS()` API first, then falls back to the NMS `MinecraftServer.recentTps` field (reflection, walks the class hierarchy) for older Spigot builds that predate the API. There is no NMS fallback for MSPT — it stays Paper-exclusive. The Paper-vs-Spigot data difference (MSPT only) is documented for users in the `supported-server-software` Help Center article.

## Versioning

Current version: **1.4.0** (in `plugin/build.gradle.kts` and the JAR filename in this file).

Bump the version whenever you change plugin behaviour — before building:
- **Minor** (`1.x.0`): new feature or new data sent in the heartbeat payload
- **Patch** (`1.3.x`): bug fix, performance improvement, or config/logging change

Update both `version` in `build.gradle.kts` and the JAR filename reference above.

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
| `MetricsCollector.kt` | **Two-phase collection.** `collectSyncSnapshot()` must run on the main thread — calls `Bukkit.getWorlds()`, `world.entityCount`, `world.loadedChunks.size`, `world.players`, `Bukkit.getOnlinePlayers()`; returns `SyncSnapshot`. `collectServerMetrics(snapshot)` is async-safe — reads memory/GC/TPS/MSPT directly, then overlays spark enrichment (TPS/MSPT/CPU/percentiles) if `SparkBridge` is provided; builds `ServerMetrics`. `collectPlugins()` only when `expose_plugins: true`. Never call `collectSyncSnapshot()` off the main thread. |
| `SparkBridge.kt` | **Only file allowed to import `me.lucko.spark.api.*`**. Constructed only when `server.pluginManager.getPlugin("spark") != null` (in `ClanMePlugin`). `collect()` returns `SparkMetrics?` (null on any error). Wraps all spark calls in `try/catch Throwable` so a spark version mismatch or API error is silently swallowed. Fields: `tps1m/5m/15m` (capped at 20.0), `msptMean`, `msptP95`, `msptP99`, `cpuSystemPercent` (0–100). |
| `SessionTracker.kt` | Listener for `PlayerJoinEvent`/`PlayerQuitEvent`. Active sessions in `ConcurrentHashMap<UUID, Triple<String, Instant, Boolean>>`. `flushSessions()` drains `completedSessions` via iterator removal (not `toList()+clear()` — the iterator approach is atomic per-element, eliminating a race where a quit event between the two calls would silently drop that session). `knownUuids` detects first-ever join (`is_new_player`). |
| `DeathTracker.kt` | `PlayerDeathEvent` (ignoreCancelled). `AtomicInteger` for deaths + pvpKills. `flushCounts()` resets and returns both. |
| `ChatTracker.kt` | `AsyncChatEvent` (Paper 1.19+ modern API). `AtomicInteger` counter. `flushCount()` resets and returns. |
| `InGameAlertManager.kt` | Broadcasts `InGameAlert` messages returned in the heartbeat response to online ops via `Bukkit.getScheduler().runTask()` (main thread). Alert evaluation and cooldowns are server-side; plugin only delivers. |
| `HeartbeatClient.kt` | POSTs JSON payload. 2-attempt retry with 5s delay. `LinkedBlockingDeque<String>(10)` buffer for failed payloads. 401 skips retry. Returns `List<InGameAlert>` parsed from response body. |
| `HeartbeatTask.kt` | `BukkitRunnable`. Runs async every `intervalS` seconds (first fire 1s after enable). **Pattern:** dispatches a `CompletableFuture<SyncSnapshot>` via `Bukkit.getScheduler().runTask()` with a 2s timeout to collect main-thread data first; then builds payload and calls `client.send()` + `alertManager.broadcastAlerts()` on the async thread. `startup_timestamp` only non-null on first heartbeat (restart detection). |
| `UpdateChecker.kt` | No-op until `modrinthProjectId` is set. Daemon thread, fails silently. |

## Config (`plugins/clan_me/config.yml`)

```yaml
plugin_token: "YOUR_PLUGIN_TOKEN_HERE"
heartbeat_interval_s: 60        # clamped 30–120
expose_plugins: true
in_game_alerts:
  enabled: true                  # master on/off; thresholds are set in the clan.me dashboard
ingest_url: ""                   # defaults to https://ingest.clan.me/api/v1/ingest/heartbeat
```

`saveDefaultConfig()` only creates config if absent. If a field is added, owners must delete their config or add it manually. For local testing, set `ingest_url: "http://localhost:3001/api/v1/ingest/heartbeat"`.

## `serverConfigSchema` field names

The Kotlin `ServerConfig` serialisation uses: `pvp` (not `pvp_enabled`), `default_game_mode` (not `game_mode`), and includes `simulation_distance`. The ingest Zod schema must match these exactly.
