create table paciente (
    id              text primary key, -- identificador que entrega Keycloak
    nombre_cifrado  bytea       not null,
    correo_cifrado  bytea       not null,
    actualizado_en  timestamptz not null default now()
);

-- Quién miró los datos de quién
create table acceso (
    id          bigint generated always as identity primary key,
    paciente_id text        not null,
    lector      text        not null,
    ocurrido    timestamptz not null default now()
);
