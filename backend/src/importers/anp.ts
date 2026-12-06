import { readFile } from 'node:fs/promises';
import { parse } from 'csv-parse/sync';
import type { Queryable } from '../db';
import { ANP_PRODUCT_TO_FUEL, PRICE_BOUNDS_MILLI, type Fuel } from '../domain/fuel';

/**
 * Fontes oficiais (dados abertos da ANP), conferidas em dez/2026:
 * - Cadastro de revendedores: ~46 mil postos com CNPJ e endereço (sem coordenadas).
 * - Preços das últimas 4 semanas: uma linha por posto pesquisado x produto.
 *   CSV UTF-8 com BOM, separador ";", vírgula decimal, data dd/mm/aaaa.
 */
export const ANP_URLS = {
  registry:
    'https://www.gov.br/anp/pt-br/centrais-de-conteudo/dados-abertos/arquivos/arquivos-dados-cadastrais-dos-revendedores-varejistas-de-combustiveis-automotivos/dados-cadastrais-revendedores-varejistas-combustiveis-automoveis.csv',
  prices: [
    'https://www.gov.br/anp/pt-br/centrais-de-conteudo/dados-abertos/arquivos/shpc/qus/ultimas-4-semanas-gasolina-etanol.csv',
    'https://www.gov.br/anp/pt-br/centrais-de-conteudo/dados-abertos/arquivos/shpc/qus/ultimas-4-semanas-diesel-gnv.csv',
  ],
} as const;

export interface AnpStation {
  cnpj: string;
  name: string;
  brand: string | null;
  address: string | null;
  neighborhood: string | null;
  cep: string | null;
  uf: string;
  municipality: string;
}

export interface AnpPrice {
  station: AnpStation;
  fuel: Fuel;
  priceMilli: number;
  observedAt: Date;
}

const digits = (s: string | undefined) => (s ?? '').replace(/\D/g, '');
const clean = (s: string | undefined) => {
  const v = (s ?? '').replace(/\s+/g, ' ').trim();
  return v === '' ? null : v;
};
const cnpjOf = (s: string | undefined) => {
  const d = digits(s);
  return d.length > 0 && d.length <= 14 ? d.padStart(14, '0') : null;
};
/**
 * O cadastro da ANP guarda o CEP como número e perde o zero da frente
 * ("04532-000" vira "4532000"): todo CEP de SP começa com 0. Completa até 8.
 */
export const cepOf = (s: string | undefined) => {
  const d = digits(s);
  if (d.length === 7) return d.padStart(8, '0');
  return d.length === 8 ? d : null;
};

/** "7,19" -> 7190. */
export function parseBrPriceMilli(s: string | undefined): number | null {
  const v = Number((s ?? '').trim().replace(/\./g, '').replace(',', '.'));
  return Number.isFinite(v) && v > 0 ? Math.round(v * 1000) : null;
}

/** "10/11/2026" -> meio-dia no horário de Brasília (evita "pular" de dia por fuso). */
export function parseBrDate(s: string | undefined): Date | null {
  const m = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec((s ?? '').trim());
  if (!m) return null;
  const d = new Date(`${m[3]}-${m[2]}-${m[1]}T12:00:00-03:00`);
  return Number.isNaN(d.getTime()) ? null : d;
}

function parseCsv(text: string): Record<string, string>[] {
  return parse(text, {
    delimiter: ';',
    columns: (header: string[]) => header.map((h) => h.trim()),
    bom: true,
    skip_empty_lines: true,
    relax_quotes: true,
    relax_column_count: true,
    trim: true,
  });
}

export function parseAnpRegistry(text: string): AnpStation[] {
  const out: AnpStation[] = [];
  for (const r of parseCsv(text)) {
    const cnpj = cnpjOf(r.CNPJ);
    const name = clean(r.RAZAOSOCIAL);
    const uf = clean(r.UF);
    const municipality = clean(r.MUNICIPIO);
    if (!cnpj || !name || !uf || !municipality) continue;
    const complement = clean(r.COMPLEMENTO);
    out.push({
      cnpj,
      name,
      brand: clean(r.BANDEIRA),
      address: [clean(r.ENDERECO), complement].filter(Boolean).join(' - ') || null,
      neighborhood: clean(r.BAIRRO),
      cep: cepOf(r.CEP),
      uf: uf.toUpperCase(),
      municipality: municipality.toUpperCase(),
    });
  }
  return out;
}

/** `outOfRange`: preço fora da faixa do combustível (erro de digitação na planilha), pulado. */
export function parseAnpPrices(text: string): { prices: AnpPrice[]; skipped: number; outOfRange: number } {
  const prices: AnpPrice[] = [];
  let skipped = 0;
  let outOfRange = 0;
  for (const r of parseCsv(text)) {
    const fuel = ANP_PRODUCT_TO_FUEL[(r['Produto'] ?? '').trim().toUpperCase()];
    const cnpj = cnpjOf(r['CNPJ da Revenda']);
    const priceMilli = parseBrPriceMilli(r['Valor de Venda']);
    const observedAt = parseBrDate(r['Data da Coleta']);
    const name = clean(r['Revenda']);
    const uf = clean(r['Estado - Sigla']);
    const municipality = clean(r['Municipio']);
    if (!fuel || !cnpj || !priceMilli || !observedAt || !name || !uf || !municipality) {
      skipped++;
      continue;
    }
    const [min, max] = PRICE_BOUNDS_MILLI[fuel];
    if (priceMilli < min || priceMilli > max) {
      outOfRange++;
      continue;
    }
    const street = [clean(r['Nome da Rua']), clean(r['Numero Rua'])].filter(Boolean).join(', ');
    prices.push({
      fuel,
      priceMilli,
      observedAt,
      station: {
        cnpj,
        name,
        brand: clean(r['Bandeira']),
        address: [street || null, clean(r['Complemento'])].filter(Boolean).join(' - ') || null,
        neighborhood: clean(r['Bairro']),
        cep: cepOf(r['Cep']),
        uf: uf.toUpperCase(),
        municipality: municipality.toUpperCase(),
      },
    });
  }
  return { prices, skipped, outOfRange };
}

/** Lê de URL (http/https) ou de arquivo local. */
export async function loadText(source: string, fetchImpl: typeof fetch = fetch): Promise<string> {
  if (/^https?:\/\//.test(source)) {
    const res = await fetchImpl(source);
    if (!res.ok) throw new Error(`Falha ao baixar ${source}: HTTP ${res.status}`);
    return res.text();
  }
  return readFile(source, 'utf8');
}

function chunks<T>(arr: T[], size: number): T[][] {
  const out: T[][] = [];
  for (let i = 0; i < arr.length; i += size) out.push(arr.slice(i, i + size));
  return out;
}

/**
 * Insere/atualiza postos por CNPJ. `overwrite=false` só insere os que faltam
 * (o cadastro oficial é a fonte principal; o arquivo de preços só completa).
 */
export async function upsertAnpStations(db: Queryable, stations: AnpStation[], now: Date, overwrite: boolean): Promise<number> {
  const unique = [...new Map(stations.map((s) => [s.cnpj, s])).values()];
  const onConflict = overwrite
    ? `do update set name = excluded.name, brand = excluded.brand, address = excluded.address,
         neighborhood = excluded.neighborhood, cep = excluded.cep, uf = excluded.uf,
         municipality = excluded.municipality, anp_seen_at = excluded.anp_seen_at, updated_at = excluded.updated_at`
    : 'do nothing';
  let affected = 0;
  for (const batch of chunks(unique, 1000)) {
    const { rows } = await db.query(
      `insert into stations (cnpj, name, brand, address, neighborhood, cep, uf, municipality, source, anp_seen_at, created_at, updated_at)
       select x.cnpj, x.name, x.brand, x.address, x.neighborhood, x.cep, x.uf, x.municipality, 'anp', $9, $9, $9
         from unnest($1::text[], $2::text[], $3::text[], $4::text[], $5::text[], $6::text[], $7::text[], $8::text[])
              as x(cnpj, name, brand, address, neighborhood, cep, uf, municipality)
       on conflict (cnpj) ${onConflict}
       returning id`,
      [
        batch.map((s) => s.cnpj),
        batch.map((s) => s.name),
        batch.map((s) => s.brand),
        batch.map((s) => s.address),
        batch.map((s) => s.neighborhood),
        batch.map((s) => s.cep),
        batch.map((s) => s.uf),
        batch.map((s) => s.municipality),
        now,
      ],
    );
    affected += rows.length;
  }
  return affected;
}

export async function insertAnpPrices(db: Queryable, prices: AnpPrice[]): Promise<number> {
  let inserted = 0;
  for (const batch of chunks(prices, 2000)) {
    const { rows } = await db.query(
      `insert into price_observations (station_id, fuel, price_milli, source, observed_at)
       select s.id, x.fuel, x.price_milli, 'anp', x.observed_at
         from unnest($1::text[], $2::text[], $3::int[], $4::timestamptz[]) as x(cnpj, fuel, price_milli, observed_at)
         join stations s on s.cnpj = x.cnpj
       on conflict (station_id, fuel, source, observed_at) do nothing
       returning id`,
      [batch.map((p) => p.station.cnpj), batch.map((p) => p.fuel), batch.map((p) => p.priceMilli), batch.map((p) => p.observedAt)],
    );
    inserted += rows.length;
  }
  return inserted;
}

export async function importAnpRegistry(db: Queryable, source: string, now: Date) {
  const stations = parseAnpRegistry(await loadText(source));
  const upserted = await upsertAnpStations(db, stations, now, true);
  return { parsed: stations.length, upserted };
}

export async function importAnpPrices(db: Queryable, sources: readonly string[], now: Date) {
  let parsed = 0;
  let skipped = 0;
  let outOfRange = 0;
  let inserted = 0;
  let newStations = 0;
  for (const source of sources) {
    const r = parseAnpPrices(await loadText(source));
    parsed += r.prices.length;
    skipped += r.skipped;
    outOfRange += r.outOfRange;
    newStations += await upsertAnpStations(db, r.prices.map((p) => p.station), now, false);
    inserted += await insertAnpPrices(db, r.prices);
  }
  return { parsed, skipped, outOfRange, inserted, newStations };
}
