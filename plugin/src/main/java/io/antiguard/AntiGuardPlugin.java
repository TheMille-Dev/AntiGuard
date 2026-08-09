package io.antiguard;

import io.antiguard.check.CheckManager;
import io.antiguard.commands.AntiGuardCommand;
import io.antiguard.config.PluginConfig;
import io.antiguard.action.ActionHandler;
import io.antiguard.db.ConnectionFactory;
import io.antiguard.db.Database;
import io.antiguard.web.WebServer;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * AntiGuard Bukkit agent — fully self-contained.
 *
 * <p>Everything runs inside a single drop-in jar: detection checks, an
 * embedded SQLite database (flags / bans / kicks), and an embedded web
 * UI + REST API for live configuration. No external services required.</p>
 */
public final class AntiGuardPlugin extends JavaPlugin {

    private PluginConfig configStore;
    private Database database;
    private CheckManager checkManager;
    private ActionHandler actionHandler;
    private WebServer webServer;

    private int sweepTask = -1;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.configStore = new PluginConfig(this);

        // Persistent storage — plugs into the LuckPerms database by default.
        try {
            this.database = new Database(this, ConnectionFactory.resolve(this, configStore, "data.db"));
            configStore.attach(database);
            getLogger().info("AntiGuard database ready (" + database.typeLabel() + ")");
        } catch (Exception e) {
            getLogger().severe("Could not open AntiGuard database: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.actionHandler = new ActionHandler(this, database);
        this.checkManager = new CheckManager(this, configStore, actionHandler);
        this.checkManager.enable();

        // Start the embedded web dashboard + REST API.
        if (configStore.webEnabled()) {
            this.webServer = new WebServer(this, database);
            try {
                webServer.start();
            } catch (Exception e) {
                getLogger().warning("Could not start web UI on " + configStore.webHost() + ":" + configStore.webPort()
                        + " — " + e.getMessage() + " (fix web.port in config.yml)");
            }
        }

        AntiGuardCommand cmd = new AntiGuardCommand(this);
        if (getCommand("antiguard") != null) {
            getCommand("antiguard").setExecutor(cmd);
            getCommand("antiguard").setTabCompleter(cmd);
        }

        // Periodic VL decay so brief spikes don't accumulate into a ban.
        sweepTask = getServer().getScheduler()
                .runTaskTimer(this, () -> actionHandler.sweep(), 20L * 60L, 20L * 60L).getTaskId();

        getLogger().info("AntiGuard agent enabled. "
                + (configStore.webEnabled() ? "Web UI: http://" + configStore.webHost() + ":" + configStore.webPort() : "no web UI"));
    }

    @Override
    public void onDisable() {
        if (sweepTask != -1) getServer().getScheduler().cancelTask(sweepTask);
        if (checkManager != null) checkManager.disable();
        if (webServer != null) webServer.stop();
        if (database != null) database.close();
        getLogger().info("AntiGuard agent disabled.");
    }

    public PluginConfig configStore() { return configStore; }
    public Database database() { return database; }
    public CheckManager checkManager() { return checkManager; }
    public ActionHandler actionHandler() { return actionHandler; }
    public WebServer webServer() { return webServer; }
}