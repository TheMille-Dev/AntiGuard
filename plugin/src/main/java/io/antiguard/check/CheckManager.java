package io.antiguard.check;

import io.antiguard.AntiGuardPlugin;
import io.antiguard.action.ActionHandler;
import io.antiguard.config.PluginConfig;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Owns per-player data and the checks. Registers all event listeners and
 * runs a periodic task that decays stale violation counts.
 */
public final class CheckManager implements Listener {

    private final AntiGuardPlugin plugin;
    private final PluginConfig cfg;
    private final ActionHandler actionHandler;

    private final Map<UUID, PlayerData> data = new ConcurrentHashMap<>();
    private final java.util.List<Check> checks = new java.util.ArrayList<>();
    private int sweepTask = -1;

    public CheckManager(AntiGuardPlugin plugin, PluginConfig cfg, ActionHandler actionHandler) {
        this.plugin = plugin;
        this.cfg = cfg;
        this.actionHandler = actionHandler;
    }

    public void enable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);

        checks.clear();
        checks.add(new FlyCheck(this, cfg, actionHandler));
        checks.add(new SpeedCheck(this, cfg, actionHandler));
        checks.add(new ReachCheck(this, cfg, actionHandler));
        if (cfg.noSwingEnabled()) checks.add(new NoSwingCheck(this, cfg, actionHandler));
        if (cfg.killAuraEnabled()) checks.add(new KillAuraCheck(this, cfg, actionHandler));
        if (cfg.autoClickEnabled()) checks.add(new AutoClickCheck(this, cfg, actionHandler));
        if (cfg.noFallEnabled()) checks.add(new NoFallCheck(this, cfg, actionHandler));
        if (cfg.fastBreakEnabled()) checks.add(new FastBreakCheck(this, cfg, actionHandler));

        for (Check c : checks) {
            plugin.getServer().getPluginManager().registerEvents(c, plugin);
        }

        // Every 5 minutes, sweep stale (already-reset) player data safely.
        sweepTask = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::sweep, 20L * 60L * 5L, 20L * 60L * 5L).getTaskId();
    }

    public void disable() {
        if (sweepTask != -1) {
            Bukkit.getScheduler().cancelTask(sweepTask);
        }
        for (Check c : checks) c.disable();
    }

    public PlayerData data(UUID uuid) {
        return data.get(uuid);
    }

    public PlayerData data(Player p) {
        return data.computeIfAbsent(p.getUniqueId(), u -> new PlayerData(u, p.getName()));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        data.put(e.getPlayer().getUniqueId(), new PlayerData(e.getPlayer().getUniqueId(), e.getPlayer().getName()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        data.remove(e.getPlayer().getUniqueId());
    }

    private void sweep() {
        data.entrySet().removeIf(en -> {
            UUID uuid = en.getKey();
            Player p = Bukkit.getPlayer(uuid);
            return p == null || !p.isOnline();
        });
    }
}
