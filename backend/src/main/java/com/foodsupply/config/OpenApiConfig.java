package com.foodsupply.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口文档配置。加了 bearer 认证方案，Swagger UI 右上角的 Authorize
 * 里填一次 token 就能直接调受保护接口，不用手工加 header。
 */
@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME = "bearerAuth";

    @Bean
    public OpenAPI foodSupplyOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("食品供货订单管理系统 API")
                        .version("1.0.0")
                        .description("采购计划 → 按供货商拆单 → 接单/送达/收货 → 月结"))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME))
                .components(new Components().addSecuritySchemes(SECURITY_SCHEME,
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
