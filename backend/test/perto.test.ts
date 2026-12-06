import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import type { Db } from '../src/db';
import { findNearby } from '../src/services/stations';
import { NOW, PAULISTA, createTestDb } from './helpers';

describe('postos perto: os com preço não ficam de fora pelo limite', () => {
  let db: Db;
  beforeAll(async () => {
    db = await createTestDb();
    // 5 postos sem preço bem perto, 1 com preço mais longe
    for (let i = 0; i < 5; i++) {
      await db.query(
        `insert into stations (name, lat, lng, osm_id, location_source, source, created_at, updated_at) values ($1, $2, $3, $4, 'osm', 'osm', $5, $5)`,
        [`Sem preço ${i}`, PAULISTA.lat + i * 0.0002, PAULISTA.lng, `node/${i}`, NOW],
      );
    }
    const { rows } = await db.query<{ id: number }>(
      `insert into stations (cnpj, name, lat, lng, location_source, source, created_at, updated_at) values ('11111111000111', 'Com preço', $1, $2, 'osm', 'anp', $3, $3) returning id`,
      [PAULISTA.lat + 0.01, PAULISTA.lng, NOW],
    );
    await db.query("insert into price_observations (station_id, fuel, price_milli, source, observed_at) values ($1, 'GASOLINA', 6290, 'anp', $2)", [rows[0]!.id, new Date(NOW.getTime() - 86_400_000)]);
  });
  afterAll(async () => { await db.close(); });

  it('com limite 3, o posto com preço vem primeiro e os sem preço completam', async () => {
    const r = await findNearby(db, { ...PAULISTA, radiusM: 3000, fuel: 'GASOLINA', sort: 'distance', limit: 3 }, NOW);
    expect(r.map((s) => s.name)).toEqual(['Com preço', 'Sem preço 0', 'Sem preço 1']);
    const semCombustivel = await findNearby(db, { ...PAULISTA, radiusM: 3000, sort: 'distance', limit: 2 }, NOW);
    expect(semCombustivel[0]!.name).toBe('Com preço');
  });
});
