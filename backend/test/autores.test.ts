import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { buildServer } from '../src/api/server';
import type { Db } from '../src/db';
import { offsetM } from '../src/domain/geo';
import { runWeekly } from '../src/jobs/weekly';
import { NOW, PAULISTA, createTestDb, fakePlacesClient, fixture } from './helpers';

const SECRET = 'segredo-de-teste-com-mais-de-32-caracteres';
const JPEG = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01, 0xff, 0xd9]);

describe('nome e foto de quem informou o preço', () => {
  let db: Db;
  let app: ReturnType<typeof buildServer>;
  let postoId: number;
  const tokens: Record<string, string> = {};
  const ids: Record<string, string> = {};
  const perto = (m = 30) => offsetM(PAULISTA, m, 0);

  const call = async (method: 'GET' | 'POST' | 'PATCH' | 'PUT', url: string, who?: string, payload?: unknown, tipo?: string) => {
    const headers: Record<string, string> = who ? { authorization: `Bearer ${tokens[who]}` } : {};
    if (tipo) headers['content-type'] = tipo;
    const res = await app.inject({ method, url, payload: payload as never, headers });
    return { status: res.statusCode, body: res.json() };
  };

  beforeAll(async () => {
    db = await createTestDb();
    await db.query('insert into areas (name, lat, lng, radius_m) values ($1, $2, $3, $4)', ['Paulista', PAULISTA.lat, PAULISTA.lng, 2000]);
    await runWeekly(db, { now: NOW, registrySource: fixture('anp-cadastro.csv'), priceSources: [fixture('anp-precos.csv')], places: fakePlacesClient(), googleMaxRequests: 10 });
    app = buildServer({ db, appSecret: SECRET, clock: () => NOW });
    for (const who of ['ana', 'bia', 'caio']) {
      // conferir e denunciar pedem conta com e-mail
      const r = await call('POST', '/v1/auth/register', undefined, { email: `${who}@exemplo.test`, password: 'senha-de-teste-1' });
      tokens[who] = r.body.token;
      ids[who] = r.body.user.id;
    }
    postoId = (await db.query<{ id: number }>("select id from stations where cnpj = '11111111000111'")).rows[0]!.id;
    await call('PATCH', '/v1/me', 'ana', { name: 'Ana Lima' });
    await call('PUT', '/v1/me/photo', 'ana', JPEG, 'image/jpeg');
  });
  afterAll(async () => {
    await app.close();
    await db.close();
  });

  it('preço pendente mostra quem informou (com nome e foto)', async () => {
    await call('POST', '/v1/contributions', 'ana', { kind: 'price', stationId: postoId, fuel: 'GASOLINA', price: 6.09, position: perto() });
    const d = await call('GET', `/v1/stations/${postoId}`);
    expect(d.body.pendingReports[0].author).toMatchObject({ id: ids.ana, name: 'Ana Lima', level: 'novato', photoUrl: expect.stringContaining('/photo') });
    // as pendências por perto (o "confere?") também trazem o autor
    const p = await call('GET', `/v1/contributions/nearby?lat=${PAULISTA.lat}&lng=${PAULISTA.lng}`, 'bia');
    expect(p.body.contributions[0].author).toMatchObject({ name: 'Ana Lima' });
  });

  it('preço confirmado continua mostrando quem informou; preço da ANP não tem autor', async () => {
    const { body } = await call('GET', `/v1/contributions/nearby?lat=${PAULISTA.lat}&lng=${PAULISTA.lng}`, 'bia');
    const id = body.contributions[0].id;
    await call('POST', `/v1/contributions/${id}/votes`, 'bia', { vote: 1, position: perto() });
    await call('POST', `/v1/contributions/${id}/votes`, 'caio', { vote: 1, position: perto() });
    const d = await call('GET', `/v1/stations/${postoId}`);
    expect(d.body.prices.GASOLINA).toMatchObject({ source: 'user', author: { name: 'Ana Lima' } });
    expect(d.body.prices.ETANOL).toMatchObject({ source: 'anp', author: null });
    const lista = await call('GET', `/v1/stations/nearby?lat=${PAULISTA.lat}&lng=${PAULISTA.lng}&radius=500`);
    expect(lista.body.stations[0].prices.GASOLINA.author.name).toBe('Ana Lima');
  });

  it('sem nome aparece só o nível; bloqueado aparece sem nome e sem foto', async () => {
    await call('POST', '/v1/contributions', 'bia', { kind: 'price', stationId: postoId, fuel: 'ETANOL', price: 4.19, position: perto() });
    let d = await call('GET', `/v1/stations/${postoId}`);
    expect(d.body.pendingReports.find((x: { fuel: string }) => x.fuel === 'ETANOL').author).toEqual({ id: ids.bia, name: null, level: 'novato', photoUrl: null });

    await db.query('update users set banned = true where id = $1', [ids.ana]);
    d = await call('GET', `/v1/stations/${postoId}`);
    expect(d.body.prices.GASOLINA.author).toMatchObject({ name: null, photoUrl: null });
  });
});
