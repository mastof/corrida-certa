-- Painel de administração (caminho secreto, login próprio com 2FA) e relatórios de erro do app.

-- Último acesso (atualizado no máximo 1x por hora) e Pro por cortesia (o M5 soma a assinatura da Play Store).
alter table users add column if not exists last_seen_at timestamptz;
alter table users add column if not exists pro_until timestamptz;
alter table users add column if not exists pro_source text check (pro_source is null or pro_source in ('cortesia', 'play'));
alter table users add column if not exists admin_note text check (admin_note is null or char_length(admin_note) <= 2000);

create table if not exists admins (
  id                    integer generated always as identity primary key,
  email                 text not null unique,
  name                  text not null,
  password_hash         text not null,
  must_change_password  boolean not null default true,
  totp_secret           text,
  active                boolean not null default true,
  created_at            timestamptz not null,
  last_login_at         timestamptz
);

-- O cookie leva um token aleatório; aqui fica só o sha256 dele.
create table if not exists admin_sessions (
  id          text primary key,
  admin_id    integer not null references admins (id) on delete cascade,
  created_at  timestamptz not null,
  expires_at  timestamptz not null,
  ip          text
);

-- Tudo o que um administrador faz, inclusive login que falhou.
create table if not exists admin_log (
  id          bigint generated always as identity primary key,
  admin_id    integer,
  admin_name  text,
  action      text not null,
  user_id     uuid,
  details     text,
  ip          text,
  created_at  timestamptz not null
);
create index if not exists admin_log_created on admin_log (created_at desc);

-- Erros mandados pelo app. fingerprint junta as ocorrências do mesmo erro.
create table if not exists error_reports (
  id               bigint generated always as identity primary key,
  user_id          uuid references users (id) on delete set null,
  received_at      timestamptz not null,
  happened_at      timestamptz,
  fingerprint      text not null,
  kind             text not null check (kind in ('crash', 'erro')),
  exception        text not null,
  message          text,
  stack            text,
  screen           text,
  app_version      text,
  android          text,
  device           text,
  context          jsonb,
  screenshot       bytea,
  screenshot_mime  text,
  resolved_at      timestamptz,
  resolved_by      text
);
create index if not exists error_reports_fp on error_reports (fingerprint, received_at desc);
create index if not exists error_reports_received on error_reports (received_at desc);
