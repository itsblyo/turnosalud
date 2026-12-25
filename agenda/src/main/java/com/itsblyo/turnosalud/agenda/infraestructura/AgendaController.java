package com.itsblyo.turnosalud.agenda.infraestructura;

import com.itsblyo.turnosalud.agenda.aplicacion.AgendaService;
import com.itsblyo.turnosalud.agenda.dominio.Cita;
import com.itsblyo.turnosalud.agenda.dominio.Medico;
import com.itsblyo.turnosalud.agenda.dominio.NoEncontrado;
import com.itsblyo.turnosalud.agenda.dominio.ReglaIncumplida;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Agenda", description = "Turnos libres y reserva de citas")
@RestController
@RequestMapping("/api")
class AgendaController {

    private final AgendaService agenda;

    AgendaController(AgendaService agenda) {
        this.agenda = agenda;
    }

    record NuevaCita(@NotNull UUID medicoId, @Schema(example = "2030-01-07T09:00:00-05:00") @NotNull Instant inicio) {
    }

    @Operation(summary = "Ver los médicos")
    @GetMapping("/medicos")
    List<Medico> medicos() {
        return agenda.medicos();
    }

    @Operation(summary = "Ver los turnos libres de un día")
    @GetMapping("/medicos/{id}/turnos")
    List<Instant> turnos(@PathVariable UUID id, @RequestParam LocalDate dia) {
        return agenda.disponibles(id, dia);
    }

    @Operation(summary = "Reservar una cita")
    @PostMapping("/citas")
    ResponseEntity<Cita> reservar(Principal paciente, @Valid @RequestBody NuevaCita nueva) {
        var cita = agenda.reservar(paciente.getName(), nueva.medicoId(), nueva.inicio());
        return ResponseEntity.created(URI.create("/api/citas/" + cita.id())).body(cita);
    }

    @Operation(summary = "Ver mis citas")
    @GetMapping("/citas")
    List<Cita> misCitas(Principal paciente) {
        return agenda.misCitas(paciente.getName());
    }

    @Operation(summary = "Cancelar una cita", description = "Hasta 2 horas antes. El turno vuelve a quedar libre.")
    @DeleteMapping("/citas/{id}")
    Cita cancelar(Principal paciente, @PathVariable UUID id) {
        return agenda.cancelar(paciente.getName(), id);
    }

    @ExceptionHandler(ReglaIncumplida.class)
    ProblemDetail regla(ReglaIncumplida e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(NoEncontrado.class)
    ProblemDetail noExiste(NoEncontrado e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }
}
