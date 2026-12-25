package com.itsblyo.turnosalud.agenda.dominio;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Stream;

/** Atención de lunes a sábado, de 8:00 a 18:00 en hora de Lima, en turnos de 30 minutos. */
public final class Horario {

    public static final ZoneId ZONA = ZoneId.of("America/Lima");
    public static final Duration TURNO = Duration.ofMinutes(30);
    private static final LocalTime ABRE = LocalTime.of(8, 0);
    private static final LocalTime CIERRA = LocalTime.of(18, 0);

    private Horario() {
    }

    public static void validar(Instant inicio, Instant ahora) {
        if (!inicio.isAfter(ahora)) {
            throw new ReglaIncumplida("La cita debe ser en el futuro");
        }
        if (!turnos(inicio.atZone(ZONA).toLocalDate()).contains(inicio)) {
            throw new ReglaIncumplida("Los turnos son cada 30 minutos, de lunes a sábado de 8:00 a 18:00");
        }
    }

    public static List<Instant> turnos(LocalDate dia) {
        if (dia.getDayOfWeek() == DayOfWeek.SUNDAY) {
            return List.of();
        }
        return Stream.iterate(ABRE, h -> h.isBefore(CIERRA), h -> h.plus(TURNO))
                .map(h -> dia.atTime(h).atZone(ZONA).toInstant()).toList();
    }
}
