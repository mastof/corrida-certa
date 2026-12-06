-- Localização achada pelo endereço da ANP (Nominatim). Menos precisa que OSM/Google:
-- a comunidade pode corrigir o pino como sempre.
alter table stations drop constraint stations_location_source_check;
alter table stations add constraint stations_location_source_check
  check (location_source in ('google', 'community', 'osm', 'endereco'));

-- Quando o endereço foi procurado (achou ou não): não procura de novo toda hora.
alter table stations add column if not exists geocode_tried_at timestamptz;
