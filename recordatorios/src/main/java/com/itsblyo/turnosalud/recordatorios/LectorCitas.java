package com.itsblyo.turnosalud.recordatorios;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lee las citas desde Redis Streams. Primero repasa lo que quedó sin confirmar (por ejemplo,
 * tras un corte) y luego lo nuevo. Confirma solo cuando ya está guardado en la base.
 */
@Component
class LectorCitas {

    static final String FLUJO = "turnosalud:citas";
    private static final String GRUPO = "recordatorios";
    private static final Duration ANTES = Duration.ofHours(24);
    private static final Logger log = LoggerFactory.getLogger(LectorCitas.class);

    private final StringRedisTemplate redis;
    private final JdbcClient jdbc;
    private final ObjectMapper json;
    private final TransactionTemplate transaccion;
    private boolean grupoListo;

    LectorCitas(StringRedisTemplate redis, JdbcClient jdbc, ObjectMapper json, TransactionTemplate transaccion) {
        this.redis = redis;
        this.jdbc = jdbc;
        this.json = json;
        this.transaccion = transaccion;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Cita(UUID id, String pacienteId, Instant inicio, String estado) {
    }

    @Scheduled(fixedDelayString = "${turnosalud.lectura:500}")
    void leer() {
        try {
            crearGrupo();
            procesar(ReadOffset.from("0"));
            procesar(ReadOffset.lastConsumed());
        } catch (Exception e) {
            grupoListo = false;
            log.warn("No se pudo leer el flujo, se reintentará: {}", e.getMessage());
        }
    }

    private void procesar(ReadOffset desde) {
        List<MapRecord<String, Object, Object>> lote = redis.opsForStream().read(Consumer.from(GRUPO, "lector"),
                StreamReadOptions.empty().count(100), StreamOffset.create(FLUJO, desde));
        if (lote == null) {
            return;
        }
        for (var mensaje : lote) {
            try {
                var cita = json.readValue(String.valueOf(mensaje.getValue().get("cita")), Cita.class);
                transaccion.executeWithoutResult(t -> programar(cita));
            } catch (JsonProcessingException e) {
                log.error("Mensaje ilegible {}: se aparta", mensaje.getId());
                redis.opsForStream().add(FLUJO + ":errores", mensaje.getValue());
            }
            redis.opsForStream().acknowledge(GRUPO, mensaje);
        }
    }

    private void programar(Cita c) {
        var ahora = Instant.now();
        if ("RESERVADA".equals(c.estado())) {
            agregar(c, "CONFIRMACION", ahora);
            // Si falta menos de un día, basta con la confirmación
            if (c.inicio().minus(ANTES).isAfter(ahora)) {
                agregar(c, "RECORDATORIO", c.inicio().minus(ANTES));
            }
        } else {
            jdbc.sql("delete from aviso where cita_id = ? and tipo = 'RECORDATORIO' and enviado_en is null").param(c.id()).update();
            agregar(c, "CANCELACION", ahora);
        }
    }

    private void agregar(Cita c, String tipo, Instant cuando) {
        jdbc.sql("""
                insert into aviso (cita_id, tipo, paciente_id, inicio, enviar_en) values (?, ?, ?, ?, ?)
                on conflict do nothing
                """).params(c.id(), tipo, c.pacienteId(), Timestamp.from(c.inicio()), Timestamp.from(cuando)).update();
    }

    private void crearGrupo() {
        if (grupoListo) {
            return;
        }
        try {
            redis.opsForStream().createGroup(FLUJO, ReadOffset.from("0"), GRUPO);
        } catch (RedisSystemException e) {
            if (!String.valueOf(e.getMostSpecificCause().getMessage()).contains("BUSYGROUP")) {
                throw e;
            }
        }
        grupoListo = true;
    }
}
