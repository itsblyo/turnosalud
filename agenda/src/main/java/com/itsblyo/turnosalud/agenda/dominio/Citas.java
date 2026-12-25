package com.itsblyo.turnosalud.agenda.dominio;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Puerto de salida: el dominio dice qué necesita, y un adaptador decide cómo guardarlo. */
public interface Citas {

    List<Medico> medicos();

    boolean existeMedico(UUID medicoId);

    /** Lanza {@link ReglaIncumplida} si el turno acaba de ser tomado. */
    void agregar(Cita cita);

    void actualizar(Cita cita);

    /** Bloquea la cita hasta el final de la transacción. */
    Optional<Cita> paraCambiar(UUID id);

    List<Cita> dePaciente(String pacienteId);

    List<Instant> ocupados(UUID medicoId, Instant desde, Instant hasta);
}
