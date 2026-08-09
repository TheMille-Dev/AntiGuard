package io.antiguard.check;

import io.antiguard.action.ActionHandler;
import io.antiguard.config.PluginConfig;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;

/**
 * NoSwing check — flags melee hits performed without the arm-swing packet.
 *
 * <p>Most kill-aura / click-autoclicker clients don't swing the arm. We
 * record the last swing time from {@link PlayerAnimationEvent} and flag a
 * melee hit that wasn't preceded by a swing within a short window.</p>
 *
 * <p>NOTE: this can false-positive with creative builders or ranged setups;
 * it is off unless {@code detection.noswing.enabled} is true.</p>
 */
public final class NoSwingCheck implements Check {

    private final CheckManager manager;
    private final PluginConfig cfg;
    private final ActionHandler actionHandler;

    // Window in which a swing must have occurred before a hit, in ms.
    private static final long SWING_WINDOW_MS = 1200;

    public NoSwingCheck(CheckManager manager, PluginConfig cfg, ActionHandler actionHandler) {
        this.manager = manager;
        this.cfg = cfg;
        this.actionHandler = actionHandler;
    }

    @Override public String name() { return "NoSwing"; }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAnimation(PlayerAnimationEvent e) {
        if (e.getAnimationType() == PlayerAnimationType.ARM_SWING) {
            manager.data(e.getPlayer()).registerSwing();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!cfg.noSwingEnabled()) return;
        if (!(e.getDamager() instanceof Player attacker)) return;
        if (!(e.getEntity() instanceof Player)) return; // only player-vs-player
        if (attacker.getGameMode() == GameMode.CREATIVE) return;

        PlayerData pd = manager.data(attacker);
        long sinceSwingNanos = System.nanoTime() - pd.lastSwingNanos();
        long sinceSwingMs = sinceSwingNanos / 1_000_000L;

        if (pd.lastSwingNanos() == 0 || sinceSwingMs > SWING_WINDOW_MS) {
            log(actionHandler, attacker, "info",
                    "hit with no arm-swing (" + sinceSwingMs + "ms since swing)");
        }
    }
}
