package io.antiguard.check;

import io.antiguard.action.ActionHandler;
import io.antiguard.config.PluginConfig;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * NoFall check — flags players avoiding fall damage while still moving as if
 * falling.
 *
 * <p>Signal: a player obtains a large fall distance (indicating they were
 * falling fast) but then lands with zero fall damage. Legit fall damage
 * is guaranteed beyond ~3 blocks, so a big fall that deals no damage while
 * no water/ladder/elytra/feather-falling explains it is a NoFall cheat.</p>
 *
 * <p>We track max fall distance per player from movement, then compare it
 * against the fall damage actually dealt on landing.</p>
 */
public final class NoFallCheck implements Check {

    private final PluginConfig cfg;
    private final ActionHandler actionHandler;
    private final ConcurrentHashMap<UUID, Double> fallDistance = new ConcurrentHashMap<>();

    public NoFallCheck(CheckManager manager, PluginConfig cfg, ActionHandler actionHandler) {
        this.cfg = cfg;
        this.actionHandler = actionHandler;
    }

    @Override public String name() { return "NoFall"; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        // Only meaningful while the player is airborne / not safe from fall.
        if (p.isOnGround() || p.isInWater() || p.isInLava() || p.isGliding()
                || p.isInsideVehicle() || p.hasPermission("antiguard.bypass.nofall")) {
            fallDistance.remove(p.getUniqueId());
            return;
        }
        // Track accumulated fall distance.
        fallDistance.merge(p.getUniqueId(), 0.0, (a, b) ->
                (e.getTo().getY() < e.getFrom().getY())
                        ? a + (e.getFrom().getY() - e.getTo().getY())
                        : a);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFallDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getCause() != EntityDamageEvent.DamageCause.FALL) return;
        Double dist = fallDistance.remove(p.getUniqueId());
        if (dist == null) return;

        double damage = e.getFinalDamage();
        // Feather Falling reduces damage; allow a window.
        double expected = expectedFallDamage(dist);
        boolean safe = p.isInWater() || p.isInLava() || p.isGliding();
        if (!safe && damage < expected * 0.3 && dist > 3) {
            log(actionHandler, p, "warning",
                    String.format("fell %.1f blocks took %.1f dmg (expected ~%.1f)", dist, damage, expected));
        }
    }

    private double expectedFallDamage(double blocks) {
        // Vanilla: damage = blocks - 3, roughly.
        return Math.max(0, blocks - 3.0);
    }
}
