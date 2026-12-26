package com.momo.server.global.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.servers.Server;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@OpenAPIDefinition(
        info = @Info(
                title = "MOMO API",
                description = "공연 전의 설렘부터 공연 후의 여운까지, 함께하는 순간을 만드는 팀의 API입니다.",
                version = "v1"
        ),
        servers = @Server(url = "/", description = "현재 서버")
)
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Bearer 접두어 없이 액세스 토큰만 입력하세요."
)
public class SwaggerConfig {
}
