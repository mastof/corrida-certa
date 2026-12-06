-- Perfil com nome e foto (opcionais) e avaliação dos postos pelos motoristas.

alter table users add column name text check (name is null or char_length(name) between 2 and 40);
alter table users add column photo_updated_at timestamptz;

-- Foto pequena (o app manda ~256x256 JPEG). Fica fora de `users` para não pesar nas consultas.
create table user_photos (
  user_id     uuid primary key references users (id) on delete cascade,
  mime        text not null check (mime in ('image/jpeg', 'image/png', 'image/webp')),
  data        bytea not null,
  updated_at  timestamptz not null
);

-- Uma avaliação por motorista por posto; pode refazer depois de 30 dias.
create table reviews (
  id          integer generated always as identity primary key,
  station_id  integer not null references stations (id) on delete cascade,
  user_id     uuid not null references users (id) on delete cascade,
  rating      smallint not null check (rating between 1 and 5),
  tags        text[] not null default '{}',
  comment     text check (comment is null or char_length(comment) <= 280),
  hidden      boolean not null default false,
  created_at  timestamptz not null,
  updated_at  timestamptz not null,
  unique (station_id, user_id)
);
create index reviews_station on reviews (station_id, hidden, updated_at desc);

-- Denúncia de comentário: com 3 pessoas diferentes, o comentário some.
create table review_reports (
  review_id   integer not null references reviews (id) on delete cascade,
  user_id     uuid not null references users (id) on delete cascade,
  created_at  timestamptz not null,
  primary key (review_id, user_id)
);
