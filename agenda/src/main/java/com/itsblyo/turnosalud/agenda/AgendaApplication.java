package com.itsblyo.turnosalud.agenda;

import com.itsblyo.turnosalud.agenda.aplicacion.AgendaService;
import com.itsblyo.turnosalud.agenda.dominio.Avisos;
import com.itsblyo.turnosalud.agenda.dominio.Citas;
import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AgendaApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgendaApplication.class, args);
    }

    /** El caso de uso no lleva anotaciones de Spring: se conecta desde aquí. */
    @Bean
    AgendaService agendaService(Citas citas, Avisos avisos, Clock reloj) {
        return new AgendaService(citas, avisos, reloj);
    }

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }
}
