import type { Queryable } from '../db';
import { GOOGLE_FUEL_TO_FUEL, type Fuel } from '../domain/fuel';
import { boundingBox, distanceM, offsetM, type LatLng } from '../domain/geo';
import { cepFromAddress, pickMatch, type MatchCandidate } from './matching';

/**
 * Google Places API (New), Nearby Search.
 * O campo fuelOptions cai no SKU "Nearby Search Enterprise + Atmosphere" (o mais caro),
 * por isso o job só consulta as regiões cadastradas em `areas` e respeita um
 * limite de requisições por execução.
 */
export const NEARBY_URL = 'https://places.googleapis.com/v1/places:searchNearby';
export const FIELD_MASK = 'places.id,places.displayName,places.formattedAddress,places.location,places.fuelOptions';
export const MAX_RESULTS = 20;
const MIN_SPLIT_RADIUS_M = 400;

export interface GooglePlace {
  id: string;
  displayName?: { text?: string };
  formattedAddress?: string;
  location?: { latitude: number; longitude: number };
  fuelOptions?: {
    fuelPrices?: Array<{
      type?: string;
      price?: { currencyCode?: string; units?: string | number; nanos?: number };
      updateTime?: string;
    }>;
  };
}

export interface PlacesClient {
  searchNearby(center: LatLng, radiusM: number): Promise<GooglePlace[]>;
}

export function createPlacesClient(apiKey: string, fetchImpl: typeof fetch = fetch): PlacesClient {
  return {
    async searchNearby(center, radiusM) {
      const res = await fetchImpl(NEARBY_URL, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'X-Goog-Api-Key': apiKey,
          'X-Goog-FieldMask': FIELD_MASK,
        },
        body: JSON.stringify({
          includedTypes: ['gas_station'],
          maxResultCount: MAX_RESULTS,
          rankPreference: 'DISTANCE',
          languageCode: 'pt-BR',
          regionCode: 'BR',
          locationRestriction: { circle: { center: { latitude: center.lat, longitude: center.lng }, radius: radiusM } },
        }),
      });
      if (!res.ok) throw new Error(`Google Places HTTP ${res.status}: ${(await res.text()).slice(0, 300)}`);
      const body = (await res.json()) as { places?: GooglePlace[] };
      return body.places ?? [];
    },
  };
}

export interface ParsedFuelPrice {
  fuel: Fuel;
  priceMilli: number;
  observedAt: Date;
}

/** Converte fuelOptions do Google (Money em units + nanos, por litro fora dos EUA). */
export function parseFuelPrices(place: GooglePlace): ParsedFuelPrice[] {
  const out: ParsedFuelPrice[] = [];
  for (const fp of place.fuelOptions?.fuelPrices ?? []) {
    const fuel = fp.type ? GOOGLE_FUEL_TO_FUEL[fp.type] : undefined;
    if (!fuel || !fp.price || fp.price.currencyCode !== 'BRL' || !fp.updateTime) continue;
    const priceMilli = Math.round(Number(fp.price.units ?? 0) * 1000 + (fp.price.nanos ?? 0) / 1e6);
    const observedAt = new Date(fp.updateTime);
    if (priceMilli <= 0 || Number.isNaN(observedAt.getTime())) continue;
    out.push({ fuel, priceMilli, observedAt });
  }
  return out;
}

/**
 * Cobre a área com buscas de até 20 resultados. Se uma busca volta cheia (20),
 * provavelmente há mais postos: divide o círculo em 4 menores (quadtree).
 */
export async function collectArea(
  client: PlacesClient,
  center: LatLng,
  radiusM: number,
  budget: { remaining: number },
): Promise<{ places: GooglePlace[]; requests: number; truncated: boolean }> {
  const seen = new Map<string, GooglePlace>();
  const queue: Array<{ center: LatLng; radiusM: number }> = [{ center, radiusM }];
  let requests = 0;
  let truncated = false;
  while (queue.length > 0) {
    if (budget.remaining <= 0) {
      truncated = true;
      break;
    }
    const cell = queue.shift()!;
    budget.remaining--;
    requests++;
    const places = await client.searchNearby(cell.center, cell.radiusM);
    for (const p of places) seen.set(p.id, p);
    if (places.length >= MAX_RESULTS && cell.radiusM / 2 >= MIN_SPLIT_RADIUS_M) {
      const h = cell.radiusM / 2;
      const childRadius = Math.ceil(h * Math.SQRT2); // 4 círculos que cobrem o círculo pai
      for (const [n, e] of [[h, h], [h, -h], [-h, h], [-h, -h]] as const) {
        queue.push({ center: offsetM(cell.center, n, e), radiusM: childRadius });
      }
    }
  }
  return { places: [...seen.values()], requests, truncated };
}

/** Vincula o lugar do Google a um posto existente (ou cria um novo). Retorna o id do posto. */
export async function upsertStationFromPlace(db: Queryable, place: GooglePlace, now: Date): Promise<{ id: number; how: 'linked' | 'matched' | 'created' }> {
  const name = place.displayName?.text?.trim() || 'Posto';
  const address = place.formattedAddress ?? '';
  const loc = place.location ? { lat: place.location.latitude, lng: place.location.longitude } : null;

  const { rows: linked } = await db.query<{ id: number }>('select id from stations where google_place_id = $1', [place.id]);
  let id = linked[0]?.id;
  let how: 'linked' | 'matched' | 'created' = 'linked';

  if (id == null) {
    const cep = cepFromAddress(address);
    if (cep) {
      const { rows: candidates } = await db.query<MatchCandidate & { lat: number | null; lng: number | null }>(
        'select id, name, address, lat, lng from stations where cep = $1 and google_place_id is null',
        [cep],
      );
      // Postos que já têm localização (ex.: da comunidade) só valem se estiverem perto.
      const plausible = candidates.filter((c) => !loc || c.lat == null || c.lng == null || distanceM(loc, { lat: c.lat, lng: c.lng }) < 300);
      const match = pickMatch({ name, address }, plausible);
      if (match) {
        id = match.id;
        how = 'matched';
      }
    }
  }

  // Sem CEP casado: posto já conhecido (ex.: vindo do OSM) a até 40 m é o mesmo.
  if (id == null && loc) {
    const b = boundingBox(loc, 40);
    const { rows } = await db.query<{ id: number; lat: number; lng: number }>(
      'select id, lat, lng from stations where google_place_id is null and lat between $1 and $2 and lng between $3 and $4',
      [b.minLat, b.maxLat, b.minLng, b.maxLng],
    );
    const perto = rows.map((s) => ({ id: s.id, d: distanceM(loc, s) })).filter((s) => s.d <= 40).sort((a, b) => a.d - b.d)[0];
    if (perto) {
      id = perto.id;
      how = 'matched';
    }
  }

  if (id == null) {
    const cep = cepFromAddress(address);
    const { rows } = await db.query<{ id: number }>(
      `insert into stations (google_place_id, name, address, cep, lat, lng, location_source, source, google_seen_at, created_at, updated_at)
       values ($1, $2, $3, $4, $5, $6, $7, 'google', $8, $8, $8) returning id`,
      [place.id, name, address || null, cep, loc?.lat ?? null, loc?.lng ?? null, loc ? 'google' : null, now],
    );
    return { id: rows[0]!.id, how: 'created' };
  }

  // Localização corrigida pela comunidade tem prioridade sobre a do Google.
  await db.query(
    `update stations set google_place_id = $2, google_seen_at = $5, updated_at = $5,
            lat = case when location_source = 'community' or $3::float8 is null then lat else $3 end,
            lng = case when location_source = 'community' or $4::float8 is null then lng else $4 end,
            location_source = case when location_source = 'community' or $3::float8 is null then location_source else 'google' end
      where id = $1`,
    [id, place.id, loc?.lat ?? null, loc?.lng ?? null, now],
  );
  return { id, how };
}

export async function importGoogleAreas(db: Queryable, client: PlacesClient, opts: { maxRequests: number; now: Date }) {
  const { rows: areas } = await db.query<{ id: number; name: string; lat: number; lng: number; radius_m: number }>(
    `select id, name, lat, lng, radius_m from areas where enabled order by google_last_run_at nulls first, id`,
  );
  const budget = { remaining: opts.maxRequests };
  const stats = { areas: 0, requests: 0, places: 0, linked: 0, matched: 0, created: 0, prices: 0, truncated: false };

  for (const area of areas) {
    if (budget.remaining <= 0) {
      stats.truncated = true;
      break;
    }
    const r = await collectArea(client, { lat: area.lat, lng: area.lng }, area.radius_m, budget);
    stats.requests += r.requests;
    stats.truncated ||= r.truncated;
    for (const place of r.places) {
      const { id, how } = await upsertStationFromPlace(db, place, opts.now);
      stats[how]++;
      stats.places++;
      for (const p of parseFuelPrices(place)) {
        const { rows } = await db.query(
          `insert into price_observations (station_id, fuel, price_milli, source, observed_at)
           values ($1, $2, $3, 'google', $4) on conflict do nothing returning id`,
          [id, p.fuel, p.priceMilli, p.observedAt],
        );
        stats.prices += rows.length;
      }
    }
    if (!r.truncated) await db.query('update areas set google_last_run_at = $2 where id = $1', [area.id, opts.now]);
    stats.areas++;
  }
  return stats;
}
