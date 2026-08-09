package io.antiguard.check;

import io.antiguard.action.ActionHandler;
import io.antiguard.config.PluginConfig;
import org.bukkit.event.Listener;

/** Base interface for a detection check. */
public interface Check extends Listener {

    /** Human-readable check name, e.g. "Fly". */
    String name();

    /** Called by {@link CheckManager#disable()} to release any resources. */
    default void disable() { }

    /** Convenience: report a violation through the shared handler. */
    default void log(ActionHandler handler, org.bukkit.entity.Player player, String level, String detail) {
        handler.flag(player, name(), level, detail);
    }

    default boolean debug(PluginConfig cfg) { return cfg.debug(); }

    default void debug(String msg) {
        // overridden by implemented checks that have a plugin reference
    }
}
