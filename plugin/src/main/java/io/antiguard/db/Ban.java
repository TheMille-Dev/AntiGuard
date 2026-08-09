package io.antiguard.db;

/** Immutable record of a ban issued by the plugin. */
public record Ban(
        long id,
        long time,
        String playerName,
        String playerUuid,
        String check,
        String reason,
        String status
) {}