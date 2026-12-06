-- Recuperar senha por código no e-mail e derrubar as sessões antigas ao trocar a senha.

-- Cada troca de senha aumenta a versão; tokens de versão antiga deixam de valer.
alter table users add column if not exists session_version integer not null default 0;

create table if not exists password_resets (
  id          bigserial primary key,
  user_id     uuid not null references users(id),
  code_hash   text not null,
  created_at  timestamptz not null,
  expires_at  timestamptz not null,
  attempts    integer not null default 0,
  used_at     timestamptz
);
create index if not exists password_resets_user_idx on password_resets (user_id, created_at desc);
