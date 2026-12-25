package com.itsblyo.turnosalud.pacientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest(properties = "CLAVE_CIFRADO=c29sby1wYXJhLXBydWViYXMtYXV0b21hdGljYXMtMTI=")
@AutoConfigureMockMvc
class PacientesTest {

    private static final String DATOS = "{\"nombre\":\"Ana Prueba\",\"correo\":\"ana@ejemplo.test\"}";

    @TestConfiguration(proxyBeanMethods = false)
    static class Contenedores {
        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> basePostgres() {
            return new PostgreSQLContainer<>("postgres:17-alpine");
        }
    }

    @Autowired
    MockMvc web;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    Cifrador cifrador;

    @Test
    void enLaBaseNoSeLeeNadaPersonal() throws Exception {
        guardar("ana");
        byte[] crudo = jdbc.sql("select correo_cifrado from paciente where id = 'ana'").query(byte[].class).single();

        assertThat(new String(crudo, StandardCharsets.ISO_8859_1)).doesNotContain("ana@", "ejemplo");
        web.perform(get("/api/pacientes/yo").with(jwt().jwt(j -> j.subject("ana"))))
                .andExpect(jsonPath("$.correo").value("ana@ejemplo.test"));
    }

    @Test
    void unDatoCifradoNoSirveEnOtraFilaNiAlterado() {
        byte[] deAna = cifrador.cifrar("ana@ejemplo.test", "ana/correo");
        assertThatThrownBy(() -> cifrador.descifrar(deAna, "luis/correo")).isInstanceOf(IllegalStateException.class);
        deAna[deAna.length - 1] ^= 1;
        assertThatThrownBy(() -> cifrador.descifrar(deAna, "ana/correo")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void soloUnServicioAutorizadoLeeContactosYQuedaRegistrado() throws Exception {
        guardar("eva");
        web.perform(get("/api/pacientes/eva/contacto").with(jwt().jwt(j -> j.subject("curioso")))).andExpect(status().isForbidden());

        web.perform(get("/api/pacientes/eva/contacto").with(jwt().jwt(j -> j.subject("recordatorios"))
                        .authorities(new SimpleGrantedAuthority("ROLE_leer-contactos")))).andExpect(status().isOk());

        assertThat(jdbc.sql("select lector from acceso where paciente_id = 'eva'").query(String.class).list())
                .containsExactly("recordatorios");
    }

    @Test
    void entiendeLosRolesDeKeycloak() {
        var token = Jwt.withTokenValue("x").header("alg", "none")
                .claim("realm_access", Map.of("roles", List.of("leer-contactos"))).build();
        assertThat(Seguridad.roles(token)).extracting(Object::toString).containsExactly("ROLE_leer-contactos");
    }

    private void guardar(String id) throws Exception {
        web.perform(put("/api/pacientes/yo").with(jwt().jwt(j -> j.subject(id))).contentType(MediaType.APPLICATION_JSON)
                .content(DATOS)).andExpect(status().isOk());
    }
}
