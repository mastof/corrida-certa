import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { buildServer } from '../src/api/server';
import type { Db } from '../src/db';
import { INATIVIDADE, perdaPorInatividade, proximaPerda, semanasInativas } from '../src/domain/rules';
import { offsetM } from '../src/domain/geo';
import { runWeekly } from '../src/jobs/weekly';
import { aplicarInatividade } from '../src/services/inatividade';
import { NOW, PAULISTA, createTestDb, fakePlacesClient, fixture } from './helpers';

const DIA = 86_400_000;
const dias = (n: number, de = NOW) => new Date(de.getTime() + n * DIA);

describe('regra de inatividade (pura)', () => {
  it('nada durante a carência; depois, uma semana inteira por vez', () => {
    const ultima = NOW;
    expect(semanasInativas(ultima, dias(29))).toBe(0);
    expect(semanasInativas(ultima, dias(36))).toBe(0); // 30 dias + 6
    expect(semanasInativas(ultima, dias(37))).toBe(1);
    expect(semanasInativas(ultima, dias(51))).toBe(3);
  });

  it('próxima perda: fim da carência, depois de semana em semana', () => {
    expect(proximaPerda(NOW, dias(10))).toEqual(dias(30));
    expect(proximaPerda(NOW, dias(31))).toEqual(dias(37));
    expect(proximaPerda(NOW, dias(37))).toEqual(dias(44));
  });

  it('cobra só semanas novas e nunca passa do piso', () => {
    expect(perdaPorInatividade(60, 2, 0)).toBe(-2 * INATIVIDADE.pontosPorSemana);
    expect(perdaPorInatividade(60, 2, 2)).toBe(0);
    expect(perdaPorInatividade(60, 3, 2)).toBe(-INATIVIDADE.pontosPorSemana);
    expect(perdaPorInatividade(3, 4, 0)).toBe(-3);
    expect(perdaPorInatividade(0, 10, 0)).toBe(0);
    expect(perdaPorInatividade(-15, 10, 0)).toBe(0); // suspeito não fica mais suspeito por sumir
  });
});

describe('job de inatividade', () => {
  let db: Db;
  let app: ReturnType<typeof buildServer>;
  let agora = NOW;
  let postoId: number;
  const tokens: Record<string, string> = {};
  const ids: Record<string, string> = {};
  const rep = async (who: string) =>
    (await db.query<{ reputation: number }>('select reputation from users where id = $1', [ids[who]])).rows[0]!.reputation;
  const call = async (method: 'GET' | 'POST', url: string, who?: string, payload?: unknown) => {
    const res = await app.inject({ method, url, payload: payload as never, headers: who ? { authorization: `Bearer ${tokens[who]}` } : {} });
    return { status: res.statusCode, body: res.json() };
  };

  beforeAll(async () => {
    db = await createTestDb();
    await db.query('insert into areas (name, lat, lng, radius_m) values ($1, $2, $3, $4)', ['Paulista', PAULISTA.lat, PAULISTA.lng, 2000]);
    await runWeekly(db, { now: NOW, registrySource: fixture('anp-cadastro.csv'), priceSources: [fixture('anp-precos.csv')], places: fakePlacesClient(), googleMaxRequests: 10 });
    app = buildServer({ db, appSecret: 'segredo-de-teste-com-mais-de-32-caracteres', clock: () => agora });
    for (const who of ['parado', 'ativo', 'zerado']) {
      const r = await call('POST', '/v1/users');
      tokens[who] = r.body.token;
      ids[who] = r.body.user.id;
    }
    await db.query('update users set created_at = $1', [dias(-60)]);
    await db.query("update users set reputation = 120 where id = any($1)", [[ids.parado, ids.ativo]]);
    postoId = (await db.query<{ id: number }>("select id from stations where cnpj = '11111111000111'")).rows[0]!.id;
  });
  afterAll(async () => {
    await app.close();
    await db.close();
  });

  it('quem está parado perde pontos; quem participou não; rodar de novo não cobra duas vezes', async () => {
    // 'ativo' informou um preço hoje
    const c = await call('POST', '/v1/contributions', 'ativo', { kind: 'price', stationId: postoId, fuel: 'GASOLINA', price: 6.09, position: offsetM(PAULISTA, 20, 0) });
    expect(c.body).toMatchObject({ result: 'created' });
    // conta criada há 60 dias, sem nada: 30 de carência + 4 semanas inteiras
    const r = await aplicarInatividade(db, NOW);
    expect(await rep('parado')).toBe(120 - 4 * INATIVIDADE.pontosPorSemana);
    expect(await rep('ativo')).toBe(120);
    expect(await rep('zerado')).toBe(0);
    expect(r).toMatchObject({ usuarios: 1, pontos: 20 });

    await aplicarInatividade(db, NOW);
    expect(await rep('parado')).toBe(100);
    await aplicarInatividade(db, dias(7));
    expect(await rep('parado')).toBe(95);
  });

  it('voltar a participar zera a contagem: só perde de novo depois de outra carência', async () => {
    agora = dias(8);
    const c = await call('POST', '/v1/contributions', 'parado', { kind: 'price', stationId: postoId, fuel: 'ETANOL', price: 4.19, position: offsetM(PAULISTA, 20, 0) });
    expect(c.body).toMatchObject({ result: 'created' });
    await aplicarInatividade(db, dias(20));
    expect(await rep('parado')).toBe(95); // 12 dias depois de informar: dentro da carência
    await aplicarInatividade(db, dias(8 + 37));
    expect(await rep('parado')).toBe(90);
  });

  it('o perfil diz quando o motorista perde os próximos pontos', async () => {
    agora = dias(1);
    const { body } = await call('GET', '/v1/me', 'ativo');
    expect(body.inactivity).toMatchObject({ pointsPerWeek: INATIVIDADE.pontosPorSemana, graceDays: 30 });
    expect(new Date(body.inactivity.lastActivityAt)).toEqual(NOW);
    expect(new Date(body.inactivity.nextLossAt)).toEqual(dias(30));
    // com 0 pontos não há o que perder
    expect((await call('GET', '/v1/me', 'zerado')).body.inactivity.nextLossAt).toBeNull();
  });
});
