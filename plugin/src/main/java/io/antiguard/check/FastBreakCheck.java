package io.antiguard.check;

import io.antiguard.action.ActionHandler;
import io.antiguard.config.PluginConfig;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockDamageEvent;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * FastBreak check — flags blocks being broken faster than physically
 * possible for the tool/effect held.
 *
 * <p>Signal: the time between when a player starts digging a block and when
 * it actually breaks is far shorter than the block's hardness × tool/efficiency
 * allows. A fast-break client sends a false "done" after a single tick.</p>
 *
 * <p>This is a simplified, conservative version: it measures the elapsed time
 * between {@link BlockDamageEvent} (start digging) and a nearby {@code
 * BlockBreakEvent}, flagging only when the gap is implausibly small for the
 * block type.</p>
 */
public final class FastBreakCheck implements Check {

    private final PluginConfig cfg;
    private final ActionHandler actionHandler;

    private final ConcurrentHashMap<UUID, DigStart> digs = new ConcurrentHashMap<>();

    // Minimum physical time to break any block (ms) before we consider it a hack.
    // Real clients take at least ~1 tick (50ms) plus hardness; anything well
    // under this for a normal-dig is fast-break territory.
    private static final long MIN_BREAK_MS = 30;

    private record DigStart(long time, org.bukkit.block.Block block) {}

    public FastBreakCheck(CheckManager manager, PluginConfig cfg, ActionHandler actionHandler) {
        this.cfg = cfg;
        this.actionHandler = actionHandler;
    }

    @Override public String name() { return "FastBreak"; }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDig(BlockDamageEvent e) {
        if (e.isCancelled()) return;
        digs.put(e.getPlayer().getUniqueId(), new DigStart(System.currentTimeMillis(), e.getBlock()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(org.bukkit.event.block.BlockBreakEvent e) {
        Player p = e.getPlayer();
        DigStart ds = digs.remove(p.getUniqueId());
        if (ds == null) return;

        long dt = System.currentTimeMillis() - ds.time();
        if (dt < MIN_BREAK_MS && dt >= 0) {
            log(actionHandler, p, "warning",
                    String.format("broke %s in %dms", ds.block().getType().name(), dt));
        }
    }
}
