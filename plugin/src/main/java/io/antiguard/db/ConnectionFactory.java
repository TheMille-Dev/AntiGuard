package io.antiguard.db;

import io.antiguard.AntiGuardPlugin;
import io.antiguard.config.PluginConfig;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.nio.file.Path;

/**
 * Resolves where AntiGuard should store its data.
 *
 * <p>By default AntiGuard <strong>plugs into the existing LuckPerms
 * database</strong>: it reads {@code plugins/LuckPerms/config.yml}, detects
 * LuckPerms' {@code storage-method} and credentials, and connects to that
 * same database — creating its own tables under a configurable prefix
 * ({@code antiguard_}) so it never touches LuckPerms' data.</p>
 *
 * <p>If no LuckPerms config is found (or it's unsupported), AntiGuard
 * falls back to its own bundled SQLite file.</p>
 */
public final class ConnectionFactory {

    private ConnectionFactory() {}

    /** Find the configured LuckPerms backend, falling back to bundled SQLite. */
    public static DbSettings resolve(AntiGuardPlugin plugin, PluginConfig cfg, String fallbackFile)
            throws Exception {

        // 1) Explicit override in AntiGuard config takes highest precedence.
        String override = cfg.dbType();
        if (override != null && !override.isBlank() && !override.equalsIgnoreCase("auto")) {
            return fromExplicit(cfg, plugin, override, fallbackFile);
        }

        // 2) Try LuckPerms config.
        DbSettings lp = fromLuckPerms(plugin);
        if (lp != null) {
            plugin.getLogger().info("AntiGuard plugged into LuckPerms database: " + lp.type);
            return lp;
        }

        // 3) Fallback: our own SQLite file.
        Path file = plugin.getDataFolder().toPath().resolve(fallbackFile);
        plugin.getLogger().info("No LuckPerms config found — using bundled SQLite: " + file.getFileName());
        return new DbSettings(DbType.SQLITE, "jdbc:sqlite:" + file, "", "");
    }

    private static DbSettings fromExplicit(PluginConfig cfg, AntiGuardPlugin plugin, String type, String fallbackFile) {
        DbType t = DbType.fromStorageMethod(type);
        if (t == DbType.SQLITE) {
            String f = cfg.dbFilePath();
            Path file = f == null || f.isBlank()
                    ? plugin.getDataFolder().toPath().resolve(fallbackFile)
                    : Path.of(f);
            return new DbSettings(DbType.SQLITE, "jdbc:sqlite:" + file, "", "");
        }
        // Remote backend — need host/db/user/pass from AntiGuard config.
        String host = cfg.dbHost();
        String db = cfg.dbDatabase();
        String user = cfg.dbUsername();
        String pass = cfg.dbPassword();
        String url = switch (t) {
            case MYSQL, MARIADB -> "jdbc:mariadb://" + host + "/" + db;
            case POSTGRESQL -> "jdbc:postgresql://" + host + "/" + db;
            case H2 -> "jdbc:h2:file:" + db + ";AUTO_SERVER=TRUE";
            default -> throw new IllegalStateException("unreachable");
        };
        return new DbSettings(t, url, user, pass);
    }

    /** Read LuckPerms' configured storage method and connect to the same DB. */
    private static DbSettings fromLuckPerms(AntiGuardPlugin plugin) {
        File lpDir = new File(plugin.getDataFolder().getParentFile(), "LuckPerms");
        File lpConfig = new File(lpDir, "config.yml");
        if (!lpConfig.exists()) return null;

        try {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(lpConfig);
            String method = y.getString("storage-method", "h2");
            DbType t = DbType.fromStorageMethod(method);

            switch (t) {
                case H2 -> {
                    String dbName = y.getString("data.database", "luckperms");
                    // LuckPerms H2 file lives at plugins/LuckPerms/luckperms-h2-v2.mv.db
                    File h2 = new File(lpDir, "luckperms-h2-v2.mv.db");
                    String file = h2.exists() ? h2.getAbsolutePath()
                            : new File(lpDir, dbName + ".mv.db").getAbsolutePath();
                    return new DbSettings(DbType.H2,
                            "jdbc:h2:file:" + file + ";AUTO_SERVER=TRUE", "", "");
                }
                case SQLITE -> {
                    File dbFile = new File(lpDir, "luckperms-sqlite.db");
                    return new DbSettings(DbType.SQLITE, "jdbc:sqlite:" + dbFile.getAbsolutePath(), "", "");
                }
                case MYSQL, MARIADB -> {
                    String host = y.getString("data.address", "localhost");
                    String db = y.getString("data.database", "minecraft");
                    String user = y.getString("data.username", "root");
                    String pass = y.getString("data.password", "");
                    String url = "jdbc:mariadb://" + host + "/" + db;
                    return new DbSettings(t, url, user, pass);
                }
                case POSTGRESQL -> {
                    String host = y.getString("data.address", "localhost");
                    String db = y.getString("data.database", "minecraft");
                    String user = y.getString("data.username", "postgres");
                    String pass = y.getString("data.password", "");
                    return new DbSettings(DbType.POSTGRESQL, "jdbc:postgresql://" + host + "/" + db, user, pass);
                }
                default -> { return null; }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Could not read LuckPerms config for storage: " + e.getMessage());
            return null;
        }
    }
}
