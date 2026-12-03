package com.connectflow.backend.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;

@Configuration
public class DatabaseConfig {

    private static final Logger log = LoggerFactory.getLogger(DatabaseConfig.class);

    @Bean
    Clock applicationClock() {
        return Clock.systemUTC();
    }

    @Bean
    @Primary
    ObjectMapper auditObjectMapper() {
        return new ObjectMapper().findAndRegisterModules();
    }

    @Bean
    @Primary
    DataSource dataSource(Environment env) {
        String rawUrl = firstNonBlank(
                env.getProperty("SPRING_DATASOURCE_URL"),
                env.getProperty("DATABASE_URL"),
                env.getProperty("DB_URL"),
                env.getProperty("spring.datasource.url"),
                "jdbc:postgresql://localhost:5432/connectflow_crm"
        );
        String username = firstNonBlank(
                env.getProperty("SPRING_DATASOURCE_USERNAME"),
                env.getProperty("DB_USERNAME"),
                env.getProperty("PGUSER"),
                env.getProperty("spring.datasource.username"),
                "postgres"
        );
        String password = firstNonBlank(
                env.getProperty("SPRING_DATASOURCE_PASSWORD"),
                env.getProperty("DB_PASSWORD"),
                env.getProperty("PGPASSWORD"),
                env.getProperty("spring.datasource.password"),
                "root"
        );

        String jdbcUrl = rawUrl.trim();
        if (jdbcUrl.startsWith("postgres://") || jdbcUrl.startsWith("postgresql://")) {
            URI uri = URI.create(jdbcUrl);
            String userInfo = uri.getRawUserInfo();
            if (userInfo != null && !userInfo.isBlank()) {
                String[] parts = userInfo.split(":", 2);
                if (parts.length >= 1 && !parts[0].isBlank()) {
                    username = URLDecoder.decode(parts[0], StandardCharsets.UTF_8);
                }
                if (parts.length == 2 && !parts[1].isBlank()) {
                    password = URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
                }
            }
            String host = uri.getHost();
            if (host != null && !host.isBlank()) {
                int port = uri.getPort() > 0 ? uri.getPort() : 5432;
                String path = uri.getPath() != null ? uri.getPath() : "";
                String query = uri.getRawQuery();
                jdbcUrl = "jdbc:postgresql://" + host + ":" + port + path
                        + (query != null && !query.isBlank() ? "?" + query : "");
            }
        }

        if (jdbcUrl.contains(".render.com") && !jdbcUrl.contains("sslmode=")) {
            jdbcUrl += (jdbcUrl.contains("?") ? "&" : "?") + "sslmode=require";
        }
        if (jdbcUrl.startsWith("jdbc:postgresql:")) {
            if (!jdbcUrl.contains("connectTimeout=")) {
                jdbcUrl += (jdbcUrl.contains("?") ? "&" : "?") + "connectTimeout=10";
            }
            if (!jdbcUrl.contains("socketTimeout=")) {
                jdbcUrl += (jdbcUrl.contains("?") ? "&" : "?") + "socketTimeout=20";
            }
        }

        log.info("Configuring PostgreSQL DataSource -> url={}, user={}", jdbcUrl, username);

        DataSourceProperties props = new DataSourceProperties();
        props.setUrl(jdbcUrl);
        props.setUsername(username);
        props.setPassword(password);
        if (jdbcUrl.startsWith("jdbc:postgresql:")) {
            props.setDriverClassName("org.postgresql.Driver");
        }
        HikariDataSource dataSource = props.initializeDataSourceBuilder()
                .type(HikariDataSource.class)
                .build();
        dataSource.setMaximumPoolSize(3);
        dataSource.setMinimumIdle(1);
        dataSource.setConnectionTimeout(15000);
        dataSource.setIdleTimeout(300000);
        dataSource.setMaxLifetime(600000);
        return dataSource;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }
}
