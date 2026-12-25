package com.itsblyo.turnosalud.agenda.dominio;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

public record Cita(UUID id, UUID medicoId, String pacienteId, Instant inicio, Instant fin, Estado estado) {

    private static final Duration ANTICIPACION = Duration.ofHours(2);

    public enum Estado { RESERVADA, CANCELADA }

    public static Cita reservar(UUID medicoId, String pacienteId, Instant inicio, Instant ahora) {
        Horario.validar(inicio, ahora);
        return new Cita(UUID.randomUUID(), medicoId, pacienteId, inicio, inicio.plus(Horario.TURNO), Estado.RESERVADA);
    }

    public Cita cancelar(String quien, Instant ahora) {
        if (!pacienteId.equals(quien)) {
            // Igual que si no existiera: no se confirma que la cita es de otra persona
            throw new NoEncontrado("Cita no encontrada");
        }
        if (estado == Estado.CANCELADA) {
            return this;
        }
        if (Duration.between(ahora, inicio).compareTo(ANTICIPACION) < 0) {
            throw new ReglaIncumplida("Solo se puede cancelar hasta 2 horas antes");
        }
        return new Cita(id, medicoId, pacienteId, inicio, fin, Estado.CANCELADA);
    }
}
