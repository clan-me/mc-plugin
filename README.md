# clan.me Analytics Plugin

The official plugin for [clan.me](https://clan.me) — a server analytics and discovery platform for Minecraft.

Install the plugin to unlock a full analytics dashboard for your server: TPS history, memory usage, player sessions, retention, entity counts, and more. Alerts are delivered to email, Discord webhooks, browser push notifications, and in-game.

## Requirements

- **Minecraft:** 1.21 or later
- **Platform:** Paper or Spigot (and forks: Purpur, etc.)
- **Java:** 21 or later

Folia, Fabric, and Forge are not supported.

## Installation

1. Download the correct JAR for your platform from the [Releases](../../releases) page or [Modrinth](https://modrinth.com/plugin/clanme):
   - `clanme-plugin-paper-x.x.x.jar` for Paper, Purpur, and Paper-based forks
   - `clanme-plugin-spigot-x.x.x.jar` for Spigot
2. Drop the JAR into your server's `plugins/` folder.
3. Restart the server. A config file is created at `plugins/clan_me/config.yml`.
4. Get your plugin token from your [clan.me dashboard](https://clan.me/dashboard) under **Settings → Plugin & API**.
5. Paste the token into `config.yml` and restart again.

```yaml
plugin_token: "paste-your-token-here"
```

Your server will appear as **connected** in the dashboard within one minute.

## Configuration

Full `config.yml` reference:

```yaml
plugin_token: "YOUR_PLUGIN_TOKEN_HERE"

# How often to send a heartbeat (seconds). Clamped to 30–120.
heartbeat_interval_s: 60

# Include the list of installed plugins in the heartbeat payload.
expose_plugins: true

# In-game alert delivery (channel can also be toggled per server in the dashboard).
in_game_alerts:
  enabled: true

# Override the ingest endpoint. Leave blank to use the default.
ingest_url: ""
```

Changes to `config.yml` take effect after a server restart.

## What data is collected

Each heartbeat sends:

- **Performance:** TPS (1m/5m/15m), MSPT, JVM heap usage, GC pressure
- **World:** entity count per world, loaded chunk count
- **Players:** online player list (UUID + name), player sessions (join/quit times), death count, chat message rate
- **Server:** plugin list (if enabled), game mode, PvP, view distance, online mode, Minecraft version
- **Plugin:** version, heartbeat interval, schema version

Player data is subject to the [clan.me privacy policy](https://clan.me/privacy). Players can opt out at any time via [clan.me/optout](https://clan.me/optout).

## Alerts

The plugin delivers in-game alerts to online server operators when thresholds are breached (TPS drop, memory pressure, entity spike, etc.). Alert types and thresholds are configured in the clan.me dashboard under **Settings → Alerts** — no config file changes needed.

## Building from source

Requires JDK 21.

```bash
# Paper JAR
./gradlew build
# Output: build/libs/clanme-plugin-paper-x.x.x.jar

# Spigot JAR
./gradlew build -Ptarget=spigot
# Output: build/libs/clanme-plugin-spigot-x.x.x.jar
```

On Windows use `.\gradlew.bat` instead of `./gradlew`.

## License

MIT — see [LICENSE](LICENSE).
