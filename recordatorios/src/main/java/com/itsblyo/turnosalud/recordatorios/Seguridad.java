package com.itsblyo.turnosalud.recordatorios;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/** Este servicio no ofrece API: solo su estado de salud es visible. */
@Configuration
class Seguridad {

    @Bean
    SecurityFilterChain reglas(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(r -> r.requestMatchers("/actuator/health/**").permitAll().anyRequest().denyAll()).build();
    }
}
