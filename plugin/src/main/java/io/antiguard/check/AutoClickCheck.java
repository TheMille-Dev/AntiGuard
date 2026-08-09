package io.antiguard.check;

import io.antiguard.action.ActionHandler;
import io.antiguard.config.PluginConfig;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.ArrayDeque;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AutoClick check — flags inhuman click patterns.
 *
 * <p>Research (FairPlay, IceLater) is clear: <b>CPS alone is not enough</b>.
 * This check combines:
 *  <ul>
 *    <li><b>CPS</b> — clicks per second over a configurable cap
 *        (default 16; humans rarely exceed ~12-14 sustained).</li>
 *    <li><b>Interval stability</b> — the standard deviation of click
 *        intervals. A real human has noisy intervals; an autoclicker is
 *        artificially regular. We flag when CPS is high AND the intervals
 *        are suspiciously consistent.</li>
 *  </ul>
 */
public final class AutoClickCheck implements Check {

    private final PluginConfig cfg;
    private final ActionHandler actionHandler;

    private final ConcurrentHashMap<UUID, ArrayDeque<Long>> clicks = new ConcurrentHashMap<>();

    // Defaults (overridable via config later).
    private static final double MAX_CPS = 16.0;
    private static final long CPS_WINDOW_MS = 1000;
    private static final double MAX_STABILITY = 25.0; // max stddev of intervals (ms)

    public AutoClickCheck(CheckManager manager, PluginConfig cfg, ActionHandler actionHandler) {
        this.cfg = cfg;
        this.actionHandler = actionHandler;
    }

    @Override public String name() { return "AutoClick"; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onClick(PlayerInteractEvent e) {
        if (e.getAction() != Action.LEFT_CLICK_AIR && e.getAction() != Action.LEFT_CLICK_BLOCK) return;
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;

        // Ignore interactions that are really block placement/use, not clicks.
        if (e.getAction() == Action.LEFT_CLICK_BLOCK && (e.getItem() == null
                || !e.getItem().getType().isItem() || e.getItem().getType() == Material.AIR)) return;

        long now = System.nanoTime();
        var q = clicks.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
        q.addLast(now);
        long cutoff = now - CPS_WINDOW_MS * 1_000_000L;
        while (!q.isEmpty() && q.peekFirst() < cutoff) q.pollFirst();

        int size = q.size();
        if (size < 8) return; // need enough samples to be meaningful

        double cps = size * 1000.0 / CPS_WINDOW_MS;
        if (cps < MAX_CPS) return;

        // Interval standard deviation (ms).
        long[] arr = new long[q.size()];
        int idx = 0;
        long prev = 0; boolean first = true;
        double sum = 0, n = 0;
        for (long t : q) {
            if (!first) {
                double iv = (t - prev) / 1_000_000.0;
                sum += iv; n++;
            }
            prev = t; first = false;
        }
        double mean = n == 0 ? 0 : sum / n;
        double var = 0;
        prev = 0; first = true;
        for (long t : q) {
            if (!first) {
                double iv = (t - prev) / 1_000_000.0;
                var += (iv - mean) * (iv - mean);
            }
            prev = t; first = false;
        }
        double stddev = n == 0 ? 0 : Math.sqrt(var / n);

        if (stddev < MAX_STABILITY) {
            log(actionHandler, p, "warning",
                    String.format("cps=%.1f intervals stable stddev=%.0fms", cps, stddev));
        }
    }
}
