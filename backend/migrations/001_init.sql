-- Base de postos e preços de combustível + contribuições colaborativas (estilo Waze).
-- SQL padrão do Postgres (sem PostGIS) para rodar tanto no Postgres quanto no PGlite.

create table users (
  id          uuid primary key,
  reputation  integer not null default 0,
  banned      boolean not null default false,
  created_at  timestamptz not null default now()
);

create table stations (
  id               integer generated always as identity primary key,
  cnpj             char(14) unique,               -- chave da ANP (null p/ postos vindos só do Google/comunidade)
  google_place_id  text unique,
  name             text not null,
  brand            text,
  address          text,
  neighborhood     text,
  cep              char(8),
  municipality     text,
  uf               char(2),
  lat              double precision,
  lng              double precision,
  location_source  text check (location_source in ('google', 'community')),
  status           text not null default 'active' check (status in ('active', 'closed')),
  source           text not null check (source in ('anp', 'google', 'community')),
  anp_seen_at      timestamptz,
  google_seen_at   timestamptz,
  created_at       timestamptz not null default now(),
  updated_at       timestamptz not null default now()
);
create index stations_lat_lng on stations (lat, lng) where lat is not null;
create index stations_cep on stations (cep);
create index stations_city on stations (uf, municipality);

-- Toda observação de preço, de qualquer fonte. O preço exibido é resolvido na leitura.
create table price_observations (
  id               bigint generated always as identity primary key,
  station_id       integer not null references stations (id) on delete cascade,
  fuel             text not null,
  price_milli      integer not null check (price_milli > 0),   -- R$ 6,299 => 6299
  source           text not null check (source in ('anp', 'google', 'user')),
  observed_at      timestamptz not null,
  contribution_id  integer,
  created_at       timestamptz not null default now(),
  unique (station_id, fuel, source, observed_at)
);
create index price_obs_lookup on price_observations (station_id, fuel, observed_at desc);

-- Contribuições da comunidade: preço, local do posto, posto fechado, posto novo.
create table contributions (
  id              integer generated always as identity primary key,
  kind            text not null check (kind in ('price', 'station_location', 'station_closed', 'new_station')),
  station_id      integer references stations (id) on delete cascade,
  user_id         uuid not null references users (id),
  fuel            text,
  price_milli     integer,
  proposed_lat    double precision,
  proposed_lng    double precision,
  payload         jsonb not null default '{}'::jsonb,
  reporter_lat    double precision not null,
  reporter_lng    double precision not null,
  status          text not null default 'pending' check (status in ('pending', 'confirmed', 'rejected', 'expired')),
  score           real not null,
  required_score  real not null,
  suspicious      boolean not null default false,
  created_at      timestamptz not null,
  expires_at      timestamptz not null,
  resolved_at     timestamptz
);
create index contributions_pending on contributions (status, expires_at);
create index contributions_station on contributions (station_id, kind, status);
create index contributions_user_day on contributions (user_id, created_at);

create table votes (
  contribution_id  integer not null references contributions (id) on delete cascade,
  user_id          uuid not null references users (id),
  vote             smallint not null check (vote in (-1, 1)),
  weight           real not null,
  created_at       timestamptz not null,
  primary key (contribution_id, user_id)
);

-- Regiões onde o job semanal consulta o Google Places (controla custo).
create table google_areas (
  id           integer generated always as identity primary key,
  name         text not null,
  lat          double precision not null,
  lng          double precision not null,
  radius_m     integer not null check (radius_m between 100 and 50000),
  enabled      boolean not null default true,
  last_run_at  timestamptz
);

create table import_runs (
  id           integer generated always as identity primary key,
  job          text not null,
  started_at   timestamptz not null,
  finished_at  timestamptz,
  stats        jsonb,
  error        text
);
