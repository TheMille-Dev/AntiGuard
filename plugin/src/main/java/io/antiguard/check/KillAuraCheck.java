package io.antiguard.check;

import io.antiguard.action.ActionHandler;
import io.antiguard.config.PluginConfig;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * KillAura check — flags combat that a legitimate player cannot produce.
 *
 * <p>Two signals (research: ReducedX / MX use rotation analysis; Hydro-style
 * bases use attack-rate windows):</p>
 *  <ul>
 *    <li><b>Angle</b>: a player can only attack what their view direction
 *        points reasonably toward. Hitting a target far from the crosshair
 *        (cone validation) is a kill-aura tell.</li>
 *    <li><b>Multi-target rate</b>: hitting several distinct victims inside a
 *        very short window is a byproduct of aura clients locking onto / bpassing
 *        everyone nearby.</li>
 *  </ul>
 *
 * <p>Kept conservative to avoid false positives on fast PvP.</p>
 */
public final class KillAuraCheck implements Check {

    private final PluginConfig cfg;
    private final ActionHandler actionHandler;

    // How far (degrees) the victim can be from the attacker's crosshair.
    // Kept conservative; see config.yml (detection.killaura.max-angle).
    // (read dynamically from config, so no static constant needed)
    // Distinct victims hit within this window (ms) is suspicious.
    private static final long MULTI_WINDOW_MS = 500;
    private static final int MULTI_TARGETS = 3;

    // per-player: timestamp -> victim each attack
    private final ConcurrentHashMap<UUID, ArrayDeque<Hit>> hitLog = new ConcurrentHashMap<>();

    private record Hit(long time, String target) {}

    public KillAuraCheck(CheckManager manager, PluginConfig cfg, ActionHandler actionHandler) {
        this.cfg = cfg;
        this.actionHandler = actionHandler;
    }

    @Override public String name() { return "KillAura"; }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player attacker)) return;
        if (!(e.getEntity() instanceof Player victim)) return;
        if (attacker.getGameMode() == GameMode.CREATIVE || attacker.getGameMode() == GameMode.SPECTATOR) return;

        long now = System.currentTimeMillis();

        // --- Angle check (repeated off-crosshair hits) ---
        double angle = angleTo(attacker, victim);
        if (angle > cfg.killAuraMaxAngle()) {
            UUID id = attacker.getUniqueId();
            var stamps = hitLog.computeIfAbsent(id, k -> new ArrayDeque<>());
            stamps.addLast(new Hit(now, victim.getName()));
            prune(stamps, now, 2000);
            int nearMiss = 0;
            for (Hit h : stamps) { if (System.currentTimeMillis() - h.time() <= 2000) nearMiss++; }
            if (nearMiss >= 3) {
                log(actionHandler, attacker, "critical",
                        String.format("hit angle %.0f° (target=%s)", angle, victim.getName()));
                stamps.clear();
            }
        }

        // --- Multi-target rate ---
        UUID id = attacker.getUniqueId();
        var log = hitLog.computeIfAbsent(id, k -> new ArrayDeque<>());
        log.addLast(new Hit(now, victim.getName()));
        prune(log, now, MULTI_WINDOW_MS);
        int distinct = 0;
        var seen = new java.util.HashSet<String>();
        for (Hit h : log) if (seen.add(h.target())) distinct++;
        if (distinct >= MULTI_TARGETS) {
            log(actionHandler, attacker, "warning",
                    String.format("hit %d distinct targets in %dms", distinct, MULTI_WINDOW_MS));
            log.clear();
        }
    }

    private void prune(ArrayDeque<Hit> q, long now, long window) {
        while (!q.isEmpty() && now - q.peekFirst().time() > window) q.pollFirst();
    }

    private double angleTo(Player attacker, Player victim) {
        Location aLoc = attacker.getLocation();
        Vector look = aLoc.getDirection();
        Vector toVictim = victim.getLocation().add(0, victim.getHeight() / 2.0, 0).toVector()
                .subtract(aLoc.toVector().add(new Vector(0, 1.6, 0)));
        if (toVictim.lengthSquared() < 0.0001) return 0;
        double dot = look.normalize().dot(toVictim.normalize());
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, dot))));
    }
}
