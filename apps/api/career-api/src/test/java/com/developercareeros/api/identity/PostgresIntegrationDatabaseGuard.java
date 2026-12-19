package com.developercareeros.api.identity;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

import java.util.regex.Pattern;

public final class PostgresIntegrationDatabaseGuard
        implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final Pattern DEDICATED_DATABASE_URL = Pattern.compile(
            "^jdbc:postgresql://[^/]+/career_api_it_test(?:\\?.*)?$"
    );

    @Override
    public void initialize(ConfigurableApplicationContext applicationContext) {
        Environment environment = applicationContext.getEnvironment();
        String url = environment.getProperty("spring.datasource.url", "");
        String username = environment.getProperty("spring.datasource.username", "");
        String password = environment.getProperty("spring.datasource.password", "");

        if (!DEDICATED_DATABASE_URL.matcher(url).matches()) {
            throw new IllegalStateException(
                    "PostgreSQL integration tests only permit the dedicated career_api_it_test database."
            );
        }
        if (username.isBlank() || password.isBlank()) {
            throw new IllegalStateException(
                    "PG_IT_DB_USERNAME and PG_IT_DB_PASSWORD must be configured for PostgreSQL integration tests."
            );
        }
    }
}
