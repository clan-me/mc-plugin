package me.clan.plugin

import org.bukkit.configuration.file.YamlConfiguration
import java.io.File

/**
 * Detects whether this server sits behind a BungeeCord or Velocity proxy, so
 * the heartbeat can report `behind_proxy` and the site can render
 * `online-mode=false` as "Via proxy" instead of an alarming "cracked server"
 * warning — ip-forwarding legitimately requires online-mode off.
 *
 * Both spigot.yml and config/paper-global.yml are plain YAML files readable
 * via the same Bukkit API on Paper and Spigot alike, so this needs no
 * per-platform (src/paper vs src/spigot) split.
 */
object ProxyDetector {
    fun detect(dataFolder: File): Boolean = try {
        // dataFolder is plugins/clan_me — its grandparent is the server root.
        val root = dataFolder.parentFile.parentFile
        val bungee = File(root, "spigot.yml").let {
            it.isFile && YamlConfiguration.loadConfiguration(it).getBoolean("settings.bungeecord", false)
        }
        val velocity = File(root, "config/paper-global.yml").let {
            it.isFile && YamlConfiguration.loadConfiguration(it).getBoolean("proxies.velocity.enabled", false)
        }
        bungee || velocity
    } catch (_: Throwable) {
        false
    }
}
