package com.itsblyo.turnosalud.agenda.aplicacion;

import com.itsblyo.turnosalud.agenda.dominio.Avisos;
import com.itsblyo.turnosalud.agenda.dominio.Cita;
import com.itsblyo.turnosalud.agenda.dominio.Citas;
import com.itsblyo.turnosalud.agenda.dominio.Horario;
import com.itsblyo.turnosalud.agenda.dominio.Medico;
import com.itsblyo.turnosalud.agenda.dominio.NoEncontrado;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.transaction.annotation.Transactional;

/** Casos de uso. Coordina el dominio y los puertos, sin saber de HTTP, SQL ni Redis. */
public class AgendaService {

    private final Citas citas;
    private final Avisos avisos;
    private final Clock reloj;

    public AgendaService(Citas citas, Avisos avisos, Clock reloj) {
        this.citas = citas;
        this.avisos = avisos;
        this.reloj = reloj;
    }

    public List<Medico> medicos() {
        return citas.medicos();
    }

    public List<Instant> disponibles(UUID medicoId, LocalDate dia) {
        exigirMedico(medicoId);
        var turnos = Horario.turnos(dia);
        if (turnos.isEmpty()) {
            return turnos;
        }
        var ahora = reloj.instant();
        var ocupados = new HashSet<>(citas.ocupados(medicoId, turnos.get(0), turnos.get(turnos.size() - 1).plus(Horario.TURNO)));
        return turnos.stream().filter(t -> t.isAfter(ahora) && !ocupados.contains(t)).toList();
    }

    @Transactional
    public Cita reservar(String pacienteId, UUID medicoId, Instant inicio) {
        exigirMedico(medicoId);
        var cita = Cita.reservar(medicoId, pacienteId, inicio, reloj.instant());
        citas.agregar(cita);
        avisos.citaCambio(cita);
        return cita;
    }

    @Transactional
    public Cita cancelar(String pacienteId, UUID citaId) {
        var actual = citas.paraCambiar(citaId).orElseThrow(() -> new NoEncontrado("Cita no encontrada"));
        var cancelada = actual.cancelar(pacienteId, reloj.instant());
        if (cancelada != actual) {
            citas.actualizar(cancelada);
            avisos.citaCambio(cancelada);
        }
        return cancelada;
    }

    public List<Cita> misCitas(String pacienteId) {
        return citas.dePaciente(pacienteId);
    }

    private void exigirMedico(UUID id) {
        if (!citas.existeMedico(id)) {
            throw new NoEncontrado("Médico no encontrado");
        }
    }
}
