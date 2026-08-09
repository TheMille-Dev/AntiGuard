package io.antiguard.action;

import io.antiguard.AntiGuardPlugin;
import io.antiguard.config.PluginConfig;
import io.antiguard.db.Database;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Central point for handling a positive detection.
 *
 * <p>Each check calls {@link #flag}. This class:
 *  <ol>
 *    <li>increments the player's violation count for that check,</li>
 *    <li>when VL reaches {@code vl-to-flag}, treats it as a confirmed flag:
 *        persists it to the SQLite database, broadcasts an alert, and
 *        optionally kicks/bans (each also recorded to the DB),</li>
 *    <li>decays stale VL so brief spikes don't accumulate into a ban.</li>
 *  </ol></p>
 */
public final class ActionHandler {

    private final AntiGuardPlugin plugin;
    private final Database db;
    private final PluginConfig cfg;

    private final Map<UUID, Map<String, Integer>> violations = new ConcurrentHashMap<>();

    public ActionHandler(AntiGuardPlugin plugin, Database db) {
        this.plugin = plugin;
        this.db = db;
        this.cfg = plugin.configStore();
    }

    /**
     * A check detected a violation.
     *
     * @param player the offending player
     * @param check  check name, e.g. "Fly", "Speed", "Reach"
     * @param level  "info" | "warning" | "critical"
     * @param detail human-readable detail captured for evidence
     */
    public void flag(Player player, String check, String level, String detail) {
        int vl = violations
                .computeIfAbsent(player.getUniqueId(), k -> new ConcurrentHashMap<>())
                .merge(check, 1, Integer::sum);

        if (vl >= cfg.vlToFlag()) {
            violations.get(player.getUniqueId()).put(check, 0); // reset this check's VL after confirming
            onConfirmedFlag(player, check, level, detail);
        }
    }

    private void onConfirmedFlag(Player player, String check, String level, String detail) {
        String world = "";
        try { world = player.getLocation().getWorld().getName(); } catch (Exception ignored) { }

        // Persist the flag to the database (this is the primary record).
        db.addFlag(player.getName(), player.getUniqueId().toString(), check, level, detail, world);

        if (cfg.alertsEnabled()) {
            String msg = ChatColor.translateAlternateColorCodes('&',
                    cfg.alertPrefix() + "&c" + player.getName()
                            + " &7flagged &f" + check
                            + " &7(" + level + ")" + " &7— " + detail);
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.hasPermission("antiguard.alerts")) p.sendMessage(msg);
            }
            plugin.getLogger().info(ChatColor.stripColor(msg));
        }

        // Auto-punish once the flag-count threshold is reached within a window.
        int autoBanAfter = cfg.autoBanAfterFlags();
        if (autoBanAfter > 0 && confirmedInWindow(player.getUniqueId(), autoBanAfter, 120_000L)) {
            punish(player, check);
        }
    }

    /** Rolling window of confirmed-flag timestamps per player. */
    private final Map<UUID, java.util.ArrayDeque<Long>> flagTimes = new ConcurrentHashMap<>();

    /** Record the timestamp and check whether >= threshold flags occurred in windowMs. */
    private boolean confirmedInWindow(UUID uuid, int threshold, long windowMs) {
        long now = System.currentTimeMillis();
        var q = flagTimes.computeIfAbsent(uuid, k -> new java.util.ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() > windowMs) q.pollFirst();
            q.addLast(now);
            return q.size() >= threshold;
        }
    }

    private void punish(Player player, String check) {
        String reason = ChatColor.translateAlternateColorCodes('&', cfg.punishReason()
                .replace("%player%", player.getName())
                .replace("%check%", check));

        String action = cfg.autoAction().toLowerCase();
        plugin.getLogger().warning("AntiGuard " + action + " " + player.getName() + " (" + check + ")");
        UUID uuid = player.getUniqueId();
        Bukkit.getScheduler().runTask(plugin, () -> {
            switch (action) {
                case "kick" -> {
                    player.kickPlayer(reason);
                    db.addKick(player.getName(), uuid.toString(), check, reason);
                }
                case "ban" -> {
                    player.kickPlayer(reason);
                    Bukkit.getBanList(org.bukkit.BanList.Type.NAME).addBan(player.getName(), reason, null, "AntiGuard");
                    db.addBan(player.getName(), uuid.toString(), check, reason, "active");
                }
                default -> { /* misconfigured; alert already sent */ }
            }
        });
    }

    /** Called on a fixed schedule to decay stale violation counts. */
    public void sweep() {
        long now = System.currentTimeMillis();
        for (UUID uuid : violations.keySet()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null || !p.isOnline()) continue; // sweep handles offline
            // Reset violation counters periodically so traffic-driven spikes decay.
            for (String check : violations.get(uuid).keySet()) {
                violations.get(uuid).put(check, 0);
            }
        }
    }

    /** Reverse an active ban by UUID (from the web UI). */
    public void liftBan(String uuid) {
        db.updateBanStatus(Long.parseLong(uuid), "lifted");
        // also remove from the Bukkit ban list if present
        try {
            Bukkit.getBanList(org.bukkit.BanList.Type.NAME).pardon(String.valueOf(uuid));
        } catch (Exception ignored) { }
    }
}