import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { buildServer } from '../src/api/server';
import type { Db } from '../src/db';
import { offsetM } from '../src/domain/geo';
import { runWeekly } from '../src/jobs/weekly';
import { expireContributions } from '../src/services/contributions';
import { NOW, PAULISTA, createTestDb, fakePlacesClient, fixture, hoursLater } from './helpers';

const SECRET = 'segredo-de-teste-com-mais-de-32-caracteres';

describe('API: postos próximos + validação colaborativa', () => {
  let db: Db;
  let now = NOW;
  let app: ReturnType<typeof buildServer>;
  let paulistaId: number;
  const tokens: Record<string, string> = {};
  const ids: Record<string, string> = {};

  const call = async (method: 'GET' | 'POST', url: string, who?: string, payload?: unknown) => {
    const res = await app.inject({
      method,
      url,
      payload: payload as object | undefined,
      headers: who ? { authorization: `Bearer ${tokens[who]}` } : {},
    });
    return { status: res.statusCode, body: res.json() };
  };
  const near = (m = 50) => offsetM(PAULISTA, m, 0);
  const meRep = async (who: string) => (await call('GET', '/v1/me', who)).body.user.reputation;

  beforeAll(async () => {
    db = await createTestDb();
    await db.query('insert into areas (name, lat, lng, radius_m) values ($1, $2, $3, $4)', ['Paulista', PAULISTA.lat, PAULISTA.lng, 2000]);
    await runWeekly(db, {
      now: NOW,
      registrySource: fixture('anp-cadastro.csv'),
      priceSources: [fixture('anp-precos.csv')],
      places: fakePlacesClient(),
      googleMaxRequests: 10,
    });
    app = buildServer({ db, appSecret: SECRET, clock: () => now });
    for (const who of ['ana', 'bia', 'caio', 'davi']) {
      // conferir e denunciar pedem conta com e-mail
      const r = await call('POST', '/v1/auth/register', undefined, { email: `${who}@exemplo.test`, password: 'senha-de-teste-1' });
      tokens[who] = r.body.token;
      ids[who] = r.body.user.id;
    }
    const { rows } = await db.query<{ id: number }>("select id from stations where cnpj = '11111111000111'");
    paulistaId = rows[0]!.id;
  });

  afterAll(async () => {
    await app.close();
    await db.close();
  });

  it('lista postos próximos com o preço mais recente e a fonte', async () => {
    const r = await call('GET', `/v1/stations/nearby?lat=${PAULISTA.lat}&lng=${PAULISTA.lng}&radius=2000`);
    expect(r.status).toBe(200);
    expect(r.body.stations.map((s: { name: string }) => s.name)).toEqual([
      // com preço primeiro (por distância), depois os sem preço
      'AUTO POSTO PAULISTA LTDA',
      'POSTO CONSOLACAO COMBUSTIVEIS LTDA',
      'Posto Independente',
    ]);
    const paulista = r.body.stations[0];
    expect(paulista.distanceM).toBe(0);
    // Google (04/12) é mais novo que a ANP (01/12) para gasolina; etanol só tem ANP.
    expect(paulista.prices.GASOLINA).toMatchObject({ price: 6.199, source: 'google' });
    expect(paulista.prices.ETANOL).toMatchObject({ price: 4.29, source: 'anp' });
  });

  it('ordena por preço quando pedido', async () => {
    const r = await call('GET', `/v1/stations/nearby?lat=${PAULISTA.lat}&lng=${PAULISTA.lng}&radius=2000&fuel=GASOLINA&sort=price`);
    expect(r.body.stations.map((s: { prices: { GASOLINA: { price: number } } }) => s.prices.GASOLINA.price)).toEqual([6.199, 6.39]);
  });

  it('exige token para contribuir', async () => {
    const r = await call('POST', '/v1/contributions', undefined, { kind: 'station_closed', stationId: paulistaId, position: near() });
    expect(r.status).toBe(401);
  });

  it('reporte de preço: pendente -> mesmo preço vira voto -> confirma com o 3º', async () => {
    const r1 = await call('POST', '/v1/contributions', 'ana', { kind: 'price', stationId: paulistaId, fuel: 'GASOLINA', price: 6.09, position: near() });
    expect(r1.status).toBe(201);
    expect(r1.body.contribution).toMatchObject({ status: 'pending', score: 1, requiredScore: 3, suspicious: false });
    const cid = r1.body.contribution.id;

    // Aparece para o app perguntar "confere?"
    const pend = await call('GET', `/v1/contributions/nearby?lat=${PAULISTA.lat}&lng=${PAULISTA.lng}`, 'caio');
    expect(pend.body.contributions.map((c: { id: number }) => c.id)).toContain(cid);
    // ...mas não para quem reportou
    const own = await call('GET', `/v1/contributions/nearby?lat=${PAULISTA.lat}&lng=${PAULISTA.lng}`, 'ana');
    expect(own.body.contributions).toHaveLength(0);

    // Bia informa R$ 6,10 (dentro da tolerância de R$ 0,02) -> vira voto de confirmação
    const r2 = await call('POST', '/v1/contributions', 'bia', { kind: 'price', stationId: paulistaId, fuel: 'GASOLINA', price: 6.1, position: near(80) });
    expect(r2.status).toBe(200);
    expect(r2.body).toMatchObject({ result: 'merged', contribution: { id: cid, score: 2, status: 'pending' } });

    // Caio longe do posto não pode votar
    const far = await call('POST', `/v1/contributions/${cid}/votes`, 'caio', { vote: 1, position: offsetM(PAULISTA, 2000, 0) });
    expect(far.status).toBe(403);
    expect(far.body.error).toBe('too_far');

    const r3 = await call('POST', `/v1/contributions/${cid}/votes`, 'caio', { vote: 1, position: near(100) });
    expect(r3.body.contribution).toMatchObject({ status: 'confirmed', score: 3 });

    const st = await call('GET', `/v1/stations/${paulistaId}`);
    expect(st.body.prices.GASOLINA).toMatchObject({ price: 6.09, source: 'user' });
    expect(st.body.pendingReports).toHaveLength(0);
    expect(await meRep('ana')).toBe(10);
    expect(await meRep('bia')).toBe(2);
    expect(await meRep('caio')).toBe(2);
  });

  it('preço suspeito (longe da referência) precisa de mais votos e pode ser rejeitado', async () => {
    const r = await call('POST', '/v1/contributions', 'davi', { kind: 'price', stationId: paulistaId, fuel: 'ETANOL', price: 2.5, position: near() });
    expect(r.body.contribution).toMatchObject({ suspicious: true, requiredScore: 5 });
    const cid = r.body.contribution.id;

    expect((await call('POST', `/v1/contributions/${cid}/votes`, 'davi', { vote: 1, position: near() })).body.error).toBe('own_contribution');
    await call('POST', `/v1/contributions/${cid}/votes`, 'ana', { vote: -1, position: near() });
    expect((await call('POST', `/v1/contributions/${cid}/votes`, 'ana', { vote: -1, position: near() })).status).toBe(409);
    await call('POST', `/v1/contributions/${cid}/votes`, 'bia', { vote: -1, position: near() });
    const last = await call('POST', `/v1/contributions/${cid}/votes`, 'caio', { vote: -1, position: near() });
    expect(last.body.contribution.status).toBe('rejected');

    expect((await call('GET', `/v1/stations/${paulistaId}`)).body.prices.ETANOL).toMatchObject({ price: 4.29, source: 'anp' });
    expect(await meRep('davi')).toBe(-15);
    expect(await meRep('ana')).toBe(12);
  });

  it('recusa preço absurdo e posto duplicado', async () => {
    const r = await call('POST', '/v1/contributions', 'bia', { kind: 'price', stationId: paulistaId, fuel: 'DIESEL', price: 0.5, position: near() });
    expect(r.status).toBe(422);
    const dup = await call('POST', '/v1/contributions', 'bia', { kind: 'new_station', name: 'Posto Fantasma', position: near(10) });
    expect(dup.status).toBe(409);
    expect(dup.body).toMatchObject({ error: 'station_exists', stationId: paulistaId });
  });

  it('posto novo confirmado pela comunidade aparece na busca', async () => {
    const spot = offsetM(PAULISTA, -900, 0);
    const r = await call('POST', '/v1/contributions', 'ana', { kind: 'new_station', name: 'Posto da Comunidade', brand: 'ALE', position: spot });
    const cid = r.body.contribution.id;
    await call('POST', `/v1/contributions/${cid}/votes`, 'bia', { vote: 1, position: spot });
    const done = await call('POST', `/v1/contributions/${cid}/votes`, 'caio', { vote: 1, position: spot });
    expect(done.body.contribution.status).toBe('confirmed');

    const list = await call('GET', `/v1/stations/nearby?lat=${spot.lat}&lng=${spot.lng}&radius=200`);
    expect(list.body.stations[0]).toMatchObject({ name: 'Posto da Comunidade', brand: 'ALE', distanceM: 0 });
  });

  it('pendências expiram (preço em 48 h)', async () => {
    const r = await call('POST', '/v1/contributions', 'bia', { kind: 'price', stationId: paulistaId, fuel: 'GASOLINA_ADITIVADA', price: 6.49, position: near() });
    expect(r.body.contribution.status).toBe('pending');
    expect(await expireContributions(db, hoursLater(47))).toBe(0);
    now = hoursLater(49);
    expect(await expireContributions(db, now)).toBeGreaterThanOrEqual(1);
    const vote = await call('POST', `/v1/contributions/${r.body.contribution.id}/votes`, 'caio', { vote: 1, position: near() });
    expect(vote.body.error).toBe('not_pending');
    now = NOW;
  });

  it('valida a entrada', async () => {
    expect((await call('GET', '/v1/stations/nearby?lat=999&lng=0')).status).toBe(400);
    expect((await call('POST', '/v1/contributions', 'ana', { kind: 'price', stationId: paulistaId, fuel: 'QUEROSENE', price: 5, position: near() })).status).toBe(400);
  });
});
