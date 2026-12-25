package com.itsblyo.turnosalud.agenda.infraestructura;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsblyo.turnosalud.agenda.dominio.Avisos;
import com.itsblyo.turnosalud.agenda.dominio.Cita;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Guarda el aviso junto con la cita y después lo pasa a Redis Streams. Si Redis cae, espera. */
@Component
class AvisosRedis implements Avisos {

    static final String FLUJO = "turnosalud:citas";
    private static final Logger log = LoggerFactory.getLogger(AvisosRedis.class);

    private final JdbcClient jdbc;
    private final ObjectMapper json;
    private final StringRedisTemplate redis;
    private final TransactionTemplate transaccion;

    AvisosRedis(JdbcClient jdbc, ObjectMapper json, StringRedisTemplate redis, TransactionTemplate transaccion) {
        this.jdbc = jdbc;
        this.json = json;
        this.redis = redis;
        this.transaccion = transaccion;
    }

    private record Pendiente(long id, String datos) {
    }

    @Override
    public void citaCambio(Cita cita) {
        try {
            jdbc.sql("insert into por_publicar (datos) values (?::jsonb)").param(json.writeValueAsString(cita)).update();
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    @Scheduled(fixedDelayString = "${turnosalud.relevo:500}")
    void enviar() {
        try {
            transaccion.executeWithoutResult(t -> {
                // El bloqueo de tabla deja enviar a una sola réplica, para respetar el orden
                if (!jdbc.sql("select pg_try_advisory_xact_lock(7201003)").query(Boolean.class).single()) {
                    return;
                }
                jdbc.sql("select id, datos from por_publicar order by id limit 200").query(Pendiente.class).list()
                        .forEach(p -> {
                            redis.opsForStream().add(StreamRecords.mapBacked(Map.of("cita", p.datos())).withStreamKey(FLUJO));
                            jdbc.sql("delete from por_publicar where id = ?").param(p.id()).update();
                        });
            });
        } catch (Exception e) {
            log.warn("No se pudo avisar, se reintentará: {}", e.getMessage());
        }
    }
}
