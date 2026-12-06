import type { Queryable } from '../db';
import type { Fuel } from '../domain/fuel';
import { boundingBox, distanceM, type LatLng } from '../domain/geo';
import { MAX_AGE_HOURS, resolvePrices, type Autor, type Observation, type ResolvedPrice } from '../domain/prices';
import { autorPublico } from './users';
import { notFound } from './errors';

export interface Station {
  id: number;
  cnpj: string | null;
  name: string;
  brand: string | null;
  address: string | null;
  neighborhood: string | null;
  cep: string | null;
  municipality: string | null;
  uf: string | null;
  lat: number | null;
  lng: number | null;
  status: 'active' | 'closed';
  source: 'anp' | 'google' | 'community';
}

export const STATION_COLUMNS =
  'id, cnpj, name, brand, address, neighborhood, cep, municipality, uf, lat, lng, status, source';

export async function getStation(db: Queryable, id: number, opts: { forUpdate?: boolean } = {}): Promise<Station> {
  const { rows } = await db.query<Station>(
    `select ${STATION_COLUMNS} from stations where id = $1${opts.forUpdate ? ' for update' : ''}`,
    [id],
  );
  if (!rows[0]) throw notFound('Posto');
  return rows[0];
}

const MAX_OBS_AGE_H = Math.max(...Object.values(MAX_AGE_HOURS));

/** Última observação de cada (posto, combustível, fonte) dentro da janela máxima. */
export async function latestObservations(db: Queryable, stationIds: number[], now: Date): Promise<Observation[]> {
  if (stationIds.length === 0) return [];
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  const { rows } = await db.query<any>(
    `select distinct on (p.station_id, p.fuel, p.source) p.station_id, p.fuel, p.source, p.price_milli, p.observed_at, ${COLUNAS_AUTOR}
       from price_observations p
       left join contributions c on c.id = p.contribution_id
       left join users u on u.id = c.user_id
      where p.station_id = any($1::int[])
        and p.observed_at > $2::timestamptz - make_interval(hours => $3::int)
        and p.observed_at <= $2::timestamptz + interval '1 hour'
      order by p.station_id, p.fuel, p.source, p.observed_at desc`,
    [stationIds, now, MAX_OBS_AGE_H],
  );
  return rows.map((r) => ({
    stationId: r.station_id,
    fuel: r.fuel as Fuel,
    source: r.source as Observation['source'],
    priceMilli: r.price_milli,
    observedAt: new Date(r.observed_at),
    author: autorPublico(r),
  }));
}

/** Colunas do autor (users u) usadas por autorPublico. */
export const COLUNAS_AUTOR = 'u.id as autor_id, u.name as autor_nome, u.reputation as autor_reputacao, u.photo_updated_at as autor_foto, u.banned as autor_bloqueado';

export interface PendingPriceReport {
  contributionId: number;
  author: Autor | null;
  stationId: number;
  fuel: Fuel;
  priceMilli: number;
  score: number;
  requiredScore: number;
  createdAt: Date;
}

export async function pendingPriceReports(db: Queryable, stationIds: number[], now: Date): Promise<PendingPriceReport[]> {
  if (stationIds.length === 0) return [];
  const { rows } = await db.query(
    `select c.id, c.station_id, c.fuel, c.price_milli, c.score, c.required_score, c.created_at, ${COLUNAS_AUTOR}
       from contributions c join users u on u.id = c.user_id
      where c.kind = 'price' and c.status = 'pending' and c.expires_at > $2 and c.station_id = any($1::int[])
      order by c.created_at desc`,
    [stationIds, now],
  );
  return rows.map((r) => ({
    contributionId: r.id,
    author: autorPublico(r),
    stationId: r.station_id,
    fuel: r.fuel,
    priceMilli: r.price_milli,
    score: r.score,
    requiredScore: r.required_score,
    createdAt: new Date(r.created_at),
  }));
}

/** Preço de referência para detectar reporte suspeito: preço atual do posto, senão mediana ANP da cidade. */
export async function referencePriceMilli(db: Queryable, station: Station, fuel: Fuel, now: Date): Promise<number | null> {
  const current = resolvePrices(await latestObservations(db, [station.id], now), now).get(station.id)?.[fuel];
  if (current) return current.priceMilli;
  if (!station.uf || !station.municipality) return null;
  const { rows } = await db.query<{ median: number | null }>(
    `select percentile_cont(0.5) within group (order by p.price_milli) as median
       from price_observations p join stations s on s.id = p.station_id
      where s.uf = $1 and s.municipality = $2 and p.fuel = $3 and p.source = 'anp'
        and p.observed_at > $4::timestamptz - interval '30 days' and p.observed_at <= $4`,
    [station.uf, station.municipality, fuel, now],
  );
  const median = rows[0]?.median;
  return median == null ? null : Math.round(Number(median));
}

export interface NearbyQuery extends LatLng {
  radiusM: number;
  fuel?: Fuel;
  sort: 'distance' | 'price';
  limit: number;
}

export interface StationWithPrices extends Station {
  distanceM?: number;
  prices: Partial<Record<Fuel, ResolvedPrice>>;
  pendingReports: PendingPriceReport[];
}

/**
 * Postos com preço vêm antes (por distância), depois os sem preço: com milhares
 * de postos só do mapa (OSM) sem preço, o limite não pode cortar um com preço
 * só porque outro sem preço está mais perto.
 */
const comPrecoPrimeiro = (temPreco: (s: StationWithPrices) => boolean) => (a: StationWithPrices, b: StationWithPrices) =>
  Number(temPreco(b)) - Number(temPreco(a)) || a.distanceM! - b.distanceM!;

export async function findNearby(db: Queryable, q: NearbyQuery, now: Date): Promise<StationWithPrices[]> {
  const box = boundingBox(q, q.radiusM);
  // os 2000 mais perto (distância aproximada: graus de longitude encolhem com a latitude)
  const { rows } = await db.query<Station>(
    `select ${STATION_COLUMNS} from stations
      where status = 'active' and lat between $1 and $2 and lng between $3 and $4
      order by (lat - $5) * (lat - $5) + ((lng - $6) * $7) * ((lng - $6) * $7)
      limit 2000`,
    [box.minLat, box.maxLat, box.minLng, box.maxLng, q.lat, q.lng, Math.cos((q.lat * Math.PI) / 180)],
  );
  let list = rows
    .map((s) => ({ ...s, distanceM: Math.round(distanceM(q, { lat: s.lat!, lng: s.lng! })) }))
    .filter((s) => s.distanceM <= q.radiusM);

  const ids = list.map((s) => s.id);
  const [prices, pending] = await Promise.all([
    latestObservations(db, ids, now).then((obs) => resolvePrices(obs, now)),
    pendingPriceReports(db, ids, now),
  ]);
  let result: StationWithPrices[] = list.map((s) => ({
    ...s,
    prices: prices.get(s.id) ?? {},
    pendingReports: pending.filter((p) => p.stationId === s.id),
  }));

  if (q.fuel) {
    const fuel = q.fuel;
    if (q.sort === 'price') {
      result = result.filter((s) => s.prices[fuel]);
      result.sort((a, b) => a.prices[fuel]!.priceMilli - b.prices[fuel]!.priceMilli || a.distanceM! - b.distanceM!);
    } else {
      result.sort(comPrecoPrimeiro((s) => !!s.prices[fuel]));
    }
  } else {
    result.sort(comPrecoPrimeiro((s) => Object.keys(s.prices).length > 0));
  }
  return result.slice(0, q.limit);
}

export async function stationDetails(db: Queryable, id: number, now: Date) {
  const station = await getStation(db, id);
  const obs = await latestObservations(db, [id], now);
  const prices = resolvePrices(obs, now).get(id) ?? {};
  const pending = await pendingPriceReports(db, [id], now);
  return { station, prices, observations: obs, pendingReports: pending };
}
