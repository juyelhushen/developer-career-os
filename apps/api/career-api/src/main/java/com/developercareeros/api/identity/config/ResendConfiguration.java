package com.developercareeros.api.identity.config;

import com.developercareeros.api.identity.service.impl.ResendEmailSender;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.net.URI;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
@Profile("(prod | resend) & !test")
@EnableConfigurationProperties(ResendProperties.class)
public class ResendConfiguration {

    @Bean
    ResendEmailSender resendEmailSender(ResendProperties properties, IdentityProperties identityProperties,
                                        Environment environment) {
        URI frontend = URI.create(properties.frontendBaseUrl());
        if (!"https".equalsIgnoreCase(frontend.getScheme())
                && !environment.acceptsProfiles(Profiles.of("dev & !prod"))) {
            throw new IllegalStateException("Email frontend base URL must use HTTPS outside development.");
        }
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        RestClient client = RestClient.builder()
                .baseUrl("https://api.resend.com")
                .requestFactory(requestFactory)
                .build();
        return new ResendEmailSender(properties, identityProperties, client);
    }
}
