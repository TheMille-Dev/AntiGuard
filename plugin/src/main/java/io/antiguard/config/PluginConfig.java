package io.antiguard.config;

import io.antiguard.AntiGuardPlugin;
import org.bukkit.configuration.file.FileConfiguration;

/** Typed, cached access to config.yml. */
public final class PluginConfig {

    private final AntiGuardPlugin plugin;
    private final FileConfiguration cfg;

    public PluginConfig(AntiGuardPlugin plugin) {
        this.plugin = plugin;
        this.cfg = plugin.getConfig();
    }

    public void reload() {
        plugin.reloadConfig();
    }

    // --- API ---
    public String apiUrl()   { return cfg.getString("api.url", "").trim(); }
    public String apiKey()   { return cfg.getString("api.key", "").trim(); }
    public boolean offline() { return apiUrl().isEmpty(); }

    // --- Detection ---
    public int vlToFlag()               { return cfg.getInt("detection.vl-to-flag", 10); }
    public int resetAfterSeconds()      { return cfg.getInt("detection.reset-after-seconds", 600); }

    public double flyMaxUpVelocity()    { return cfg.getDouble("detection.fly.max-up-velocity", 0.85); }
    public double flyMaxSustainedUp()   { return cfg.getDouble("detection.fly.max-sustained-up", 3.0); }

    public double speedExcessMargin()   { return cfg.getDouble("detection.speed.excess-margin", 1.2); }
    public double reachMax()            { return cfg.getDouble("detection.reach.max-reach", 3.2); }
    public boolean noSwingEnabled()     { return cfg.getBoolean("detection.noswing.enabled", true); }

    // --- Actions ---
    public boolean alertsEnabled()          { return cfg.getBoolean("actions.alerts.enabled", true); }
    public String alertPrefix()             { return cfg.getString("actions.alerts.prefix", "&8[&bAntiGuard&8] "); }
    public int autoBanAfterFlags()          { return cfg.getInt("actions.auto-ban-after-flags", 5); }
    public String autoAction()              { return cfg.getString("actions.auto-action", "kick"); }
    public String punishReason()            { return cfg.getString("actions.reason", "Cheating is not allowed (%check%)"); }

    // --- Advanced ---
    public int reportIntervalTicks()        { return cfg.getInt("advanced.report-interval-ticks", 20); }
    public int maxQueueSize()               { return cfg.getInt("advanced.max-queue-size", 500); }
    public boolean asyncReporting()         { return cfg.getBoolean("advanced.async-reporting", true); }
    public boolean debug()                  { return cfg.getBoolean("advanced.debug", false); }
}
