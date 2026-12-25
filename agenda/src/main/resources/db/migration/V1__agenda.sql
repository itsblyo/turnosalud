create extension if not exists btree_gist;

create table medico (
    id           uuid primary key,
    nombre       text not null,
    especialidad text not null
);

create table cita (
    id          uuid primary key,
    medico_id   uuid        not null references medico (id),
    paciente_id text        not null,
    inicio      timestamptz not null,
    fin         timestamptz not null check (fin > inicio),
    estado      text        not null check (estado in ('RESERVADA', 'CANCELADA')),
    -- La propia base impide que dos citas se crucen, sin importar cuántas réplicas reserven a la vez
    constraint medico_ocupado exclude using gist
        (medico_id with =, tstzrange(inicio, fin) with &&) where (estado = 'RESERVADA'),
    constraint paciente_ocupado exclude using gist
        (paciente_id with =, tstzrange(inicio, fin) with &&) where (estado = 'RESERVADA')
);

create table por_publicar (
    id    bigint generated always as identity primary key,
    datos jsonb not null
);

-- Médicos ficticios
insert into medico values
    ('0f8fad5b-d9cb-469f-a165-70867728950e', 'Médico de ejemplo 1', 'Medicina general'),
    ('7c9e6679-7425-40de-944b-e07fc1f90ae7', 'Médico de ejemplo 2', 'Pediatría');
