package io.antiguard.check;

import org.bukkit.Location;

import java.util.UUID;

/**
 * Per-player state used by the movement & reach checks.
 *
 * One instance per online player. Holds the data a check needs across
 * ticks: current/previous locations, violation counts, and timestamps.
 */
public final class PlayerData {

    private final UUID uuid;
    private final String name;

    private Location current;
    private Location previous;
    private long lastMoveTick = -1;
    private long lastSwingNanos = 0;
    private long lastViolationNanos = 0;

    /** Sum of upward movement (blocks) to catch sustained climbing. */
    private double accumulatedUp = 0.0;

    public PlayerData(UUID uuid, String name) {
        this.uuid = uuid;
        this.name = name;
    }

    public UUID uuid() { return uuid; }
    public String name() { return name; }

    public Location current() { return current; }
    public Location previous() { return previous; }

    public void onMove(Location to) {
        this.previous = this.current;
        this.current = to.clone();
        this.lastMoveTick = System.currentTimeMillis();
    }

    public long lastMoveTime() { return lastMoveTick; }

    public void registerSwing() { this.lastSwingNanos = System.nanoTime(); }
    public long lastSwingNanos() { return lastSwingNanos; }

    public long lastViolationNanos() { return lastViolationNanos; }
    public void setLastViolationNanos(long nanos) { this.lastViolationNanos = nanos; }

    public double accumulatedUp() { return accumulatedUp; }
    public void setAccumulatedUp(double v) { this.accumulatedUp = v; }

    /** Horizontal distance between the two most recent locations, in blocks. */
    public double horizontalSpeed() {
        if (current == null || previous == null) return 0.0;
        double dx = current.getX() - previous.getX();
        double dz = current.getZ() - previous.getZ();
        return Math.hypot(dx, dz);
    }

    /** Vertical delta between the two most recent locations (>0 = up). */
    public double dx() {
        if (current == null || previous == null) return 0.0;
        return current.getY() - previous.getY();
    }
}
