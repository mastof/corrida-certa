import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import type { Db } from '../src/db';
import { consultaEstado, createOverpassClient, importOsmBrasil, UFS, type OverpassClient } from '../src/importers/osm';
import { NOW, createTestDb } from './helpers';

describe('OpenStreetMap do Brasil todo, por estado', () => {
  let db: Db;
  beforeAll(async () => { db = await createTestDb(); });
  afterAll(async () => { await db.close(); });

  it('tem as 27 UFs e monta a consulta pela área do estado', () => {
    expect(new Set(UFS).size).toBe(27);
    expect(consultaEstado('SP')).toContain('area["ISO3166-2"="BR-SP"][admin_level=4]');
    expect(() => consultaEstado('S P')).toThrow();
  });

  it('o cliente manda a consulta do estado ao Overpass', async () => {
    let corpo = '';
    const fetchFalso = (async (_u: string, init: { body: string }) => {
      corpo = decodeURIComponent(init.body);
      return new Response(JSON.stringify({ elements: [{ type: 'node', id: 1, lat: -9.97, lon: -67.8, tags: { amenity: 'fuel', name: 'Posto A' } }] }));
    }) as unknown as typeof fetch;
    const postos = await createOverpassClient(fetchFalso).postosDoEstado!('AC');
    expect(corpo).toContain('BR-AC');
    expect(postos).toHaveLength(1);
  });

  it('grava cada UF e segue quando uma falha', async () => {
    const cliente: OverpassClient = {
      postos: async () => [],
      postosDoEstado: async (uf) => {
        if (uf === 'RR') throw new Error('Overpass HTTP 504');
        return [{ id: `node/${uf}1`, lat: -10, lng: -50, tags: { amenity: 'fuel', name: `Posto ${uf}` } }];
      },
    };
    const r = await importOsmBrasil(db, cliente, { now: NOW, ufs: ['AC', 'RR', 'AP'], pausaMs: 0 });
    expect(r.ufs).toBe(2);
    expect(r.criado).toBe(2);
    expect(r.falhas).toEqual(['RR: Overpass HTTP 504']);
    const { rows } = await db.query<{ n: number }>("select count(*)::int as n from stations where osm_id like 'node/%'");
    expect(rows[0]!.n).toBe(2);
  });
});
