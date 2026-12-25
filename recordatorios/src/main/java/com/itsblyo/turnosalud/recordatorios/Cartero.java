package com.itsblyo.turnosalud.recordatorios;

import jakarta.mail.MessagingException;
import java.io.UnsupportedEncodingException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.HtmlUtils;

/** Envía los correos que ya tocan. SKIP LOCKED permite tener varias réplicas sin duplicar envíos. */
@Component
class Cartero {

    private static final Logger log = LoggerFactory.getLogger(Cartero.class);
    private static final int MAX_INTENTOS = 6;
    private static final DateTimeFormatter FECHA = formato("EEEE d 'de' MMMM, h:mm a");
    private static final DateTimeFormatter DIA = formato("EEEE d 'de' MMMM");
    private static final DateTimeFormatter HORA = formato("h:mm a");
    private static final String PLANTILLA = """
            <div style="background:#e8f2fc;padding:32px 16px;font-family:'Segoe UI',Arial,sans-serif;color:#14263a">
              <div style="max-width:480px;margin:auto;background:#fff;border-radius:18px;padding:32px">
                <p style="margin:0;font-weight:700;color:#0b6bcb">TurnoSalud</p>
                <h1 style="margin:18px 0 6px;font-size:26px;line-height:1.2">%s</h1>
                <p style="margin:0 0 22px;font-size:16px">Hola, %s.</p>
                <div style="background:#0a3f78;color:#fff;border-radius:14px;padding:20px 22px">
                  <div style="font-size:21px;font-weight:600">%s</div>
                  <div style="font-size:17px;margin-top:4px">%s</div>
                </div>
                <p style="margin:22px 0 0;font-size:15px;color:#52667b">%s</p>
              </div>
            </div>
            """;

    private final JdbcClient jdbc;
    private final Contactos contactos;
    private final JavaMailSender correo;
    private final TransactionTemplate transaccion;
    private final String remitente;

    Cartero(JdbcClient jdbc, Contactos contactos, JavaMailSender correo, TransactionTemplate transaccion,
            @Value("${turnosalud.remitente}") String remitente) {
        this.jdbc = jdbc;
        this.contactos = contactos;
        this.correo = correo;
        this.transaccion = transaccion;
        this.remitente = remitente;
    }

    private record Aviso(UUID citaId, String tipo, String pacienteId, Instant inicio, int intentos) {
    }

    @Scheduled(fixedDelayString = "${turnosalud.envio:1000}")
    void repartir() {
        // Uno por transacción: si un correo falla, no arrastra a los demás
        while (Boolean.TRUE.equals(transaccion.execute(t -> enviarSiguiente()))) {
            Thread.onSpinWait();
        }
    }

    private boolean enviarSiguiente() {
        var siguiente = jdbc.sql("""
                        select cita_id, tipo, paciente_id, inicio, intentos from aviso
                        where enviado_en is null and enviar_en <= now() and intentos < ?
                        order by enviar_en limit 1 for update skip locked
                        """).param(MAX_INTENTOS)
                .query((f, n) -> new Aviso(f.getObject(1, UUID.class), f.getString(2), f.getString(3),
                        f.getTimestamp(4).toInstant(), f.getInt(5))).optional();
        if (siguiente.isEmpty()) {
            return false;
        }
        var a = siguiente.get();
        try {
            var contacto = contactos.buscar(a.pacienteId())
                    .orElseThrow(() -> new IllegalStateException("el paciente no registró su correo"));
            var mensaje = correo.createMimeMessage();
            var partes = new MimeMessageHelper(mensaje, true, "UTF-8");
            partes.setFrom(remitente, "TurnoSalud");
            partes.setTo(contacto.correo());
            partes.setSubject(asunto(a.tipo()));
            partes.setText("Hola, " + contacto.nombre() + ".\n\n" + asunto(a.tipo()) + ": " + FECHA.format(a.inicio())
                    + "\n\nTurnoSalud", plantilla(contacto.nombre(), a));
            correo.send(mensaje);
            jdbc.sql("update aviso set enviado_en = now() where cita_id = ? and tipo = ?").params(a.citaId(), a.tipo()).update();
        } catch (RuntimeException | MessagingException | UnsupportedEncodingException e) {
            // Espera cada vez más: 10 s, 20 s, 40 s...
            long espera = 10L << a.intentos();
            log.warn("No se envió el aviso de {}: {}. Se reintenta en {} s", a.citaId(), e.getMessage(), espera);
            jdbc.sql("""
                    update aviso set intentos = intentos + 1, enviar_en = now() + make_interval(secs => ?)
                    where cita_id = ? and tipo = ?
                    """).params(espera, a.citaId(), a.tipo()).update();
        }
        return true;
    }

    private static DateTimeFormatter formato(String patron) {
        return DateTimeFormatter.ofPattern(patron, Locale.forLanguageTag("es-PE")).withZone(ZoneId.of("America/Lima"));
    }

    private static String plantilla(String nombre, Aviso a) {
        // El nombre lo escribe el paciente: sin escapar podría meter HTML en el correo
        return PLANTILLA.formatted(asunto(a.tipo()), HtmlUtils.htmlEscape(nombre), DIA.format(a.inicio()),
                HORA.format(a.inicio()), "CANCELACION".equals(a.tipo())
                        ? "El turno quedó libre. Puedes reservar otro cuando quieras."
                        : "Si no puedes venir, cancela hasta 2 horas antes.");
    }

    private static String asunto(String tipo) {
        return switch (tipo) {
            case "CONFIRMACION" -> "Tu cita quedó reservada";
            case "RECORDATORIO" -> "Recuerda tu cita";
            default -> "Tu cita fue cancelada";
        };
    }
}
