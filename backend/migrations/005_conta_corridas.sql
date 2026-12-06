-- Conta com e-mail e senha (opcional para quem já usava anônimo: o registro
-- liga e-mail e senha ao mesmo usuário, e os pontos ficam).
alter table users add column email text;
alter table users add column password_hash text;
create unique index users_email on users (email) where email is not null;

-- Veículo e configuração do motorista (o app manda o JSON inteiro).
alter table users add column vehicle jsonb;
alter table users add column vehicle_updated_at timestamptz;

-- Extrato de corridas. O id vem do app (uuid) para o envio poder se repetir sem duplicar.
create table rides (
  id           uuid primary key,
  user_id      uuid not null references users (id) on delete cascade,
  started_at   timestamptz not null,
  platform     text not null,
  amount_cents integer not null,
  distance_m   integer not null,
  pickup_m     integer not null default 0,
  minutes      integer,
  origin       text not null default 'manual',
  created_at   timestamptz not null,
  updated_at   timestamptz not null,
  deleted_at   timestamptz
);
create index rides_user_started on rides (user_id, started_at desc);
