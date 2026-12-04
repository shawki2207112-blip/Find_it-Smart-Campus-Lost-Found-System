package com.findit.config;

import java.net.URI;

/** Converts a Render/Heroku style DATABASE_URL (postgres://user:pass@host:port/db) into JDBC settings. */
public final class DatabaseUrlParser {

    private static final int DEFAULT_PORT = 5432;

    private DatabaseUrlParser() {
    }

    /** JDBC connection settings extracted from a database URL. */
    public record JdbcSettings(String url, String username, String password) {
    }

    public static JdbcSettings parse(String databaseUrl) {
        URI uri = URI.create(databaseUrl.trim());
        String scheme = uri.getScheme();
        if (!"postgres".equals(scheme) && !"postgresql".equals(scheme)) {
            throw new IllegalArgumentException("DATABASE_URL must start with postgres:// or postgresql://");
        }
        if (uri.getHost() == null || uri.getUserInfo() == null) {
            throw new IllegalArgumentException("DATABASE_URL must contain user, password and host");
        }
        String[] credentials = uri.getUserInfo().split(":", 2);
        int port = uri.getPort() == -1 ? DEFAULT_PORT : uri.getPort();
        String query = uri.getQuery() == null ? "" : "?" + uri.getQuery();
        String jdbcUrl = "jdbc:postgresql://" + uri.getHost() + ":" + port + uri.getPath() + query;
        String password = credentials.length > 1 ? credentials[1] : "";
        return new JdbcSettings(jdbcUrl, credentials[0], password);
    }
}
