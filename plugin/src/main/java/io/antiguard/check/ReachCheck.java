package io.antiguard.check;

import io.antiguard.action.ActionHandler;
import io.antiguard.config.PluginConfig;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/**
 * Reach check — flags melee hits from further than a player can legitimately
 * attack. Vanilla survival reach is 3.0 blocks; a tiny epsilon is allowed.
 * Creative range (5.0) and projectiles are excluded.
 */
public final class ReachCheck implements Check {

    private final PluginConfig cfg;
    private final ActionHandler actionHandler;

    public ReachCheck(CheckManager manager, PluginConfig cfg, ActionHandler actionHandler) {
        this.cfg = cfg;
        this.actionHandler = actionHandler;
    }

    @Override public String name() { return "Reach"; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player attacker)) return;
        if (!(e.getEntity() instanceof Player victim)) return;

        if (attacker.getGameMode() == GameMode.CREATIVE) return;
        if (attacker.isGliding() || attacker.isInsideVehicle()) return;

        double maxReach = cfg.reachMax();
        double dist = distance3D(attacker.getLocation(),
                victim.getLocation().add(0, victim.getHeight() / 2.0, 0)) - entityRadius(victim);

        if (dist > maxReach) {
            log(actionHandler, attacker, "critical",
                    String.format("hit %.2f > %.2f (victim %s)", dist, maxReach, victim.getName()));
        }
    }

    private double distance3D(Location a, Location b) {
        if (a.getWorld() == null || !a.getWorld().equals(b.getWorld())) return Double.MAX_VALUE;
        double dx = a.getX() - b.getX();
        double dy = a.getY() - b.getY();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private double entityRadius(Entity e) {
        // Approximate the victim's hitbox radius so standing a bit "over the
        // block" edge doesn't false-positive. Players are ~0.3 blocks wide.
        return 0.3;
    }
}
