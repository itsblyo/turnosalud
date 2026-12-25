package com.itsblyo.turnosalud.agenda.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CitaTest {

    private static final Instant AHORA = Instant.parse("2030-01-04T15:00:00Z");
    private static final Instant LUNES_9AM_LIMA = Instant.parse("2030-01-07T14:00:00Z");

    @Test
    void reservaEnHoraDeLimaYDuraMediaHora() {
        var cita = reservar(LUNES_9AM_LIMA);
        assertThat(Duration.between(cita.inicio(), cita.fin())).hasMinutes(30);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "2030-01-06T14:00:00Z",  // domingo
            "2030-01-07T12:30:00Z",  // 7:30 en Lima
            "2030-01-07T23:00:00Z",  // 18:00 en Lima, ya cerró
            "2030-01-07T14:10:00Z",  // no es un turno de 30 minutos
            "2030-01-03T14:00:00Z"}) // ya pasó
    void rechazaHorariosInvalidos(Instant inicio) {
        assertThatThrownBy(() -> reservar(inicio)).isInstanceOf(ReglaIncumplida.class);
    }

    @Test
    void seCancelaHastaDosHorasAntesYSoloElDueno() {
        var cita = reservar(LUNES_9AM_LIMA);
        assertThat(cita.cancelar("ana", LUNES_9AM_LIMA.minus(Duration.ofHours(2))).estado())
                .isEqualTo(Cita.Estado.CANCELADA);
        assertThatThrownBy(() -> cita.cancelar("ana", LUNES_9AM_LIMA.minus(Duration.ofMinutes(119))))
                .isInstanceOf(ReglaIncumplida.class);
        assertThatThrownBy(() -> cita.cancelar("luis", AHORA)).isInstanceOf(NoEncontrado.class);
    }

    @Test
    void unDiaTieneVeinteTurnosYElDomingoNinguno() {
        assertThat(Horario.turnos(LocalDate.of(2030, 1, 7))).hasSize(20).startsWith(LUNES_9AM_LIMA.minusSeconds(3600));
        assertThat(Horario.turnos(LocalDate.of(2030, 1, 6))).isEmpty();
    }

    private static Cita reservar(Instant inicio) {
        return Cita.reservar(UUID.randomUUID(), "ana", inicio, AHORA);
    }
}
