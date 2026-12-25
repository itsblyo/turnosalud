package com.itsblyo.turnosalud.agenda.infraestructura;

import com.itsblyo.turnosalud.agenda.dominio.Cita;
import com.itsblyo.turnosalud.agenda.dominio.Citas;
import com.itsblyo.turnosalud.agenda.dominio.Medico;
import com.itsblyo.turnosalud.agenda.dominio.ReglaIncumplida;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class CitasPostgres implements Citas {

    private final JdbcClient jdbc;

    CitasPostgres(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Medico> medicos() {
        return jdbc.sql("select id, nombre, especialidad from medico order by nombre").query(Medico.class).list();
    }

    @Override
    public boolean existeMedico(UUID medicoId) {
        return jdbc.sql("select exists (select 1 from medico where id = ?)").param(medicoId).query(Boolean.class).single();
    }

    @Override
    public void agregar(Cita c) {
        try {
            jdbc.sql("insert into cita (id, medico_id, paciente_id, inicio, fin, estado) values (?, ?, ?, ?, ?, ?)")
                    .params(c.id(), c.medicoId(), c.pacienteId(), Timestamp.from(c.inicio()), Timestamp.from(c.fin()),
                            c.estado().name()).update();
        } catch (DataIntegrityViolationException e) {
            var causa = String.valueOf(e.getMostSpecificCause().getMessage());
            if (causa.contains("medico_ocupado")) {
                throw new ReglaIncumplida("Ese turno ya fue tomado");
            }
            if (causa.contains("paciente_ocupado")) {
                throw new ReglaIncumplida("Ya tienes otra cita a esa hora");
            }
            throw e;
        }
    }

    @Override
    public void actualizar(Cita c) {
        jdbc.sql("update cita set estado = ? where id = ?").params(c.estado().name(), c.id()).update();
    }

    @Override
    public Optional<Cita> paraCambiar(UUID id) {
        return jdbc.sql("select * from cita where id = ? for update").param(id).query(CitasPostgres::leer).optional();
    }

    @Override
    public List<Cita> dePaciente(String pacienteId) {
        return jdbc.sql("select * from cita where paciente_id = ? order by inicio desc limit 50").param(pacienteId)
                .query(CitasPostgres::leer).list();
    }

    @Override
    public List<Instant> ocupados(UUID medicoId, Instant desde, Instant hasta) {
        return jdbc.sql("""
                        select inicio from cita where medico_id = ? and estado = 'RESERVADA'
                        and tstzrange(inicio, fin) && tstzrange(?, ?)
                        """).params(medicoId, Timestamp.from(desde), Timestamp.from(hasta))
                .query((f, n) -> f.getTimestamp(1).toInstant()).list();
    }

    private static Cita leer(ResultSet f, int n) throws SQLException {
        return new Cita(f.getObject("id", UUID.class), f.getObject("medico_id", UUID.class), f.getString("paciente_id"),
                f.getTimestamp("inicio").toInstant(), f.getTimestamp("fin").toInstant(),
                Cita.Estado.valueOf(f.getString("estado")));
    }
}
