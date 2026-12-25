package com.itsblyo.turnosalud.agenda.dominio;

/** Puerto de salida para contar a otros servicios lo que pasó con una cita. */
public interface Avisos {

    void citaCambio(Cita cita);
}
