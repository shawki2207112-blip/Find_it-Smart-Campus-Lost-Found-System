package com.findit.config;

import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Render (and similar hosts) expose the database as one DATABASE_URL variable. When it is set, this configuration
 * builds the DataSource from it; otherwise Spring Boot uses SPRING_DATASOURCE_URL / _USERNAME / _PASSWORD.
 */
@Configuration
public class DatabaseUrlConfig {

    @Bean
    @ConditionalOnExpression("'${DATABASE_URL:}' != ''")
    public DataSource dataSource(@Value("${DATABASE_URL}") String databaseUrl) {
        DatabaseUrlParser.JdbcSettings settings = DatabaseUrlParser.parse(databaseUrl);
        return DataSourceBuilder.create()
                .url(settings.url())
                .username(settings.username())
                .password(settings.password())
                .build();
    }
}
