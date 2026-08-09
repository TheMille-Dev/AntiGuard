package io.antiguard.config;

import io.antiguard.AntiGuardPlugin;
import io.antiguard.db.Database;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Typed, cached access to config.yml, with detection values that can be
 * overridden at runtime by the embedded web UI (persisted in the DB
 * {@code settings} table). The web UI and {@code config.yml} stay in sync:
 * yml holds defaults / structural values, DB holds live overrides.
 */
public final class PluginConfig {

    private final AntiGuardPlugin plugin;
    private final FileConfiguration cfg;
    private Database db;

    public PluginConfig(AntiGuardPlugin plugin) {
        this.plugin = plugin;
        this.cfg = plugin.getConfig();
    }

    public void reload() { plugin.reloadConfig(); }

    /** Called once the Database is available so runtime overrides work. */
    public void attach(Database db) { this.db = db; }

    /* --- Runtime-overridable detection values (web UI editable) --- */

    public int vlToFlag()          { return (int) num("detection.vl-to-flag", "vlToFlag", 10); }
    public double flyMaxUpVelocity(){ return num("detection.fly.max-up-velocity", "flyMaxUpVelocity", 0.85); }
    public double flyMaxSustainedUp(){ return num("detection.fly.max-sustained-up", "flyMaxSustainedUp", 3.0); }
    public double speedExcessMargin(){ return num("detection.speed.excess-margin", "speedExcessMargin", 1.2); }
    public double reachMax()       { return num("detection.reach.max-reach", "reachMax", 3.2); }
    public boolean noSwingEnabled(){ return num("detection.noswing.enabled", "noSwingEnabled", 1) >= 1; }
    public boolean killAuraEnabled(){ return num("detection.killaura.enabled", "killAuraEnabled", 1) >= 1; }
    public double killAuraMaxAngle(){ return num("detection.killaura.max-angle", "killAuraMaxAngle", 55.0); }
    public boolean autoClickEnabled(){ return num("detection.autoclick.enabled", "autoClickEnabled", 1) >= 1; }
    public boolean noFallEnabled(){ return num("detection.nofall.enabled", "noFallEnabled", 1) >= 1; }
    public boolean fastBreakEnabled(){ return num("detection.fastbreak.enabled", "fastBreakEnabled", 1) >= 1; }
    public int autoBanAfterFlags() { return (int) num("actions.auto-ban-after-flags", "autoBanAfterFlags", 5); }

    /** Read a numeric value, giving DB override precedence over yml. */
    private double num(String ymlKey, String dbKey, double def) {
        if (db != null) {
            try {
                String s = db.getSetting(dbKey, null);
                if (s != null) return Double.parseDouble(s);
            } catch (Exception ignored) { }
        }
        return cfg.getDouble(ymlKey, def);
    }

    /* --- Static settings (yml only) --- */

    // --- API (optional central reporting, now hidden behind the DB/web model) ---
    public String apiUrl() { return cfg.getString("api.url", "").trim(); }
    public boolean offline() { return apiUrl().isEmpty(); }

    // --- Alerts ---
    public boolean alertsEnabled() { return cfg.getBoolean("actions.alerts.enabled", true); }
    public String alertPrefix() { return cfg.getString("actions.alerts.prefix", "&8[&bAntiGuard&8] "); }

    // --- Punishment ---
    public String autoAction() {
        String dbVal = str("autoAction");
        if (dbVal != null && !dbVal.isBlank()) return dbVal;
        return cfg.getString("actions.auto-action", "kick");
    }
    public String punishReason() { return cfg.getString("actions.reason", "Cheating is not allowed (%check%)"); }

    /** Read a string, giving DB override precedence over yml. */
    private String str(String dbKey) {
        if (db != null) {
            try {
                String s = db.getSetting(dbKey, null);
                if (s != null) return s;
            } catch (Exception ignored) { }
        }
        return null;
    }

    // --- Web UI ---
    public boolean webEnabled() { return cfg.getBoolean("web.enabled", true); }
    public String webHost() { return cfg.getString("web.host", "127.0.0.1"); }
    public int webPort() { return cfg.getInt("web.port", 8080); }
    public String webToken() { return cfg.getString("web.token", "").trim(); }

    // --- Advanced ---
    public int reportIntervalTicks() { return cfg.getInt("advanced.report-interval-ticks", 20); }
    public boolean debug() { return cfg.getBoolean("advanced.debug", false); }

    // --- Database (plugs into LuckPerms DB by default) ---
    /** 'auto' (default) reads LuckPerms config; or an explicit backend. */
    public String dbType() { return cfg.getString("database.type", "auto").trim(); }
    public String dbTablePrefix() { return cfg.getString("database.table-prefix", "antiguard_"); }
    public String dbFilePath() { return cfg.getString("database.file", "").trim(); }
    public String dbHost() { return cfg.getString("database.host", "localhost").trim(); }
    public String dbDatabase() { return cfg.getString("database.database", "minecraft").trim(); }
    public String dbUsername() { return cfg.getString("database.username", "root").trim(); }
    public String dbPassword() { return cfg.getString("database.password", ""); }
}