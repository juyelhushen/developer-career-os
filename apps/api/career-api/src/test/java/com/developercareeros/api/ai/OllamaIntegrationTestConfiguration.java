package com.developercareeros.api.ai;

import org.springframework.boot.restclient.RestClientCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.JdkClientHttpRequestFactory;

import java.net.http.HttpClient;
import java.time.Duration;

@TestConfiguration(proxyBeanMethods = false)
public class OllamaIntegrationTestConfiguration {

    @Bean
    RestClientCustomizer ollamaIntegrationRequestTimeouts() {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(5))
                        .build()
        );
        requestFactory.setReadTimeout(Duration.ofSeconds(120));
        return builder -> builder.requestFactory(requestFactory);
    }
}
