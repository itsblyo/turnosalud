create table aviso (
    cita_id     uuid        not null,
    tipo        text        not null check (tipo in ('CONFIRMACION', 'RECORDATORIO', 'CANCELACION')),
    paciente_id text        not null,
    inicio      timestamptz not null,
    enviar_en   timestamptz not null,
    enviado_en  timestamptz,
    intentos    int         not null default 0,
    primary key (cita_id, tipo) -- un mensaje repetido no genera otro correo
);
create index aviso_pendiente on aviso (enviar_en) where enviado_en is null;
