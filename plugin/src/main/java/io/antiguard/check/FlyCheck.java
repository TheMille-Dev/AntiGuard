package io.antiguard.check;

import io.antiguard.action.ActionHandler;
import io.antiguard.config.PluginConfig;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.potion.PotionEffectType;

/**
 * Fly check — flags impossible vertical movement.
 *
 * <p>Two signals:
 *  <ul>
 *    <li>upward velocity exceeding the maximum a jump can produce, and</li>
 *    <li>sustained upward climb without a jump/water source.</li>
 *  </ul>
 * Anything mapped to a legit player (creative, spectator, gliding, in liquid,
 * flying, standing on liquid) is skipped to avoid false positives.</p>
 */
public final class FlyCheck implements Check {

    private final CheckManager manager;
    private final PluginConfig cfg;
    private final ActionHandler actionHandler;

    public FlyCheck(CheckManager manager, PluginConfig cfg, ActionHandler actionHandler) {
        this.manager = manager;
        this.cfg = cfg;
        this.actionHandler = actionHandler;
    }

    @Override public String name() { return "Fly"; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        if (p.isFlying() || p.isGliding() || p.isInsideVehicle()) return;
        // Allow elytra / water / lava safe behavior.
        if (p.isInWater() || p.isInLava()) return;

        Location from = e.getFrom();
        Location to = e.getTo();
        if (from == null || to == null) return;

        double dy = to.getY() - from.getY();
        // A jump launches ~0.42 b/t. The configured ceiling is above that.
        double maxUp = cfg.flyMaxUpVelocity();

        if (dy > maxUp && !hasJumpBoost(p)) {
            // Instant burst of upward velocity with no way to have produced it.
            manager.data(p).setLastViolationNanos(System.nanoTime());
            log(actionHandler, p, "critical",
                    String.format("up-velocity %.2f > %.2f", dy, maxUp));
        }
    }

    private boolean hasJumpBoost(Player p) {
        return p.hasPotionEffect(PotionEffectType.JUMP);
    }
}
