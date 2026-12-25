# TurnoSalud

Citas médicas con arquitectura hexagonal, inicio de sesión con Keycloak y datos personales cifrados.

> Proyecto personal. La empresa, los datos y los usuarios son ficticios.

![Reserva de citas](docs/panel.png)

## Arquitectura

```mermaid
flowchart LR
  P[Paciente] --> K[Keycloak]
  P --> A[Agenda] & D[Pacientes]
  A -- Redis Streams --> R[Recordatorios]
  R -- token propio --> D
  R -- SMTP --> C[Correo]
  A --- B1[(PostgreSQL)]
  D --- B2[(PostgreSQL<br/>cifrado)]
  R --- B3[(PostgreSQL)]
```

## Decisiones

- **Hexagonal y verificada.** El dominio solo conoce Java. [ArchUnit](agenda/src/test/java/com/itsblyo/turnosalud/agenda/ArquitecturaTest.java) rompe la compilación si alguien mezcla las capas.
- **Sin citas cruzadas.** Una restricción `EXCLUDE` de PostgreSQL lo impide, sin importar cuántas réplicas reserven a la vez.
- **Datos cifrados.** AES-256-GCM, atado al paciente y al campo: un dato copiado a otra fila no se puede leer.
- **Sesión segura en el navegador.** OpenID Connect con código de autorización y PKCE. El token vive solo en memoria.
- **Acceso entre servicios.** Recordatorios pide su propio token a Keycloak, y cada lectura de un contacto queda registrada.
- **Correos sin duplicados.** Los reintentos esperan cada vez más. El correo se consulta al enviar y no se guarda.

<img src="docs/correo.png" alt="Correo de confirmación" width="420">

## Cómo correrlo

Necesitas Docker y, para la demo, Node 18 o superior.

```bash
cp .env.example .env   # y cambia los valores
docker compose up -d --build --wait
node scripts/datos.mjs  # llena el panel con datos inventados
```

Abre http://localhost:9180 y entra como `ana` o `luis`. La clave es el valor de `DEMO_CLAVE` en tu `.env`.

Swagger en http://localhost:9180/swagger-ui.html, Keycloak en http://localhost:9181 y los correos en http://localhost:9190.

La clave de cifrado se genera con `openssl rand -base64 32`.

## Pruebas

```bash
mvn verify            # usa Testcontainers: solo necesita Java 17, Maven y Docker
node scripts/demo.mjs # recorre el sistema ya levantado
```


## Límites conocidos

- La clave de cifrado llega por variable de entorno, sin rotación. En producción usaría un KMS.
- Keycloak corre en modo de desarrollo.
- Un correo podría repetirse si el servicio cae justo después de enviarlo.

**Stack:** Java 17, Spring Boot 3.5, Keycloak (OAuth 2.0 / OIDC), PostgreSQL, Redis Streams, ArchUnit, Flyway, Docker.
