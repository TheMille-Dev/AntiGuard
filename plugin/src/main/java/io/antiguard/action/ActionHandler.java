package io.antiguard.action;

import io.antiguard.AntiGuardPlugin;
import io.antiguard.config.PluginConfig;
import io.antiguard.report.Reporter;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Central point for handling a positive detection.
 *
 * Each check calls {@link #flag}. This class:
 *  <ol>
 *    <li>increments the player's violation count for that check,</li>
 *    <li>when VL reaches {@code vl-to-flag}, treats it as a confirmed flag:</li>
 *    <li>reports it to the API, broadcasts an alert, and optionally punishes.</li>
 *  </ol>
 */
public final class ActionHandler {

    private final AntiGuardPlugin plugin;
    private final Reporter reporter;
    private final PluginConfig cfg;

    private final Map<UUID, Map<String, Integer>> violations = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> totalFlags = new ConcurrentHashMap<>();

    public ActionHandler(AntiGuardPlugin plugin, Reporter reporter, PluginConfig cfg) {
        this.plugin = plugin;
        this.reporter = reporter;
        this.cfg = cfg;
    }

    /**
     * A check detected a violation.
     *
     * @param player  the offending player
     * @param check   check name, e.g. "Fly", "Speed", "Reach"
     * @param level   "info" | "warning" | "critical"
     * @param detail  human-readable detail captured for evidence
     */
    public void flag(Player player, String check, String level, String detail) {
        int vl = violations
                .computeIfAbsent(player.getUniqueId(), k -> new ConcurrentHashMap<>())
                .merge(check, 1, Integer::sum);

        if (vl >= cfg.vlToFlag()) {
            violations.get(player.getUniqueId()).put(check, 0); // reset this check's VL
            onConfirmedFlag(player, check, level, detail);
        } else {
            maybeReset(player.getUniqueId(), check);
        }
    }

    private void maybeReset(UUID uuid, String check) {
        // Simple freshness guard: no per-check timer here; reset is handled
        // by the CheckManager's periodic sweep.
    }

    private void onConfirmedFlag(Player player, String check, String level, String detail) {
        int total = totalFlags.merge(player.getUniqueId(), 1, Integer::sum);

        if (cfg.alertsEnabled()) {
            String msg = ChatColor.translateAlternateColorCodes('&',
                    cfg.alertPrefix() + "&c" + player.getName()
                            + " &7flagged &f" + check
                            + " &7(" + level + ") &7[" + total + "]" + "&7 — " + detail);
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.hasPermission("antiguard.alerts")) {
                    p.sendMessage(msg);
                }
            }
            plugin.getLogger().info(ChatColor.stripColor(msg));
        }

        // Report to API (off-thread handled inside Reporter).
        reporter.report(player.getUniqueId().toString(), player.getName(), check, level, detail);

        // Auto-punish once threshold is reached.
        int limit = cfg.autoBanAfterFlags();
        if (limit > 0 && total >= limit) {
            punish(player, check, total);
        }
    }

    private void punish(Player player, String check, int total) {
        String raw = cfg.punishReason()
                .replace("%player%", player.getName())
                .replace("%check%", check)
                .replace("%vl%", String.valueOf(total));
        String reason = ChatColor.translateAlternateColorCodes('&', raw);

        String action = cfg.autoAction().toLowerCase();
        plugin.getLogger().warning("AntiGuard " + action + " " + player.getName() + " (" + check + ")");
        switch (action) {
            case "kick" -> Bukkit.getScheduler().runTask(plugin, () -> player.kickPlayer(reason));
            case "ban" -> Bukkit.getScheduler().runTask(plugin, () -> {
                player.kickPlayer(reason);
                Bukkit.getBanList(org.bukkit.BanList.Type.NAME).addBan(
                        player.getName(), reason, null, "AntiGuard");
            });
            default -> { /* misconfigured; do nothing */ }
        }
    }

    /** Called periodically to decay stale violation counts. */
    public void sweep() {
        // nothing time-based per check in this minimal build; kept for API stability
    }
}
