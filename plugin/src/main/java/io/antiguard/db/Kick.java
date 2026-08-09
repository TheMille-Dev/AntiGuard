package io.antiguard.db;

/** Immutable record of a kick issued by the plugin. */
public record Kick(
        long id,
        long time,
        String playerName,
        String playerUuid,
        String check,
        String reason
) {}