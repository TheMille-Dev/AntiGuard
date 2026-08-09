package io.antiguard.db;

/** Immutable record of a single detection flag. */
public record Flag(
        long id,
        long time,
        String playerName,
        String playerUuid,
        String check,
        String level,
        String detail,
        String world
) {}