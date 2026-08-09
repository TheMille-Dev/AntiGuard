package io.antiguard.db;

import io.antiguard.AntiGuardPlugin;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Persistent storage for AntiGuard.
 *
 * <p>Connects to the database resolved by {@link ConnectionFactory} — by
 * default the <strong>same database LuckPerms uses</strong> — and creates
 * its own {@code antiguard_*} tables. A prefix keeps AntiGuard's schema
 * separate from LuckPerms' own tables inside that shared database.
 * Per-dialect DDL lets the same code run on H2, SQLite, MySQL/MariaDB and
 * PostgreSQL.</p>
 *
 * <p>All DB access funnels through a single connection guarded by a
 * monitor to keep it safe and simple for a low-throughput game server.</p>
 */
public final class Database {

    private final AntiGuardPlugin plugin;
    private final Connection conn;
    private final String p; // table prefix, e.g. "antiguard_"
    private final DbType type;

    public Database(AntiGuardPlugin plugin, DbSettings settings) throws SQLException {
        this.plugin = plugin;
        this.p = plugin.configStore().dbTablePrefix();
        this.type = settings.type;
        // Load the driver class for this backend (all shaded into the jar).
        loadDriver(settings.type);
        this.conn = settings.connect();
        try (Statement st = conn.createStatement()) {
            if (settings.type == DbType.SQLITE) {
                st.execute("PRAGMA journal_mode=WAL;");
                st.execute("PRAGMA synchronous=NORMAL;");
            }
            createTables(st, settings.type);
        }
    }

    private static void loadDriver(DbType t) throws SQLException {
        String cls = switch (t) {
            case H2 -> "org.h2.Driver";
            case SQLITE -> "org.sqlite.JDBC";
            case MYSQL, MARIADB -> "org.mariadb.jdbc.Driver";
            case POSTGRESQL -> "org.postgresql.Driver";
        };
        try { Class.forName(cls); }
        catch (ClassNotFoundException e) { throw new SQLException("DB driver not found: " + cls, e); }
    }

    private void createTables(Statement st, DbType t) throws SQLException {
        String id = switch (t) {
            case H2, MYSQL, MARIADB -> "BIGINT AUTO_INCREMENT PRIMARY KEY";
            case SQLITE -> "INTEGER PRIMARY KEY AUTOINCREMENT";
            case POSTGRESQL -> "BIGSERIAL PRIMARY KEY";
        };

        st.execute("CREATE TABLE IF NOT EXISTS " + p + "flags (" +
                " id " + id + ", " +
                " time BIGINT NOT NULL, player_name VARCHAR(40) NOT NULL, player_uuid VARCHAR(64) DEFAULT '', " +
                " check_name VARCHAR(64) NOT NULL, level VARCHAR(16) DEFAULT 'info', " +
                " detail VARCHAR(1000) DEFAULT '', world VARCHAR(64) DEFAULT '')");
        st.execute("CREATE TABLE IF NOT EXISTS " + p + "bans (" +
                " id " + id + ", " +
                " time BIGINT NOT NULL, player_name VARCHAR(40) NOT NULL, player_uuid VARCHAR(64) DEFAULT '', " +
                " check_name VARCHAR(64) DEFAULT '', reason VARCHAR(300) DEFAULT '', status VARCHAR(16) DEFAULT 'active')");
        st.execute("CREATE TABLE IF NOT EXISTS " + p + "kicks (" +
                " id " + id + ", " +
                " time BIGINT NOT NULL, player_name VARCHAR(40) NOT NULL, player_uuid VARCHAR(64) DEFAULT '', " +
                " check_name VARCHAR(64) DEFAULT '', reason VARCHAR(300) DEFAULT '')");
        st.execute("CREATE TABLE IF NOT EXISTS " + p + "settings (key VARCHAR(64) PRIMARY KEY, value VARCHAR(200))");
        st.execute("CREATE INDEX IF NOT EXISTS idx_" + p + "flags_time ON " + p + "flags(time);");
        st.execute("CREATE INDEX IF NOT EXISTS idx_" + p + "bans_time ON " + p + "bans(time);");
        st.execute("CREATE INDEX IF NOT EXISTS idx_" + p + "kicks_time ON " + p + "kicks(time);");
    }

    /** Short human label of the backend, for logs. */
    public String typeLabel() { return type.name(); }

    private String tbl(String name) { return p + name; }

    // --- Flags ---
    public synchronized long addFlag(String name, String uuid, String check, String level, String detail, String world) {
        String sql = "INSERT INTO " + tbl("flags") + "(time, player_name, player_uuid, check_name, level, detail, world) VALUES(?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, System.currentTimeMillis());
            ps.setString(2, name); ps.setString(3, uuid); ps.setString(4, check);
            ps.setString(5, level); ps.setString(6, detail); ps.setString(7, world);
            ps.executeUpdate();
            return lastId(ps);
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    public synchronized List<Flag> listFlags(int limit, String player, String check) {
        String sql = "SELECT id, time, player_name, player_uuid, check_name, level, detail, world FROM " + tbl("flags");
        List<String> where = new ArrayList<>(); List<Object> args = new ArrayList<>();
        if (player != null && !player.isBlank()) { where.add("player_name=?"); args.add(player); }
        if (check != null && !check.isBlank()) { where.add("check_name=?"); args.add(check); }
        if (!where.isEmpty()) sql += " WHERE " + String.join(" AND ", where);
        sql += " ORDER BY time DESC LIMIT ?"; args.add(limit <= 0 ? 100 : Math.min(limit, 500));
        var out = new ArrayList<Flag>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < args.size(); i++) ps.setObject(i + 1, args.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(new Flag(rs.getLong("id"), rs.getLong("time"), rs.getString("player_name"),
                        rs.getString("player_uuid"), rs.getString("check_name"), rs.getString("level"),
                        rs.getString("detail"), rs.getString("world")));
            }
        } catch (SQLException e) { throw new RuntimeException(e); }
        return out;
    }

    // --- Bans ---
    public synchronized long addBan(String name, String uuid, String check, String reason, String status) {
        String sql = "INSERT INTO " + tbl("bans") + "(time, player_name, player_uuid, check_name, reason, status) VALUES(?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, System.currentTimeMillis()); ps.setString(2, name); ps.setString(3, uuid);
            ps.setString(4, check); ps.setString(5, reason); ps.setString(6, status == null ? "active" : status);
            ps.executeUpdate();
            return lastId(ps);
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    public synchronized List<Ban> listBans(String status) {
        String sql = "SELECT id, time, player_name, player_uuid, check_name, reason, status FROM " + tbl("bans");
        List<String> where = new ArrayList<>(); List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank() && !"all".equalsIgnoreCase(status)) { where.add("status=?"); args.add(status); }
        if (!where.isEmpty()) sql += " WHERE " + String.join(" AND ", where);
        sql += " ORDER BY time DESC LIMIT 500";
        var out = new ArrayList<Ban>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < args.size(); i++) ps.setObject(i + 1, args.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(new Ban(rs.getLong("id"), rs.getLong("time"), rs.getString("player_name"),
                        rs.getString("player_uuid"), rs.getString("check_name"), rs.getString("reason"), rs.getString("status")));
            }
        } catch (SQLException e) { throw new RuntimeException(e); }
        return out;
    }

    public synchronized void updateBanStatus(long id, String status) {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE " + tbl("bans") + " SET status=? WHERE id=?")) {
            ps.setString(1, status); ps.setLong(2, id); ps.executeUpdate();
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    // --- Kicks ---
    public synchronized long addKick(String name, String uuid, String check, String reason) {
        String sql = "INSERT INTO " + tbl("kicks") + "(time, player_name, player_uuid, check_name, reason) VALUES(?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, System.currentTimeMillis()); ps.setString(2, name); ps.setString(3, uuid);
            ps.setString(4, check); ps.setString(5, reason);
            ps.executeUpdate();
            return lastId(ps);
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    public synchronized List<Kick> listKicks(int limit) {
        String sql = "SELECT id, time, player_name, player_uuid, check_name, reason FROM " + tbl("kicks") + " ORDER BY time DESC LIMIT ?";
        var out = new ArrayList<Kick>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, limit <= 0 ? 100 : Math.min(limit, 500));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(new Kick(rs.getLong("id"), rs.getLong("time"), rs.getString("player_name"),
                        rs.getString("player_uuid"), rs.getString("check_name"), rs.getString("reason")));
            }
        } catch (SQLException e) { throw new RuntimeException(e); }
        return out;
    }

    // --- Settings (used by the web config UI) ---
    public synchronized String getSetting(String key, String def) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT value FROM " + tbl("settings") + " WHERE key=?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getString(1) : def; }
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    public synchronized Map<String, String> allSettings() {
        var map = new LinkedHashMap<String, String>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT key, value FROM " + tbl("settings"))) {
            while (rs.next()) map.put(rs.getString(1), rs.getString(2));
        } catch (SQLException e) { throw new RuntimeException(e); }
        return map;
    }

    public synchronized void setSetting(String key, String value) {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO " + tbl("settings") + "(key, value) VALUES(?,?) " +
                        "ON CONFLICT(key) DO UPDATE SET value=excluded.value")) {
            ps.setString(1, key); ps.setString(2, value); ps.executeUpdate();
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    public synchronized Map<String, Long> stats() {
        var out = new LinkedHashMap<String, Long>();
        for (String n : List.of("flags", "bans", "kicks")) {
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + tbl(n))) {
                out.put(n, rs.next() ? rs.getLong(1) : 0L);
            } catch (SQLException e) { throw new RuntimeException(e); }
        }
        return out;
    }

    private long lastId(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.getGeneratedKeys()) { return rs.next() ? rs.getLong(1) : -1; }
    }

    public synchronized void close() {
        try { if (conn != null && !conn.isClosed()) conn.close(); }
        catch (SQLException ignored) { }
    }
}
