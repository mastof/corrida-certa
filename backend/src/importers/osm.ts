import type { Db, Queryable } from '../db';
import { boundingBox, distanceM, type LatLng } from '../domain/geo';
import { houseNumbers, matchScore, pickMatch, type MatchCandidate } from './matching';

/**
 * OpenStreetMap via Overpass API: localização gratuita dos postos (amenity=fuel).
 * Dados © colaboradores do OpenStreetMap, licença ODbL: o app mostra o crédito no mapa.
 * Uso educado do Overpass: uma consulta por área, com pausa entre elas.
 */
export const OVERPASS_URL = 'https://overpass-api.de/api/interpreter';
const USER_AGENT = 'CorridaCerta/0.1 (app open source de combustivel)';

export interface OsmPosto {
  /** "node/123" ou "way/456" */
  id: string;
  lat: number;
  lng: number;
  tags: Record<string, string>;
}

export interface OverpassClient {
  postos(centro: LatLng, raioM: number): Promise<OsmPosto[]>;
  /** Todos os postos de um estado (UF, ex.: "SP"), pela divisão administrativa do OSM. */
  postosDoEstado?(uf: string): Promise<OsmPosto[]>;
}

/** As 27 UFs, das menores para as maiores (a de SP é a consulta mais pesada). */
export const UFS = ['AC', 'AP', 'RR', 'TO', 'RO', 'SE', 'AL', 'DF', 'AM', 'PI', 'RN', 'PB', 'MS', 'MT', 'ES', 'MA', 'PA', 'CE', 'PE', 'SC', 'GO', 'BA', 'RS', 'PR', 'RJ', 'MG', 'SP'] as const;

/** Consulta Overpass de todos os postos de uma UF (área ISO 3166-2, ex.: BR-SP). */
export function consultaEstado(uf: string): string {
  if (!/^[A-Z]{2}$/.test(uf)) throw new Error(`UF inválida: ${uf}`);
  return `[out:json][timeout:300];area["ISO3166-2"="BR-${uf}"][admin_level=4]->.uf;nwr["amenity"="fuel"](area.uf);out center tags;`;
}

interface ElementoOverpass {
  type: string;
  id: number;
  lat?: number;
  lon?: number;
  center?: { lat: number; lon: number };
  tags?: Record<string, string>;
}

export function parseOverpass(json: { elements?: ElementoOverpass[] }): OsmPosto[] {
  const out: OsmPosto[] = [];
  for (const e of json.elements ?? []) {
    const lat = e.lat ?? e.center?.lat;
    const lng = e.lon ?? e.center?.lon;
    if (lat == null || lng == null) continue;
    out.push({ id: `${e.type}/${e.id}`, lat, lng, tags: e.tags ?? {} });
  }
  return out;
}

/** Espera antes da tentativa `n` (0, 1, 2...): Retry-After do servidor, senão 5 s, 15 s, 45 s. */
export function esperaMs(tentativa: number, retryAfter: string | null): number {
  const s = Number(retryAfter);
  if (retryAfter && Number.isFinite(s) && s >= 0) return Math.min(s, 120) * 1000;
  return 5000 * 3 ** tentativa;
}

export function createOverpassClient(
  fetchImpl: typeof fetch = fetch,
  url = OVERPASS_URL,
  opts: { tentativas?: number; dormir?: (ms: number) => Promise<void> } = {},
): OverpassClient {
  const tentativas = opts.tentativas ?? 4;
  const dormir = opts.dormir ?? ((ms: number) => new Promise<void>((r) => setTimeout(r, ms)));
  async function consultar(consulta: string): Promise<OsmPosto[]> {
      for (let i = 0; ; i++) {
        const res = await fetchImpl(url, {
          method: 'POST',
          headers: { 'Content-Type': 'application/x-www-form-urlencoded', 'User-Agent': USER_AGENT },
          body: new URLSearchParams({ data: consulta }).toString(),
        });
        if (res.ok) return parseOverpass((await res.json()) as { elements?: ElementoOverpass[] });
        // 429 (limite) e 502/503/504 (servidor ocupado) valem nova tentativa; o resto é erro de verdade.
        const temporario = [429, 502, 503, 504].includes(res.status);
        if (!temporario || i >= tentativas - 1) {
          throw new Error(`Overpass HTTP ${res.status}: ${(await res.text()).slice(0, 200)}`);
        }
        await dormir(esperaMs(i, res.headers.get('retry-after')));
      }
  }
  return {
    postos: (centro, raioM) =>
      consultar(`[out:json][timeout:60];nwr["amenity"="fuel"](around:${Math.round(raioM)},${centro.lat},${centro.lng});out center tags;`),
    postosDoEstado: (uf) => consultar(consultaEstado(uf)),
  };
}

const digitos = (s: string | undefined) => (s ?? '').replace(/\D/g, '');

/** Dados úteis do posto OSM para casar com a ANP. */
export function resumoOsm(p: OsmPosto) {
  const t = p.tags;
  const cep = digitos(t['addr:postcode']);
  const rua = [t['addr:street'], t['addr:housenumber']].filter(Boolean).join(', ');
  return {
    nome: (t.name || t.brand || t.operator || 'Posto').trim(),
    marca: t.brand?.trim() || null,
    endereco: rua || null,
    cep: cep.length === 8 ? cep : null,
    cnpj: (() => {
      const d = digitos(t['ref:vatin'] || t['ref:CNPJ'] || t['ref:cnpj']);
      return d.length === 14 ? d : null;
    })(),
  };
}

type Como = 'ligado' | 'cnpj' | 'cep' | 'rua' | 'proximidade' | 'criado' | 'reconciliado';

/** Procura o posto da ANP (sem OSM ligado) pelo CNPJ da tag ou por CEP + número + nome. */
async function acharPostoAnp(db: Queryable, r: ReturnType<typeof resumoOsm>, loc: LatLng): Promise<{ id: number; como: 'cnpj' | 'cep' | 'rua' } | null> {
  if (r.cnpj) {
    const { rows } = await db.query<{ id: number }>('select id from stations where cnpj = $1 and osm_id is null', [r.cnpj]);
    if (rows[0]) return { id: rows[0].id, como: 'cnpj' };
  }
  if (r.cep) {
    const { rows: candidatos } = await db.query<MatchCandidate & { lat: number | null; lng: number | null }>(
      'select id, name, address, lat, lng from stations where cep = $1 and osm_id is null and cnpj is not null',
      [r.cep],
    );
    const plausiveis = candidatos.filter((c) => c.lat == null || c.lng == null || distanceM(loc, { lat: c.lat, lng: c.lng }) < 300);
    const m = pickMatch({ name: r.nome, address: [r.endereco, r.cep].filter(Boolean).join(' ') }, plausiveis);
    if (m) return { id: m.id, como: 'cep' };
  }
  // Sem CEP: rua + número, só dentro da cidade dos postos vizinhos já localizados
  // (evita casar "Rua XV de Novembro, 100" de duas cidades diferentes).
  const numero = houseNumbers(r.endereco).values().next().value;
  const endereco = r.endereco;
  if (endereco && numero) {
    const b = boundingBox(loc, 5000);
    const { rows: viz } = await db.query<{ uf: string; municipality: string }>(
      `select uf, municipality from stations
        where municipality is not null and lat between $1 and $2 and lng between $3 and $4
        group by uf, municipality order by count(*) desc limit 1`,
      [b.minLat, b.maxLat, b.minLng, b.maxLng],
    );
    if (viz[0]) {
      const { rows: candidatos } = await db.query<MatchCandidate>(
        `select id, name, address from stations
          where uf = $1 and municipality = $2 and osm_id is null and cnpj is not null and lat is null
            and address ~ ('(^|[^0-9])' || $3 || '([^0-9]|$)')`,
        [viz[0].uf, viz[0].municipality, numero],
      );
      // exige o mesmo número E rua parecida (pickMatch já soma número + rua + nome)
      const comRua = candidatos.filter((c) => matchScore({ name: r.nome, address: endereco }, c) >= 2.5);
      const m = pickMatch({ name: r.nome, address: endereco }, comRua);
      if (m) return { id: m.id, como: 'rua' };
    }
  }
  return null;
}

/**
 * Funde o posto `de` (criado só pelo OSM/Google) no posto `para` (o da ANP):
 * preços, contribuições, avaliações e vínculos passam para `para`, e `de` deixa de existir.
 */
export async function fundirPostos(db: Queryable, de: number, para: number): Promise<void> {
  // preço repetido (mesmo combustível, fonte e horário) já existe em `para`: descarta o de `de`
  await db.query(
    `delete from price_observations p where p.station_id = $1 and exists (
       select 1 from price_observations q where q.station_id = $2 and q.fuel = p.fuel and q.source = p.source and q.observed_at = p.observed_at)`,
    [de, para],
  );
  await db.query('update price_observations set station_id = $2 where station_id = $1', [de, para]);
  await db.query('update contributions set station_id = $2 where station_id = $1', [de, para]);
  // avaliações vão junto (com as denúncias); quem já avaliou `para` fica com a de lá
  await db.query(
    `update reviews r set station_id = $2 where r.station_id = $1
        and not exists (select 1 from reviews q where q.station_id = $2 and q.user_id = r.user_id)`,
    [de, para],
  );
  const { rows } = await db.query<{ osm_id: string | null; google_place_id: string | null; lat: number | null; lng: number | null; location_source: string | null; brand: string | null }>(
    'select osm_id, google_place_id, lat, lng, location_source, brand from stations where id = $1',
    [de],
  );
  const d = rows[0];
  if (!d) return;
  await db.query('delete from stations where id = $1', [de]);
  await db.query(
    `update stations set
        osm_id = coalesce(osm_id, $2), google_place_id = coalesce(google_place_id, $3), brand = coalesce(brand, $7),
        lat = case when location_source in ('google', 'community') or $4::float8 is null then lat else $4 end,
        lng = case when location_source in ('google', 'community') or $4::float8 is null then lng else $5 end,
        location_source = case when location_source in ('google', 'community') or $4::float8 is null then location_source else $6 end
      where id = $1`,
    [para, d.osm_id, d.google_place_id, d.lat, d.lng, d.location_source, d.brand],
  );
}

/**
 * Liga o posto do OSM a um posto existente (ou cria). Ordem:
 * 1. já ligado pelo osm_id (e, se era um posto só do OSM, tenta reconciliar com a ANP);
 * 2. CNPJ na tag; 3. CEP + número + nome (como no Google);
 * 4. posto sem osm_id a até 40 m (ex.: criado pelo Google ou pela comunidade); 5. cria.
 */
export async function upsertPostoOsm(db: Queryable, p: OsmPosto, now: Date): Promise<{ id: number; como: Como }> {
  const r = resumoOsm(p);
  const loc = { lat: p.lat, lng: p.lng };

  const { rows: ligado } = await db.query<{ id: number; cnpj: string | null }>('select id, cnpj from stations where osm_id = $1', [p.id]);
  let id = ligado[0]?.id;
  let como: Como = 'ligado';

  // Posto que só o OSM conhecia: o par da ANP pode ter aparecido (ex.: CEP corrigido).
  if (id != null && ligado[0]!.cnpj == null) {
    const anp = await acharPostoAnp(db, r, loc);
    if (anp) {
      await fundirPostos(db, id, anp.id);
      return { id: anp.id, como: 'reconciliado' };
    }
  }

  if (id == null) {
    const anp = await acharPostoAnp(db, r, loc);
    if (anp) [id, como] = [anp.id, anp.como];
  }

  if (id == null) {
    const b = boundingBox(loc, 40);
    const { rows } = await db.query<{ id: number; lat: number; lng: number }>(
      `select id, lat, lng from stations where osm_id is null and lat between $1 and $2 and lng between $3 and $4`,
      [b.minLat, b.maxLat, b.minLng, b.maxLng],
    );
    const perto = rows
      .map((s) => ({ ...s, d: distanceM(loc, s) }))
      .filter((s) => s.d <= 40)
      .sort((a, b) => a.d - b.d)[0];
    if (perto) [id, como] = [perto.id, 'proximidade'];
  }

  if (id == null) {
    const { rows } = await db.query<{ id: number }>(
      `insert into stations (osm_id, name, brand, address, cep, lat, lng, location_source, source, osm_seen_at, created_at, updated_at)
       values ($1, $2, $3, $4, $5, $6, $7, 'osm', 'osm', $8, $8, $8) returning id`,
      [p.id, r.nome, r.marca, r.endereco, r.cep, p.lat, p.lng, now],
    );
    return { id: rows[0]!.id, como: 'criado' };
  }

  // OSM só preenche a localização se ninguém melhor (Google ou comunidade) já preencheu.
  await db.query(
    `update stations set osm_id = $2, osm_seen_at = $5, updated_at = $5,
            brand = coalesce(brand, $6),
            lat = case when location_source in ('google', 'community') then lat else $3 end,
            lng = case when location_source in ('google', 'community') then lng else $4 end,
            location_source = case when location_source in ('google', 'community') then location_source else 'osm' end
      where id = $1`,
    [id, p.id, p.lat, p.lng, now, r.marca],
  );
  return { id, como };
}

export async function importOsmAreas(db: Queryable, client: OverpassClient, opts: { now: Date; pausaMs?: number }) {
  const { rows: areas } = await db.query<{ id: number; lat: number; lng: number; radius_m: number }>(
    'select id, lat, lng, radius_m from areas where enabled order by osm_last_run_at nulls first, id',
  );
  const stats = { areas: 0, postos: 0, ligado: 0, cnpj: 0, cep: 0, rua: 0, proximidade: 0, criado: 0, reconciliado: 0 };
  for (const [i, area] of areas.entries()) {
    if (i > 0 && (opts.pausaMs ?? 1500) > 0) await new Promise((r) => setTimeout(r, opts.pausaMs ?? 1500));
    const postos = await client.postos({ lat: area.lat, lng: area.lng }, area.radius_m);
    for (const p of postos) {
      const { como } = await upsertPostoOsm(db, p, opts.now);
      stats[como]++;
      stats.postos++;
    }
    await db.query('update areas set osm_last_run_at = $2 where id = $1', [area.id, opts.now]);
    stats.areas++;
  }
  return stats;
}

/**
 * Brasil todo: uma consulta por UF (27), com pausa entre elas para não pesar no
 * servidor público do Overpass. Cada UF grava numa transação; se uma falhar, as
 * outras seguem e a falha aparece no resultado.
 */
export async function importOsmBrasil(
  db: Db,
  client: OverpassClient,
  opts: { now: Date; ufs?: readonly string[]; pausaMs?: number; log?: (m: string) => void },
) {
  if (!client.postosDoEstado) throw new Error('Este cliente Overpass não busca por estado');
  const ufs = opts.ufs?.length ? opts.ufs : UFS;
  const total = { ufs: 0, postos: 0, ligado: 0, cnpj: 0, cep: 0, rua: 0, proximidade: 0, criado: 0, reconciliado: 0 };
  const falhas: string[] = [];
  for (const [i, uf] of ufs.entries()) {
    if (i > 0 && (opts.pausaMs ?? 10_000) > 0) await new Promise((r) => setTimeout(r, opts.pausaMs ?? 10_000));
    try {
      const postos = await client.postosDoEstado(uf);
      const s = await db.transaction(async (tx) => {
        const parcial = { ligado: 0, cnpj: 0, cep: 0, rua: 0, proximidade: 0, criado: 0, reconciliado: 0 };
        for (const p of postos) parcial[(await upsertPostoOsm(tx, p, opts.now)).como]++;
        return parcial;
      });
      for (const k of Object.keys(s) as (keyof typeof s)[]) total[k] += s[k];
      total.postos += postos.length;
      total.ufs++;
      opts.log?.(`${uf}: ${postos.length} postos no OSM · ${JSON.stringify(s)}`);
    } catch (e) {
      falhas.push(`${uf}: ${(e as Error).message.slice(0, 160)}`);
      opts.log?.(`${uf}: FALHOU ${(e as Error).message.slice(0, 160)}`);
    }
  }
  return { ...total, falhas };
}
