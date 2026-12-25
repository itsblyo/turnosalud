package com.itsblyo.turnosalud.agenda;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(title = "TurnoSalud · Agenda", version = "1.0", description = "Turnos libres y reserva de citas"),
        security = @SecurityRequirement(name = "acceso"))
@SecurityScheme(name = "acceso", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
class Documentacion {
}
