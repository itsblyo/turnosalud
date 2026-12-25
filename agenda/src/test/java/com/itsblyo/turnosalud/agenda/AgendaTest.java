package com.itsblyo.turnosalud.agenda;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.itsblyo.turnosalud.agenda.aplicacion.AgendaService;
import com.itsblyo.turnosalud.agenda.dominio.ReglaIncumplida;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
class AgendaTest {

    private static final UUID MEDICO = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e");
    private static final Instant TURNO = Instant.parse("2030-01-07T14:00:00Z");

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
    }

    @Autowired
    AgendaService agenda;
    @Autowired
    MockMvc web;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    StringRedisTemplate redis;

    @BeforeEach
    void limpiar() {
        jdbc.sql("delete from cita").update();
    }

    @Test
    void siVeintePersonasPidenElMismoTurnoSoloUnaLoConsigue() throws Exception {
        var hilos = Executors.newFixedThreadPool(20);
        try {
            List<Callable<Boolean>> tareas = IntStream.range(0, 20).mapToObj(i -> (Callable<Boolean>) () -> {
                try {
                    agenda.reservar("paciente-" + i, MEDICO, TURNO);
                    return true;
                } catch (ReglaIncumplida e) {
                    return false;
                }
            }).toList();
            long ganadores = 0;
            for (var f : hilos.invokeAll(tareas)) {
                ganadores += f.get() ? 1 : 0;
            }
            assertThat(ganadores).isEqualTo(1);
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    void alCancelarElTurnoVuelveAEstarLibre() throws Exception {
        var ruta = "/api/medicos/" + MEDICO + "/turnos?dia=2030-01-07";
        var cita = agenda.reservar("ana", MEDICO, TURNO);
        web.perform(get(ruta).with(jwt())).andExpect(jsonPath("$.length()").value(19));

        web.perform(delete("/api/citas/" + cita.id()).with(jwt().jwt(j -> j.subject("luis")))).andExpect(status().isNotFound());
        web.perform(delete("/api/citas/" + cita.id()).with(jwt().jwt(j -> j.subject("ana"))))
                .andExpect(jsonPath("$.estado").value("CANCELADA"));

        web.perform(get(ruta).with(jwt())).andExpect(jsonPath("$.length()").value(20));
        assertThat(agenda.reservar("luis", MEDICO, TURNO).pacienteId()).isEqualTo("luis");
    }

    @Test
    void reservaPorLaApiYAvisaPorRedis() throws Exception {
        web.perform(post("/api/citas").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        web.perform(post("/api/citas").with(jwt().jwt(j -> j.subject("aviso"))).contentType(MediaType.APPLICATION_JSON)
                .content("{\"medicoId\":\"" + MEDICO + "\",\"inicio\":\"2030-01-08T09:00:00-05:00\"}")).andExpect(status().isCreated());

        await().atMost(Duration.ofSeconds(10)).until(() -> redis.opsForStream()
                .range("turnosalud:citas", org.springframework.data.domain.Range.unbounded()).stream()
                .anyMatch(r -> r.getValue().toString().contains("aviso")));
        assertThat(jdbc.sql("select count(*) from por_publicar").query(Long.class).single()).isZero();
    }
}
