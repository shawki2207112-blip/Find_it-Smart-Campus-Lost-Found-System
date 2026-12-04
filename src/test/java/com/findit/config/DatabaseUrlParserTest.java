package com.findit.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class DatabaseUrlParserTest {

    @Test
    void parse_renderStyleUrl_buildsJdbcSettings() {
        DatabaseUrlParser.JdbcSettings settings =
                DatabaseUrlParser.parse("postgres://appuser:s3cret@dpg-abc123-a:5432/findit_db");

        assertEquals("jdbc:postgresql://dpg-abc123-a:5432/findit_db", settings.url());
        assertEquals("appuser", settings.username());
        assertEquals("s3cret", settings.password());
    }

    @Test
    void parse_withoutPort_usesDefaultPostgresPort() {
        DatabaseUrlParser.JdbcSettings settings = DatabaseUrlParser.parse("postgresql://u:p@db.example.com/mydb");

        assertEquals("jdbc:postgresql://db.example.com:5432/mydb", settings.url());
    }

    @Test
    void parse_keepsQueryParameters() {
        DatabaseUrlParser.JdbcSettings settings =
                DatabaseUrlParser.parse("postgres://u:p@host:5432/db?sslmode=require");

        assertEquals("jdbc:postgresql://host:5432/db?sslmode=require", settings.url());
    }

    @Test
    void parse_nonPostgresScheme_throws() {
        assertThrows(IllegalArgumentException.class, () -> DatabaseUrlParser.parse("mysql://u:p@host/db"));
    }
}
