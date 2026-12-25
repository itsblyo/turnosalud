package com.itsblyo.turnosalud.agenda.dominio;

public class NoEncontrado extends RuntimeException {

    public NoEncontrado(String mensaje) {
        super(mensaje);
    }
}
