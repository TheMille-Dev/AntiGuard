package io.antiguard.db;

/** Utility for building {@link Flag}/{@link Ban}/{@link Kick} instances. */
public final class DbFactory {
    private DbFactory() {}

    public static Flag flag(long id, String name, String uuid, String check, String level, String detail, String world) {
        return new Flag(id, System.currentTimeMillis(), name, uuid, check, level, detail, world);
    }
}