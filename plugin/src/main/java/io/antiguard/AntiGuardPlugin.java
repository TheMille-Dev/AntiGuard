package io.antiguard;

import io.antiguard.check.CheckManager;
import io.antiguard.commands.AntiGuardCommand;
import io.antiguard.config.PluginConfig;
import io.antiguard.report.Reporter;
import io.antiguard.action.ActionHandler;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * AntiGuard Bukkit agent.
 *
 * <p>Runs detection checks on this server and reports cheat flags to the
 * central AntiGuard API asynchronously. Also enforces automatic actions
 * (kick/ban) after a configurable number of confirmed flags.</p>
 */
public final class AntiGuardPlugin extends JavaPlugin {

    private PluginConfig configStore;
    private CheckManager checkManager;
    private Reporter reporter;
    private ActionHandler actionHandler;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.configStore = new PluginConfig(this);

        this.reporter = new Reporter(this);
        this.actionHandler = new ActionHandler(this, reporter, configStore);
        this.checkManager = new CheckManager(this, configStore, actionHandler);
        this.checkManager.enable();

        AntiGuardCommand cmd = new AntiGuardCommand(this);
        if (getCommand("antiguard") != null) {
            getCommand("antiguard").setExecutor(cmd);
            getCommand("antiguard").setTabCompleter(cmd);
        }

        getLogger().info("AntiGuard agent enabled. API: "
                + (configStore.apiUrl().isEmpty() ? "(offline)" : configStore.apiUrl()));
    }

    @Override
    public void onDisable() {
        if (checkManager != null) checkManager.disable();
        if (reporter != null) reporter.shutdown();
        getLogger().info("AntiGuard agent disabled.");
    }

    public PluginConfig configStore() { return configStore; }
    public CheckManager checkManager() { return checkManager; }
    public Reporter reporter() { return reporter; }
    public ActionHandler actionHandler() { return actionHandler; }
}
