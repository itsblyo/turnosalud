package com.itsblyo.turnosalud.recordatorios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest(properties = {"SECRETO_RECORDATORIOS=no-se-usa", "turnosalud.lectura=100", "turnosalud.envio=100"})
class RecordatoriosTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Contenedores {
        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> basePostgres() {
            return new PostgreSQLContainer<>("postgres:17-alpine");
        }

        @Bean
        @ServiceConnection(name = "redis")
        GenericContainer<?> baseRedis() {
            return new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
        }

        @Bean
        GenericContainer<?> buzon() {
            return new GenericContainer<>("axllent/mailpit:v1.27").withExposedPorts(1025, 8025);
        }

        @Bean
        DynamicPropertyRegistrar correo(GenericContainer<?> buzon) {
            return r -> {
                r.add("spring.mail.host", buzon::getHost);
                r.add("spring.mail.port", () -> buzon.getMappedPort(1025));
            };
        }
    }

    @MockitoBean
    Contactos contactos;
    @Autowired
    StringRedisTemplate redis;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    GenericContainer<?> buzon;

    @BeforeEach
    void contacto() {
        when(contactos.buscar(anyString())).thenReturn(Optional.of(new Contactos.Contacto("Ana", "ana@ejemplo.test")));
    }

    @Test
    void confirmaUnaSolaVezYAlCancelarQuitaElRecordatorio() {
        var id = UUID.randomUUID();
        publicar(id, "RESERVADA");
        publicar(id, "RESERVADA");
        await().atMost(Duration.ofSeconds(20)).until(() -> tipos(id).equals(List.of("CONFIRMACION", "RECORDATORIO")));

        publicar(id, "CANCELADA");

        await().atMost(Duration.ofSeconds(20)).until(() -> tipos(id).equals(List.of("CANCELACION", "CONFIRMACION")));
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            var correos = RestClient.create("http://" + buzon.getHost() + ":" + buzon.getMappedPort(8025))
                    .get().uri("/api/v1/messages").retrieve().body(JsonNode.class);
            assertThat(correos.get("messages").findValuesAsText("Subject"))
                    .containsExactlyInAnyOrder("Tu cita quedó reservada", "Tu cita fue cancelada");
        });
    }

    @Test
    void siPacientesNoRespondeElAvisoQuedaPendiente() {
        when(contactos.buscar("sin-servicio")).thenThrow(new IllegalStateException("caído"));
        var id = UUID.randomUUID();
        redis.opsForStream().add("turnosalud:citas", Map.of("cita", """
                {"id":"%s","pacienteId":"sin-servicio","inicio":"%s","estado":"RESERVADA"}""".formatted(id, Instant.now().plusSeconds(3600))));

        await().atMost(Duration.ofSeconds(20)).until(() -> jdbc.sql(
                "select count(*) from aviso where cita_id = ? and intentos = 1 and enviado_en is null")
                .param(id).query(Long.class).single() == 1);
    }

    private void publicar(UUID id, String estado) {
        redis.opsForStream().add("turnosalud:citas", Map.of("cita", """
                {"id":"%s","pacienteId":"ana","inicio":"2035-01-08T14:00:00Z","estado":"%s","extra":1}""".formatted(id, estado)));
    }

    private List<String> tipos(UUID id) {
        return jdbc.sql("select tipo from aviso where cita_id = ? order by tipo").param(id).query(String.class).list();
    }
}
