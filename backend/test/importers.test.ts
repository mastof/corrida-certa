import { readFileSync } from 'node:fs';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import type { Db } from '../src/db';
import { parseAnpPrices, parseAnpRegistry, parseBrDate } from '../src/importers/anp';
import { collectArea, parseFuelPrices, type GooglePlace } from '../src/importers/google';
import { runWeekly } from '../src/jobs/weekly';
import { NOW, PAULISTA, createTestDb, fakePlacesClient, fixture, googlePlaces } from './helpers';

describe('parser ANP', () => {
  it('lê o cadastro e ignora linhas incompletas', () => {
    const rows = parseAnpRegistry(readFileSync(fixture('anp-cadastro.csv'), 'utf8'));
    expect(rows.map((r) => r.cnpj)).toEqual(['11111111000111', '22222222000122', '33333333000133']);
    expect(rows[0]).toMatchObject({ name: 'AUTO POSTO PAULISTA LTDA', cep: '01310100', uf: 'SP', brand: 'IPIRANGA' });
    // o cadastro real perde o zero da frente do CEP ("1301000"): tem que voltar a ter 8 dígitos
    expect(rows[2]!.cep).toBe('01301000');
  });

  it('lê preços (BOM, CRLF, vírgula decimal, aspas com ";") e descarta lixo', () => {
    const { prices, skipped } = parseAnpPrices(readFileSync(fixture('anp-precos.csv'), 'utf8'));
    expect(skipped).toBe(2); // produto desconhecido + data inválida
    expect(prices).toHaveLength(4);
    expect(prices[0]).toMatchObject({ fuel: 'GASOLINA', priceMilli: 6290 });
    expect(prices[0]!.station.cnpj).toBe('11111111000111');
    expect(prices[2]!.station.address).toBe('RUA DA CONSOLACAO, 500 - LOJA 1; FUNDOS');
    expect(prices[3]).toMatchObject({ fuel: 'GASOLINA_ADITIVADA', priceMilli: 6590 });
  });

  it('data da coleta vira meio-dia de Brasília', () => {
    expect(parseBrDate('01/12/2026')?.toISOString()).toBe('2026-12-01T15:00:00.000Z');
    expect(parseBrDate('2026-12-01')).toBeNull();
  });
});

describe('Google Places', () => {
  it('converte Money (units + nanos) e ignora tipos sem mapeamento', () => {
    const prices = parseFuelPrices(googlePlaces[0]!);
    expect(prices).toEqual([{ fuel: 'GASOLINA', priceMilli: 6199, observedAt: new Date('2026-12-04T10:00:00Z') }]);
  });

  it('divide a área quando a busca volta cheia e respeita o orçamento', async () => {
    const full: GooglePlace[] = Array.from({ length: 20 }, (_, i) => ({ id: `p${i}` }));
    const client = fakePlacesClient(full);
    const budget = { remaining: 3 };
    const r = await collectArea(client, PAULISTA, 4000, budget);
    expect(client.calls).toBe(3);
    expect(r.truncated).toBe(true);
    expect(budget.remaining).toBe(0);
  });
});

describe('job semanal (ANP + Google) no banco', () => {
  let db: Db;
  beforeEach(async () => {
    db = await createTestDb();
  });
  afterEach(async () => {
    await db.close();
  });

  it('importa, vincula postos do Google aos da ANP e é idempotente', async () => {
    await db.query('insert into areas (name, lat, lng, radius_m) values ($1, $2, $3, $4)', ['Paulista', PAULISTA.lat, PAULISTA.lng, 2000]);
    const opts = {
      now: NOW,
      registrySource: fixture('anp-cadastro.csv'),
      priceSources: [fixture('anp-precos.csv')],
      places: fakePlacesClient(),
      googleMaxRequests: 10,
    };
    const r1 = await runWeekly(db, opts);
    expect(r1.anpRegistry).toEqual({ parsed: 3, upserted: 3 });
    expect(r1.anpPrices).toMatchObject({ parsed: 4, skipped: 2, inserted: 4, newStations: 1 });
    expect(r1.google).toMatchObject({ requests: 1, places: 3, matched: 2, created: 1, prices: 1 });

    const { rows } = await db.query(
      'select cnpj, google_place_id, lat, location_source, source from stations order by id',
    );
    expect(rows).toEqual([
      { cnpj: '11111111000111', google_place_id: 'g-paulista', lat: PAULISTA.lat, location_source: 'google', source: 'anp' },
      { cnpj: '22222222000122', google_place_id: 'g-consolacao', lat: expect.any(Number), location_source: 'google', source: 'anp' },
      { cnpj: '33333333000133', google_place_id: null, lat: null, location_source: null, source: 'anp' },
      { cnpj: '44444444000144', google_place_id: null, lat: null, location_source: null, source: 'anp' },
      { cnpj: null, google_place_id: 'g-novo', lat: expect.any(Number), location_source: 'google', source: 'google' },
    ]);

    // Rodar de novo não duplica nada.
    const r2 = await runWeekly(db, { ...opts, places: fakePlacesClient() });
    expect(r2.anpPrices).toMatchObject({ inserted: 0, newStations: 0 });
    expect(r2.google).toMatchObject({ linked: 3, created: 0, prices: 0 });
    const { rows: runs } = await db.query('select job, error from import_runs order by id');
    expect(runs).toHaveLength(8);
    expect(runs.every((r) => r.error === null)).toBe(true);
  });
});
