package com.firstclub.membership.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI membershipOpenAPI() {
        return new OpenAPI().info(new Info()
                .title("Membership Program API")
                .version("v1")
                .description("Tiered membership program: plans, tiers, subscriptions, "
                        + "and event-driven tier evaluation. PROD: would sit behind an "
                        + "API gateway handling auth/authz."));
    }
}
