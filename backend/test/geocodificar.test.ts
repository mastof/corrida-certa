import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import type { Db } from '../src/db';
import { createNominatim, geocodificarPostos, partesDoEndereco, type Geocodificador } from '../src/importers/geocodificar';
import { NOW, createTestDb } from './helpers';

describe('lugar pelo endereço da ANP', () => {
  it('separa rua e número e tira o complemento', () => {
    expect(partesDoEndereco('AV PAULISTA, 1000 - LOJA 2')).toEqual({ rua: 'Avenida PAULISTA', numero: '1000' });
    expect(partesDoEndereco('R AUGUSTA 1200')).toEqual({ rua: 'Rua AUGUSTA', numero: '1200' });
    expect(partesDoEndereco('RODOVIA BR-364 (RIO BRANCO-CRUZEIRO DO SUL) - ATE 2, 2755')).toEqual({ rua: 'RODOVIA BR-364 (RIO BRANCO-CRUZEIRO DO SUL)', numero: null });
    expect(partesDoEndereco('ROD BR 116 KM 5')).toEqual({ rua: 'Rodovia BR 116 KM 5', numero: null });
    expect(partesDoEndereco(null)).toBeNull();
  });

  it('o cliente manda rua, cidade e estado e respeita o intervalo', async () => {
    const urls: string[] = [];
    const t0 = Date.now();
    const f = (async (u: string) => { urls.push(u); return new Response(JSON.stringify([{ lat: '-23.56', lon: '-46.65', category: 'building', type: 'yes' }])); }) as unknown as typeof fetch;
    const g = createNominatim(f, { intervaloMs: 200, url: 'http://x/search' });
    await g.procurar({ rua: 'Avenida Paulista', numero: '1000', cidade: 'São Paulo', uf: 'SP', cep: null });
    const r = await g.procurar({ rua: 'Rua Augusta', numero: null, cidade: 'São Paulo', uf: 'SP', cep: null });
    expect(Date.now() - t0).toBeGreaterThanOrEqual(190);
    expect(decodeURIComponent(urls[0]!)).toContain('street=1000+Avenida+Paulista');
    expect(decodeURIComponent(urls[0]!)).toContain('state=São+Paulo');
    expect(r).toEqual({ lat: -23.56, lng: -46.65, tipo: 'building/yes' });
  });

  describe('no banco', () => {
    let db: Db;
    beforeAll(async () => {
      db = await createTestDb();
      const posto = async (cnpj: string | null, extra: Record<string, unknown>) => {
        const { rows } = await db.query<{ id: number }>(
          `insert into stations (cnpj, name, brand, address, uf, municipality, lat, lng, osm_id, location_source, source, created_at, updated_at)
           values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $12) returning id`,
          [cnpj, extra.name ?? 'POSTO', extra.brand ?? null, extra.address ?? null, extra.uf ?? null, extra.municipality ?? null,
            extra.lat ?? null, extra.lng ?? null, extra.osm_id ?? null, extra.lat ? 'osm' : null, cnpj ? 'anp' : 'osm', NOW],
        );
        return rows[0]!.id;
      };
      const comPreco = async (id: number) =>
        db.query("insert into price_observations (station_id, fuel, price_milli, source, observed_at) values ($1, 'GASOLINA', 6290, 'anp', $2)", [id, new Date(NOW.getTime() - 3 * 86_400_000)]);
      await comPreco(await posto('00000000000101', { address: 'AV PAULISTA, 1000', uf: 'SP', municipality: 'SAO PAULO', brand: 'IPIRANGA' }));
      await comPreco(await posto('00000000000102', { address: 'R AUGUSTA, 1200', uf: 'SP', municipality: 'SAO PAULO' }));
      await comPreco(await posto('00000000000103', { address: 'R LONGE, 1', uf: 'SP', municipality: 'SAO PAULO' }));
      await comPreco(await posto('00000000000104', { address: 'R SUMIU, 1', uf: 'SP', municipality: 'SAO PAULO' }));
      await posto('00000000000105', { address: 'R SEM PRECO, 1', uf: 'SP', municipality: 'SAO PAULO' });
      // posto do OSM sem par, a 50 m de onde o endereço da Paulista cai
      await posto(null, { name: 'Posto Ipiranga', brand: 'Ipiranga', lat: -23.5615, lng: -46.6559, osm_id: 'node/9' });
    });
    afterAll(async () => { await db.close(); });

    it('acha, junta com o OSM, recusa longe da cidade e não repete', async () => {
      const geo: Geocodificador = {
        procurar: async (q) => {
          if (q.rua.includes('PAULISTA')) return { lat: -23.5611, lng: -46.6559, tipo: 'building/yes' };
          if (q.rua.includes('AUGUSTA')) return { lat: -23.555, lng: -46.66, tipo: 'building/yes' };
          if (q.rua.includes('LONGE')) return { lat: -22.9, lng: -43.2, tipo: 'highway/residential' }; // Rio: longe de SP
          return null;
        },
      };
      const r = await geocodificarPostos(db, geo, { now: NOW });
      expect(r).toMatchObject({ procurados: 4, achados: 2, juntadosComOsm: 1, longeDaCidade: 1, semResultado: 1 });
      const { rows } = await db.query<{ cnpj: string; lat: number | null; location_source: string | null; osm_id: string | null }>(
        "select cnpj, lat, location_source, osm_id from stations where cnpj like '0000000000010%' order by cnpj",
      );
      expect(rows[0]).toMatchObject({ lat: -23.5615, osm_id: 'node/9' }); // ficou a coordenada exata do OSM
      expect(rows[1]).toMatchObject({ lat: -23.555, location_source: 'endereco' });
      expect(rows[2]!.lat).toBeNull();
      expect(rows[4]!.lat).toBeNull(); // sem preço: nem procura
      const { rows: osm } = await db.query("select 1 from stations where osm_id = 'node/9' and cnpj is null");
      expect(osm).toHaveLength(0); // o posto só do OSM virou o da ANP
      expect((await geocodificarPostos(db, geo, { now: NOW })).procurados).toBe(0);
    });
  });
});
