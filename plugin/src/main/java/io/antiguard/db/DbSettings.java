package io.antiguard.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/** Resolved connection details for a chosen backend. */
public final class DbSettings {
    public final DbType type;
    public final String jdbcUrl;
    public final String username;
    public final String password;

    public DbSettings(DbType type, String jdbcUrl, String username, String password) {
        this.type = type;
        this.jdbcUrl = jdbcUrl;
        this.username = username == null ? "" : username;
        this.password = password == null ? "" : password;
    }

    public Connection connect() throws SQLException {
        Properties props = new Properties();
        props.setProperty("user", username);
        props.setProperty("password", password);
        // PostgreSQL needs the driver name set; all drivers are shaded in.
        return DriverManager.getConnection(jdbcUrl, props);
    }

    @Override
    public String toString() {
        return "DbSettings{" + type + " → " + safeUrl(jdbcUrl) + "}";
    }

    private static String safeUrl(String url) {
        // Never leak credentials in logs.
        return url.replaceAll("(password=)[^&;]*", "$1***");
    }
}
