package io.antiguard.check;

import io.antiguard.action.ActionHandler;
import io.antiguard.config.PluginConfig;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.potion.PotionEffectType;

/**
 * Speed check — flags horizontal movement significantly faster than the
 * fastest a legitimate player can move.
 *
 * <p>Legit baseline: walking ~4.3 b/s, sprinting ~5.6 b/s. Speed I jr +
 * adds ~20% per level, Speed II +40% over sprint. We compute the expected
 * max from the player's active effects plus sprint state and a configured
 * margin, then compare the sampled blocks/tick movement.</p>
 */
public final class SpeedCheck implements Check {

    private final CheckManager manager;
    private final PluginConfig cfg;
    private final ActionHandler actionHandler;

    public SpeedCheck(CheckManager manager, PluginConfig cfg, ActionHandler actionHandler) {
        this.manager = manager;
        this.cfg = cfg;
        this.actionHandler = actionHandler;
    }

    @Override public String name() { return "Speed"; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        if (p.isFlying() || p.isGliding() || p.isInsideVehicle()) return;
        if (p.isInWater() || p.isInLava()) return;

        PlayerData pd = manager.data(p);
        pd.onMove(e.getTo());

        // Need two movement samples to compute a speed.
        if (pd.previous() == null || pd.current() == null) return;

        // Per-tick horizontal distance, converted to blocks/second (20 t/s).
        double bps = pd.horizontalSpeed() * 20.0;

        double maxBps = maxLegitSpeed(p);
        double margin = cfg.speedExcessMargin();
        double threshold = maxBps + margin;

        if (bps > threshold) {
            pd.setLastViolationNanos(System.nanoTime());
            log(actionHandler, p, "warning",
                    String.format("%.2f b/s > %.2f (threshold)", bps, threshold));
        }
    }

    /**
     * Estimate a legitimate player's max speed in b/s from their effects.
     * Base: walk ~4.3; sprint x1.3; Speed effect +20% per level over sprint.
     * With jump boost, a player can carry extra horizontal motion — cap
     * the allowance so it doesn't produce false positives.
     */
    private double maxLegitSpeed(Player p) {
        double base = 4.3;
        if (p.isSprinting()) base = 5.6;

        int speedLevel = getEffectLevel(p, PotionEffectType.SPEED);
        if (speedLevel > 0) {
            base *= (1.0 + 0.2 * speedLevel);
        }
        // Jump Boost adds kinetic launch; give a modest headroom.
        if (hasEffect(p, PotionEffectType.JUMP)) {
            base += 0.6;
        }
        return base;
    }

    private int getEffectLevel(Player p, PotionEffectType type) {
        var effect = p.getPotionEffect(type);
        return effect == null ? 0 : effect.getAmplifier() + 1;
    }

    private boolean hasEffect(Player p, PotionEffectType type) {
        return p.hasPotionEffect(type);
    }
}
