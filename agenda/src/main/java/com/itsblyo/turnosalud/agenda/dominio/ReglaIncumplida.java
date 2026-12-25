package com.itsblyo.turnosalud.agenda.dominio;

public class ReglaIncumplida extends RuntimeException {

    public ReglaIncumplida(String mensaje) {
        super(mensaje);
    }
}
