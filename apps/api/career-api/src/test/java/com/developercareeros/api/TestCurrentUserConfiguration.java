package com.developercareeros.api;

import com.developercareeros.api.careerprofile.security.CurrentUserProvider;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.util.UUID;

@TestConfiguration(proxyBeanMethods = false)
public class TestCurrentUserConfiguration {

    @Bean
    @Primary
    CurrentUserProvider testCurrentUserProvider() {
        return () -> UUID.fromString("00000000-0000-0000-0000-000000000001");
    }
}
