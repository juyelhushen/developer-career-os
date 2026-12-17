package com.developercareeros.api.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI careerApiDocumentation() {
        return new OpenAPI()
                .info(new Info()
                        .title("Developer Career OS API")
                        .description(
                                "Core backend APIs for Developer Career OS"
                        )
                        .version("v1"));
    }
}