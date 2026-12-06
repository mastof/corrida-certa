import type { Db } from '../db';
import { boundingBox, distanceM, type LatLng } from '../domain/geo';
import { normalize } from './matching';
import { fundirPostos } from './osm';
import { bandeira, carregarMunicipios, chaveCidade, type Municipio } from './reconciliar';

/*
 * Lugar no mapa pelo endereço da ANP, para os postos com preço que não casaram
 * com nenhum posto do OpenStreetMap. Usa o Nominatim (OSM), que pede no máximo
 * 1 consulta por segundo e um User-Agent que identifique o app.
 */

export const NOMINATIM_URL = 'https://nominatim.openstreetmap.org/search';
const USER_AGENT = 'CorridaCerta/0.1 (app open source de combustivel)';

/** Abreviações da ANP → nome por extenso, que o Nominatim entende melhor. */
const TIPOS: Record<string, string> = {
  AV: 'Avenida', AVE: 'Avenida', R: 'Rua', ROD: 'Rodovia', RODOV: 'Rodovia', EST: 'Estrada', ESTR: 'Estrada', AL: 'Alameda',
  TV: 'Travessa', TRAV: 'Travessa', PCA: 'Praça', PC: 'Praça', PR: 'Praça', LGO: 'Largo', VD: 'Viaduto', BR: 'BR',
};

/** "AV PAULISTA, 1000 - LOJA 2" → { rua: "Avenida PAULISTA", numero: "1000" } (o complemento sai). */
export function partesDoEndereco(endereco: string | null): { rua: string; numero: string | null } | null {
  if (!endereco) return null;
  const semComplemento = endereco.split(' - ')[0]!.trim();
  const m = /^(.*?)[,\s]+(\d{1,6})\s*$/.exec(semComplemento) ?? /^(.*?),\s*(\d{1,6})\b/.exec(semComplemento);
  let rua = (m ? m[1]! : semComplemento).replace(/,\s*$/, '').replace(/\bS\/?N\b|\bSN\b/gi, '').trim();
  // "BR 116 KM 5": o número é do quilômetro, não da casa
  const numero = m && !/\bKM\.?$/i.test(m[1]!.trim()) ? String(Number(m[2])) : null;
  if (m && !numero) rua = semComplemento;
  const [tipo, ...resto] = rua.split(/\s+/);
  const tipoN = normalize(tipo).replace(/\.$/, '');
  if (tipo && TIPOS[tipoN] && resto.length) rua = `${TIPOS[tipoN]} ${resto.join(' ')}`;
  if (rua.length < 3) return null;
  return { rua, numero: numero && numero !== '0' ? numero : null };
}

export interface Achado { lat: number; lng: number; tipo: string }

export interface Geocodificador {
  procurar(q: { rua: string; numero: string | null; cidade: string; uf: string; cep: string | null }): Promise<Achado | null>;
}

const ESTADOS: Record<string, string> = {
  AC: 'Acre', AL: 'Alagoas', AP: 'Amapá', AM: 'Amazonas', BA: 'Bahia', CE: 'Ceará', DF: 'Distrito Federal', ES: 'Espírito Santo',
  GO: 'Goiás', MA: 'Maranhão', MT: 'Mato Grosso', MS: 'Mato Grosso do Sul', MG: 'Minas Gerais', PA: 'Pará', PB: 'Paraíba',
  PR: 'Paraná', PE: 'Pernambuco', PI: 'Piauí', RJ: 'Rio de Janeiro', RN: 'Rio Grande do Norte', RS: 'Rio Grande do Sul',
  RO: 'Rondônia', RR: 'Roraima', SC: 'Santa Catarina', SP: 'São Paulo', SE: 'Sergipe', TO: 'Tocantins',
};

/** Nominatim com intervalo mínimo entre consultas (padrão 1,1 s) e nova tentativa em 429/5xx. */
export function createNominatim(fetchImpl: typeof fetch = fetch, opts: { intervaloMs?: number; url?: string } = {}): Geocodificador {
  const intervalo = opts.intervaloMs ?? 1100;
  let ultima = 0;
  const esperar = async () => {
    const falta = ultima + intervalo - Date.now();
    if (falta > 0) await new Promise((r) => setTimeout(r, falta));
    ultima = Date.now();
  };
  return {
    async procurar(q) {
      const params = new URLSearchParams({
        street: q.numero ? `${q.numero} ${q.rua}` : q.rua,
        city: q.cidade,
        state: ESTADOS[q.uf] ?? q.uf,
        country: 'Brasil',
        format: 'jsonv2',
        limit: '1',
        countrycodes: 'br',
      });
      for (let i = 0; i < 3; i++) {
        await esperar();
        const res = await fetchImpl(`${opts.url ?? NOMINATIM_URL}?${params}`, { headers: { 'User-Agent': USER_AGENT, 'Accept-Language': 'pt-BR' } });
        if (res.ok) {
          const lista = (await res.json()) as { lat: string; lon: string; category?: string; type?: string; addresstype?: string }[];
          const r = lista[0];
          return r ? { lat: Number(r.lat), lng: Number(r.lon), tipo: `${r.category ?? ''}/${r.type ?? ''}` } : null;
        }
        if (![429, 502, 503, 504].includes(res.status)) throw new Error(`Nominatim HTTP ${res.status}`);
        await new Promise((r) => setTimeout(r, 5000 * (i + 1)));
      }
      throw new Error('Nominatim ocupado');
    },
  };
}

interface Pendente { id: number; brand: string | null; address: string | null; cep: string | null; uf: string; municipality: string }

/**
 * Procura o lugar dos postos da ANP com preço recente e sem coordenada. Só
 * aceita resultado a até 25 km da sede da cidade. Se cair a até 150 m de um
 * posto só do OSM (sem CNPJ) de bandeira compatível, junta os dois e fica a
 * coordenada do OSM, que é a do posto mesmo.
 */
export async function geocodificarPostos(
  db: Db,
  geo: Geocodificador,
  opts: { now: Date; limite?: number; diasPreco?: number; municipios?: Municipio[]; log?: (m: string) => void },
) {
  const municipios = opts.municipios ?? carregarMunicipios();
  const sedes = new Map(municipios.map((m) => [chaveCidade(m.uf, m.nome), m]));
  const desde = new Date(opts.now.getTime() - (opts.diasPreco ?? 35) * 86_400_000);
  const naoRepetirAntes = new Date(opts.now.getTime() - 90 * 86_400_000);
  const { rows } = await db.query<Pendente>(
    `select s.id, s.brand, s.address, s.cep, s.uf, s.municipality from stations s
      where s.cnpj is not null and s.lat is null and s.uf is not null and s.municipality is not null
        and (s.geocode_tried_at is null or s.geocode_tried_at < $2)
        and exists (select 1 from price_observations p where p.station_id = s.id and p.observed_at >= $1)
      order by s.uf, s.municipality limit $3`,
    [desde, naoRepetirAntes, opts.limite ?? 100_000],
  );
  const stats = { procurados: rows.length, achados: 0, juntadosComOsm: 0, longeDaCidade: 0, semResultado: 0, semEndereco: 0, erros: 0, parouPorErros: false };
  // só marca "já procurado" com resposta definitiva; erro (429, fora do ar) tenta de novo na próxima vez
  const tentou = (id: number) => db.query('update stations set geocode_tried_at = $2 where id = $1', [id, opts.now]);
  let errosSeguidos = 0;
  for (const [i, p] of rows.entries()) {
    if (i > 0 && i % 250 === 0) opts.log?.(`${i}/${rows.length} · ${JSON.stringify(stats)}`);
    const partes = partesDoEndereco(p.address);
    const sede = sedes.get(chaveCidade(p.uf, p.municipality));
    if (!partes || !sede) { stats.semEndereco++; await tentou(p.id); continue; }
    let achado: Achado | null;
    try {
      achado = await geo.procurar({ ...partes, cidade: sede.nome, uf: p.uf, cep: p.cep });
      errosSeguidos = 0;
    } catch (e) {
      stats.erros++;
      opts.log?.(`erro no posto ${p.id}: ${(e as Error).message}`);
      // o serviço está recusando: para aqui em vez de insistir posto por posto
      if (++errosSeguidos >= 5) { stats.parouPorErros = true; opts.log?.('5 erros seguidos no Nominatim: parando.'); break; }
      continue;
    }
    await tentou(p.id);
    if (!achado) { stats.semResultado++; continue; }
    if (distanceM(achado, sede) > 25_000) { stats.longeDaCidade++; continue; }

    // posto do OSM sem par bem ali? é ele: junta (fica a coordenada exata do OSM)
    const b = boundingBox(achado, 150);
    const { rows: perto } = await db.query<{ id: number; lat: number; lng: number; brand: string | null; name: string }>(
      `select id, lat, lng, brand, name from stations where cnpj is null and osm_id is not null
         and lat between $1 and $2 and lng between $3 and $4`,
      [b.minLat, b.maxLat, b.minLng, b.maxLng],
    );
    const ba = bandeira(p.brand);
    const osm = perto
      .filter((o) => { const bo = bandeira(o.brand) ?? bandeira(o.name); return !(ba && bo && ba !== bo); })
      .map((o) => ({ ...o, d: distanceM(achado!, o as LatLng) }))
      .filter((o) => o.d <= 150)
      .sort((x, y) => x.d - y.d)[0];
    if (osm) {
      await db.transaction(async (tx) => fundirPostos(tx, osm.id, p.id));
      stats.juntadosComOsm++;
    } else {
      await db.query(
        `update stations set lat = $2, lng = $3, location_source = 'endereco', updated_at = $4 where id = $1 and lat is null`,
        [p.id, achado.lat, achado.lng, opts.now],
      );
    }
    stats.achados++;
  }
  return stats;
}
