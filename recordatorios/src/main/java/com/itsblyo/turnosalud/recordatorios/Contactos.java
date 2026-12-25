package com.itsblyo.turnosalud.recordatorios;

import java.util.Optional;

/** El correo se pide en el momento de enviar y no se guarda aquí. */
interface Contactos {

    Optional<Contacto> buscar(String pacienteId);

    record Contacto(String nombre, String correo) {
    }
}
