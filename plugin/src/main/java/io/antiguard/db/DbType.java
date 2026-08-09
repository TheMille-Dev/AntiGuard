package io.antiguard.db;

/** Database backends AntiGuard can connect to (mirrors LuckPerms' set). */
public enum DbType {
    H2,
    SQLITE,
    MYSQL,
    MARIADB,
    POSTGRESQL;

    public static DbType fromStorageMethod(String s) {
        if (s == null) return SQLITE;
        switch (s.trim().toLowerCase()) {
            case "h2": return H2;
            case "sqlite": return SQLITE;
            case "mysql": return MYSQL;
            case "mariadb": return MARIADB;
            case "postgresql", "postgres": return POSTGRESQL;
            default: throw new IllegalArgumentException("Unsupported storage method: " + s);
        }
    }
}
