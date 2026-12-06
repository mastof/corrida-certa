-- OpenStreetMap como fonte gratuita de localização dos postos.
-- Prioridade da localização: comunidade > Google > OSM.

alter table google_areas rename to areas;
alter table areas rename column last_run_at to google_last_run_at;
alter table areas add column osm_last_run_at timestamptz;

alter table stations add column osm_id text unique;
alter table stations add column osm_seen_at timestamptz;

alter table stations drop constraint stations_location_source_check;
alter table stations add constraint stations_location_source_check
  check (location_source in ('google', 'community', 'osm'));

alter table stations drop constraint stations_source_check;
alter table stations add constraint stations_source_check
  check (source in ('anp', 'google', 'community', 'osm'));
