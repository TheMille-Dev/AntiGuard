package io.antiguard.db;

import io.antiguard.AntiGuardPlugin;

import java.io.IOException;
import java.nio.file.Path;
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
 * SQLite storage for AntiGuard. Persistent across restarts, stored at
 * {@code plugins/AntiGuard/data.db} so every flag, ban and kick is kept.
 *
 * <p>The plugin is self-contained: it embeds SQLite via the shaded
 * {@code sqlite-jdbc} driver, so no external database is required.</p>
 *
 * <p>All DB access funnels through a single connection guarded by a
 * monitor to keep it safe and simple for a low-throwput game server.</p>
 */
public final class Database {

    private final Connection conn;

    public Database(AntiGuardPlugin plugin) throws SQLException {
        Path dataFile = plugin.getDataFolder().toPath().resolve("data.db");
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            // shaded driver should always be present; degrade loudly
            throw new SQLException("sqlite-jdbc driver not found", e);
        }
        this.conn = DriverManager.getConnection("jdbc:sqlite:" + dataFile);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL;");
            st.execute("PRAGMA synchronous=NORMAL;");
            createTables(st);
        }
    }

    private void createTables(Statement st) throws SQLException {
        st.execute("""
            CREATE TABLE IF NOT EXISTS flags (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                time INTEGER NOT NULL,
                player_name TEXT NOT NULL,
                player_uuid TEXT DEFAULT '',
                check_name TEXT NOT NULL,
                level TEXT DEFAULT 'info',
                detail TEXT DEFAULT '',
                world TEXT DEFAULT ''
            )""");
        st.execute("""
            CREATE TABLE IF NOT EXISTS bans (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                time INTEGER NOT NULL,
                player_name TEXT NOT NULL,
                player_uuid TEXT DEFAULT '',
                check_name TEXT DEFAULT '',
                reason TEXT DEFAULT '',
                status TEXT DEFAULT 'active'
            )""");
        st.execute("""
            CREATE TABLE IF NOT EXISTS kicks (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                time INTEGER NOT NULL,
                player_name TEXT NOT NULL,
                player_uuid TEXT DEFAULT '',
                check_name TEXT DEFAULT '',
                reason TEXT DEFAULT ''
            )""");
        st.execute("""
            CREATE TABLE IF NOT EXISTS settings (
                key TEXT PRIMARY KEY,
                value TEXT
            )""");
        st.execute("CREATE INDEX IF NOT EXISTS idx_flags_time ON flags(time);");
        st.execute("CREATE INDEX IF NOT EXISTS idx_bans_time ON bans(time);");
        st.execute("CREATE INDEX IF NOT EXISTS idx_kicks_time ON kicks(time);");
    }

    // --- Flags ---
    public synchronized long addFlag(String name, String uuid, String check, String level, String detail, String world) {
        String sql = "INSERT INTO flags(time, player_name, player_uuid, check_name, level, detail, world) VALUES(?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, System.currentTimeMillis());
            ps.setString(2, name);
            ps.setString(3, uuid);
            ps.setString(4, check);
            ps.setString(5, level);
            ps.setString(6, detail);
            ps.setString(7, world);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                return rs.next() ? rs.getLong(1) : -1;
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public synchronized List<Flag> listFlags(int limit, String player, String check) {
        String sql = "SELECT id, time, player_name, player_uuid, check_name, level, detail, world FROM flags";
        List<String> where = new ArrayList<>();
        List<Object> args = new ArrayList<>();
        if (player != null && !player.isBlank()) { where.add("player_name=?"); args.add(player); }
        if (check != null && !check.isBlank()) { where.add("check_name=?"); args.add(check); }
        if (!where.isEmpty()) sql += " WHERE " + String.join(" AND ", where);
        sql += " ORDER BY time DESC LIMIT ?";
        args.add(limit <= 0 ? 100 : Math.min(limit, 500));

        var out = new ArrayList<Flag>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < args.size(); i++) ps.setObject(i + 1, args.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) out.add(new Flag(
                        rs.getLong("id"), rs.getLong("time"), rs.getString("player_name"),
                        rs.getString("player_uuid"), rs.getString("check_name"), rs.getString("level"),
                        rs.getString("detail"), rs.getString("world")));
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return out;
    }

    // --- Bans ---
    public synchronized long addBan(String name, String uuid, String check, String reason, String status) {
        String sql = "INSERT INTO bans(time, player_name, player_uuid, check_name, reason, status) VALUES(?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, System.currentTimeMillis());
            ps.setString(2, name); ps.setString(3, uuid); ps.setString(4, check);
            ps.setString(5, reason); ps.setString(6, status == null ? "active" : status);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) { return rs.next() ? rs.getLong(1) : -1; }
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    public synchronized List<Ban> listBans(String status) {
        String sql = "SELECT id, time, player_name, player_uuid, check_name, reason, status FROM bans";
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
        try (PreparedStatement ps = conn.prepareStatement("UPDATE bans SET status=? WHERE id=?")) {
            ps.setString(1, status); ps.setLong(2, id); ps.executeUpdate();
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    // --- Kicks ---
    public synchronized long addKick(String name, String uuid, String check, String reason) {
        String sql = "INSERT INTO kicks(time, player_name, player_uuid, check_name, reason) VALUES(?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, System.currentTimeMillis()); ps.setString(2, name); ps.setString(3, uuid);
            ps.setString(4, check); ps.setString(5, reason);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) { return rs.next() ? rs.getLong(1) : -1; }
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    public synchronized List<Kick> listKicks(int limit) {
        String sql = "SELECT id, time, player_name, player_uuid, check_name, reason FROM kicks ORDER BY time DESC LIMIT ?";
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
        try (PreparedStatement ps = conn.prepareStatement("SELECT value FROM settings WHERE key=?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : def;
            }
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    public synchronized Map<String, String> allSettings() {
        var map = new LinkedHashMap<String, String>();
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("SELECT key, value FROM settings")) {
            while (rs.next()) map.put(rs.getString(1), rs.getString(2));
        } catch (SQLException e) { throw new RuntimeException(e); }
        return map;
    }

    public synchronized void setSetting(String key, String value) {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO settings(key, value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value")) {
            ps.setString(1, key); ps.setString(2, value); ps.executeUpdate();
        } catch (SQLException e) { throw new RuntimeException(e); }
    }

    public synchronized Map<String, Long> stats() {
        var out = new LinkedHashMap<String, Long>();
        String[] names = {"flags", "bans", "kicks"};
        for (String n : names) {
            try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM " + n)) {
                out.put(n, rs.next() ? rs.getLong(1) : 0L);
            } catch (SQLException e) { throw new RuntimeException(e); }
        }
        return out;
    }

    public synchronized void close() {
        try { if (conn != null && !conn.isClosed()) conn.close(); }
        catch (SQLException ignored) { }
    }
}