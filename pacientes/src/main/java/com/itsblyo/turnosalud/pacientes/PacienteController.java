package com.itsblyo.turnosalud.pacientes;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@Tag(name = "Pacientes", description = "Datos personales, cifrados en la base")
@RestController
@RequestMapping("/api/pacientes")
public class PacienteController {

    private final JdbcClient jdbc;
    private final Cifrador cifrador;

    PacienteController(JdbcClient jdbc, Cifrador cifrador) {
        this.jdbc = jdbc;
        this.cifrador = cifrador;
    }

    public record Contacto(@NotBlank @Size(max = 120) String nombre, @NotBlank @Email @Size(max = 200) String correo) {
        /** Para que los datos personales no terminen en un registro por accidente. */
        @Override
        public String toString() {
            return "Contacto[oculto]";
        }
    }

    @Operation(summary = "Guardar mis datos")
    @PutMapping("/yo")
    public Contacto guardar(Principal yo, @Valid @RequestBody Contacto c) {
        jdbc.sql("""
                insert into paciente (id, nombre_cifrado, correo_cifrado) values (?, ?, ?)
                on conflict (id) do update set nombre_cifrado = excluded.nombre_cifrado,
                    correo_cifrado = excluded.correo_cifrado, actualizado_en = now()
                """).params(yo.getName(), cifrador.cifrar(c.nombre(), yo.getName() + "/nombre"),
                cifrador.cifrar(c.correo(), yo.getName() + "/correo")).update();
        return c;
    }

    @Operation(summary = "Ver mis datos")
    @GetMapping("/yo")
    public Contacto ver(Principal yo) {
        return leer(yo.getName());
    }

    @Operation(summary = "Leer un contacto", description = "Solo para servicios autorizados. Cada lectura queda registrada.")
    @PreAuthorize("hasRole('leer-contactos')")
    @GetMapping("/{id}/contacto")
    @Transactional
    public Contacto contacto(Principal lector, @PathVariable String id) {
        var contacto = leer(id);
        jdbc.sql("insert into acceso (paciente_id, lector) values (?, ?)").params(id, lector.getName()).update();
        return contacto;
    }

    private Contacto leer(String id) {
        return jdbc.sql("select nombre_cifrado, correo_cifrado from paciente where id = ?").param(id)
                .query((f, n) -> new Contacto(cifrador.descifrar(f.getBytes(1), id + "/nombre"),
                        cifrador.descifrar(f.getBytes(2), id + "/correo"))).optional()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No hay datos registrados"));
    }
}
