package com.itsblyo.turnosalud.agenda.dominio;

import java.util.UUID;

public record Medico(UUID id, String nombre, String especialidad) {
}
