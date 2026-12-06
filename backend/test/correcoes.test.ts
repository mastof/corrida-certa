import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { lerToken } from '../src/api/auth';
import { buildServer } from '../src/api/server';
import { lerTrustProxy } from '../src/config';
import type { Db } from '../src/db';
import { itensValidos } from '../src/domain/avaliacoes';
import { offsetM } from '../src/domain/geo';
import { codigoEm } from '../src/domain/totp';
import { parseAnpPrices } from '../src/importers/anp';
import { geocodificarPostos, type Geocodificador } from '../src/importers/geocodificar';
import { fundirPostos } from '../src/importers/osm';
import { bandeira, proporLigacoes } from '../src/importers/reconciliar';
import { recusaPglite, tarefaDeHora } from '../src/jobs/tarefas';
import { criarAdmin } from '../src/services/admin';
import { CorreioNaMemoria, CorreioNoLog, type Correio } from '../src/services/correio';
import { inicioDoHistoricoGratis } from '../src/services/corridas';
import { limitarContexto } from '../src/services/erros';
import { NOW, PAULISTA, createTestDb } from './helpers';

const SECRET = 'segredo-de-teste-com-mais-de-32-caracteres';
const CAMINHO = '/painel-teste12345';
const SEGREDO_2FA = 'JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP';

/** Posto ativo com lugar, direto no banco. */
async function posto(db: Db, nome: string, lugar = PAULISTA, cnpj: string | null = null) {
  const { rows } = await db.query<{ id: number }>(
    `insert into stations (cnpj, name, lat, lng, location_source, source) values ($1, $2, $3, $4, 'osm', $5) returning id`,
    [cnpj, nome, lugar.lat, lugar.lng, cnpj ? 'anp' : 'osm'],
  );
  return rows[0]!.id;
}

describe('regras puras', () => {
  it('TRUST_PROXY: endereços ou número de proxies, nunca "true"', () => {
    expect(lerTrustProxy(undefined)).toBe(false);
    expect(lerTrustProxy('0')).toBe(false);
    expect(lerTrustProxy('127.0.0.1')).toEqual(['127.0.0.1']);
    expect(lerTrustProxy('127.0.0.1, 10.0.0.0/8')).toEqual(['127.0.0.1', '10.0.0.0/8']);
    expect(lerTrustProxy('1')).toBe(1);
    expect(() => lerTrustProxy('true')).toThrow(/X-Forwarded-For/);
  });

  it('bandeira desconhecida é null ("AUTO POSTO X" não é bandeira) e não impede a ligação', () => {
    expect(bandeira('AUTO POSTO SAO JOSE LTDA')).toBeNull();
    expect(bandeira('Ipiranga')).toBe('IPIRANGA');
    const SP = { uf: 'SP', nome: 'São Paulo', lat: -23.5329, lng: -46.6395 };
    const r = proporLigacoes(
      [{ id: 1, name: 'AUTO POSTO SAO JOSE', brand: null, address: 'Rua Augusta, 1200', lat: -23.55, lng: -46.64 }],
      [{ id: 10, name: 'AUTO POSTO SAO JOSE LTDA', brand: 'IPIRANGA', address: 'RUA AUGUSTA, 1200', uf: 'SP', municipality: 'SAO PAULO' }],
      [SP],
    );
    expect(r.map((l) => [l.osm, l.anp])).toEqual([[1, 10]]);
  });

  it('itens de avaliação: "constructor" e "__proto__" não são itens', () => {
    expect(itensValidos(['constructor', '__proto__', 'toString', 'pix'])).toEqual(['pix']);
  });

  it('contexto do erro: limitado antes de virar JSON (sempre JSON válido)', () => {
    const grande = Object.fromEntries(Array.from({ length: 100 }, (_, i) => [`chave${i}`, 'x'.repeat(2000)]));
    const j = limitarContexto(grande)!;
    expect(j.length).toBeLessThanOrEqual(8000);
    expect(() => JSON.parse(j)).not.toThrow();
    expect(JSON.parse(limitarContexto({ a: '😀'.repeat(400), b: { c: [1, 2] } })!).b).toBe('{"c":[1,2]}');
  });

  it('ANP: preço fora da faixa do combustível é pulado e contado', () => {
    const csv = [
      'Regiao - Sigla;Estado - Sigla;Municipio;Revenda;CNPJ da Revenda;Nome da Rua;Numero Rua;Complemento;Bairro;Cep;Produto;Data da Coleta;Valor de Venda;Valor de Compra;Unidade de Medida;Bandeira',
      'SE;SP;SAO PAULO;POSTO A;11.111.111/0001-11;RUA A;1;;B;01310-100;GASOLINA;01/12/2026;0,63;;R$ / litro;IPIRANGA',
      'SE;SP;SAO PAULO;POSTO A;11.111.111/0001-11;RUA A;1;;B;01310-100;ETANOL;01/12/2026;429,00;;R$ / litro;IPIRANGA',
      'SE;SP;SAO PAULO;POSTO A;11.111.111/0001-11;RUA A;1;;B;01310-100;GASOLINA;02/12/2026;6,29;;R$ / litro;IPIRANGA',
    ].join('\n');
    const r = parseAnpPrices(csv);
    expect(r).toMatchObject({ skipped: 0, outOfRange: 2 });
    expect(r.prices.map((p) => p.priceMilli)).toEqual([6290]);
  });

  it('histórico grátis: do 1º dia do mês retrasado, 00:00 em Brasília', () => {
    expect(inicioDoHistoricoGratis(new Date('2026-12-06T12:00:00-03:00')).toISOString()).toBe('2026-10-01T03:00:00.000Z');
    // 1º de março às 01:00 em Brasília (ainda 28/02 no relógio de lá? não: já é março)
    expect(inicioDoHistoricoGratis(new Date('2026-03-01T01:00:00-03:00')).toISOString()).toBe('2026-01-01T03:00:00.000Z');
    // 01/03 02:00 UTC ainda é 28/02 em Brasília
    expect(inicioDoHistoricoGratis(new Date('2026-03-01T02:00:00Z')).toISOString()).toBe('2025-12-01T03:00:00.000Z');
  });

  it('jobs de linha de comando recusam PGlite sem FORCAR=1', () => {
    expect(recusaPglite('pglite:./.data/pg', {})).toMatch(/FORCAR=1/);
    expect(recusaPglite('pglite:./.data/pg', { FORCAR: '1' })).toBeNull();
    expect(recusaPglite('postgres://x@localhost/db', {})).toBeNull();
  });
});

describe('API: entradas ruins, limites e contas', () => {
  let db: Db;
  let app: ReturnType<typeof buildServer>;
  let agora = NOW;
  const correio = new CorreioNaMemoria();
  const call = async (method: 'GET' | 'POST' | 'PUT', url: string, token?: string, payload?: unknown, ip = '10.0.0.1') => {
    const res = await app.inject({ method, url, payload: payload as never, remoteAddress: ip, headers: token ? { authorization: `Bearer ${token}` } : {} });
    return { status: res.statusCode, body: res.body ? res.json() : null };
  };
  const registrar = async (email: string, token?: string, ip?: string) =>
    call('POST', '/v1/auth/register', token, { email, password: 'senha-de-teste-1' }, ip);

  beforeAll(async () => {
    db = await createTestDb();
    app = buildServer({ db, appSecret: SECRET, clock: () => agora, correio });
  });
  afterAll(async () => {
    await app.close();
    await db.close();
  });

  it('id maior que um integer do Postgres responde 400, não 500', async () => {
    expect((await call('GET', '/v1/stations/99999999999')).status).toBe(400);
    expect((await call('GET', '/v1/stations/99999999999/reviews')).status).toBe(400);
    const ana = (await registrar('ana@x.test')).body.token;
    expect((await call('POST', '/v1/contributions/99999999999/votes', ana, { vote: 1, position: PAULISTA })).status).toBe(400);
    expect((await call('POST', '/v1/contributions', ana, { kind: 'price', stationId: 99999999999, fuel: 'GASOLINA', price: 6.1, position: PAULISTA })).status).toBe(400);
  });

  it('NUL (\\u0000) e meio emoji no texto não derrubam o servidor', async () => {
    const ana = (await call('POST', '/v1/auth/login', undefined, { email: 'ana@x.test', password: 'senha-de-teste-1' })).body.token;
    const v = await call('PUT', '/v1/me/vehicle', ana, { vehicle: { tipo: 'Car\u0000ro', 'cha\u0000ve': 'x\ud800y' } });
    expect(v.status).toBe(200);
    expect(v.body.vehicle).toEqual({ tipo: 'Carro', chave: 'x�y' });
    const e = await call('POST', '/v1/errors', undefined, { kind: 'erro', exception: 'Ex\u0000c', message: 'a\u0000b', context: { k: '\u0000' } });
    expect(e.status).toBe(201);
    const r = await call('PUT', '/v1/rides/0b5f3b0e-2a5d-4c1e-9a7b-3f1d2c4e5a6b', ana, { startedAt: '2026-12-05T10:00:00-03:00', platform: 'Ub\u0000er', amount: 10, distanceKm: 3 });
    expect(r.status).toBe(200);
    expect(r.body.ride.platform).toBe('Uber');
  });

  it('erro com contexto enorme é guardado (JSON válido) em vez de dar 500', async () => {
    const context = Object.fromEntries(Array.from({ length: 200 }, (_, i) => [`k${i}`, 'y'.repeat(300)]));
    expect((await call('POST', '/v1/errors', undefined, { kind: 'erro', exception: 'E', context }, '10.0.0.9')).status).toBe(201);
  });

  it('anônimo que vira conta: o token anônimo deixa de valer e o novo vem com a versão nova', async () => {
    const anon = (await call('POST', '/v1/users', undefined, undefined, '10.0.1.1')).body.token;
    const r = await registrar('bia@x.test', anon, '10.0.1.1');
    expect(r.status).toBe(201);
    expect(lerToken(r.body.token, SECRET)!.versao).toBe(1);
    expect((await call('GET', '/v1/me', anon)).status).toBe(401);
    expect((await call('GET', '/v1/me', r.body.token)).status).toBe(200);
    // conta nova do zero continua na versão 0
    expect(lerToken((await registrar('caio@x.test', undefined, '10.0.1.1')).body.token, SECRET)!.versao).toBe(0);
  });

  it('cadastro: 409 continua, mas com limite por e-mail e por IP (não dá para varrer e-mails)', async () => {
    expect((await registrar('ana@x.test', undefined, '10.0.2.1')).body.error).toBe('email_taken');
    for (let i = 0; i < 4; i++) await registrar('ana@x.test', undefined, `10.0.2.${i + 2}`);
    expect((await registrar('ana@x.test', undefined, '10.0.2.9')).status).toBe(429);
    for (let i = 0; i < 20; i++) await registrar(`varre${i}@x.test`, undefined, '10.0.3.1');
    expect((await registrar('mais-um@x.test', undefined, '10.0.3.1')).status).toBe(429);
  });

  it('conta anônima: limite por IP', async () => {
    for (let i = 0; i < 10; i++) expect((await call('POST', '/v1/users', undefined, undefined, '10.0.4.1')).status).toBe(201);
    expect((await call('POST', '/v1/users', undefined, undefined, '10.0.4.1')).status).toBe(429);
  });

  it('esqueci a senha: falha no envio do e-mail não muda a resposta (202) para quem tem conta', async () => {
    const falhas: unknown[] = [];
    const quebrado: Correio = { configurado: true, enviar: async () => { throw new Error('webhook caiu'); } };
    const app2 = buildServer({ db, appSecret: SECRET, clock: () => agora, correio: quebrado });
    app2.log.error = ((o: unknown) => { falhas.push(o); }) as never;
    const com = await app2.inject({ method: 'POST', url: '/v1/auth/forgot', payload: { email: 'ana@x.test' } });
    const sem = await app2.inject({ method: 'POST', url: '/v1/auth/forgot', payload: { email: 'ninguem@x.test' } });
    expect([com.statusCode, sem.statusCode]).toEqual([202, 202]);
    expect(com.body).toBe(sem.body);
    await new Promise((r) => setTimeout(r, 10));
    expect(falhas).toHaveLength(1);
    await app2.close();
  });

  it('código de senha: tentativas ao mesmo tempo não passam de 5', async () => {
    agora = new Date(NOW.getTime() + 3_600_000);
    await call('POST', '/v1/auth/forgot', undefined, { email: 'caio@x.test' }, '10.0.5.1');
    const codigo = /(\d{6})/.exec(correio.enviados.at(-1)!.texto)![1]!;
    const errado = codigo === '000000' ? '111111' : '000000';
    const rs = await Promise.all(
      Array.from({ length: 8 }, () => call('POST', '/v1/auth/reset', undefined, { email: 'caio@x.test', code: errado, password: 'senha-nova-123' }, '10.0.5.2')),
    );
    expect(rs.filter((r) => r.body.error === 'invalid_code')).toHaveLength(5);
    expect(rs.filter((r) => r.status === 429)).toHaveLength(3);
    expect((await call('POST', '/v1/auth/reset', undefined, { email: 'caio@x.test', code: codigo, password: 'senha-nova-123' }, '10.0.5.3')).status).toBe(429);
  });

  it('extrato grátis: só os últimos 3 meses, dizendo desde quando e o que ficou de fora; Pro vê tudo', async () => {
    agora = NOW;
    const ana = (await call('POST', '/v1/auth/login', undefined, { email: 'ana@x.test', password: 'senha-de-teste-1' })).body.token;
    const corrida = (startedAt: string, amount: number) => ({ startedAt, platform: 'Uber', amount, distanceKm: 5 });
    await call('PUT', '/v1/rides/1b5f3b0e-2a5d-4c1e-9a7b-3f1d2c4e5a6b', ana, corrida('2026-07-10T10:00:00-03:00', 30));
    await call('PUT', '/v1/rides/2b5f3b0e-2a5d-4c1e-9a7b-3f1d2c4e5a6b', ana, corrida('2026-10-01T08:00:00-03:00', 20));
    const url = '/v1/rides?from=2026-01-01T00:00:00-03:00&to=2027-01-01T00:00:00-03:00';
    const gratis = (await call('GET', url, ana)).body;
    expect(gratis.limitedFrom).toBe('2026-10-01T03:00:00.000Z');
    expect(gratis.hidden).toEqual({ count: 1, amount: 30 });
    expect(gratis.rides.map((r: { amount: number }) => r.amount)).toEqual([10, 20]);
    // pedido só dentro dos 3 meses: nada a esconder
    expect((await call('GET', '/v1/rides?from=2026-11-01T00:00:00-03:00&to=2027-01-01T00:00:00-03:00', ana)).body.limitedFrom).toBeNull();
    const { rows } = await db.query<{ id: string }>("select id from users where email = 'ana@x.test'");
    await db.query('update users set pro_until = $2, pro_source = $3 where id = $1', [rows[0]!.id, new Date(NOW.getTime() + 86_400_000), 'cortesia']);
    const pro = (await call('GET', url, ana)).body;
    expect(pro.limitedFrom).toBeNull();
    expect(pro.rides).toHaveLength(3);
  });

  it('relatório de erro: cota de espaço por IP por dia', async () => {
    // "JPEG" de ~590 KB (base64 ~790 KB): 10 MB por dia cabem uns 13
    const print = Buffer.concat([Buffer.from([0xff, 0xd8, 0xff]), Buffer.alloc(590 * 1024)]).toString('base64');
    const respostas: number[] = [];
    for (let i = 0; i < 15; i++) respostas.push((await call('POST', '/v1/errors', undefined, { kind: 'erro', exception: 'E', screenshot: print }, '10.0.6.1')).status);
    expect(respostas.slice(0, 10).every((s) => s === 201)).toBe(true);
    expect(respostas.at(-1)).toBe(429);
    // outro IP continua mandando
    expect((await call('POST', '/v1/errors', undefined, { kind: 'erro', exception: 'E' }, '10.0.6.2')).status).toBe(201);
  });
});

describe('comunidade: conta com e-mail para conferir e denunciar, avaliações e postos', () => {
  let db: Db;
  let app: ReturnType<typeof buildServer>;
  let agora = NOW;
  let postoId = 0;
  const tok: Record<string, string> = {};
  const call = async (method: 'GET' | 'POST', url: string, quem?: string, payload?: unknown) => {
    const res = await app.inject({ method, url, payload: payload as never, headers: quem ? { authorization: `Bearer ${tok[quem]}` } : {} });
    return { status: res.statusCode, body: res.body ? res.json() : null };
  };
  const perto = offsetM(PAULISTA, 30, 0);

  beforeAll(async () => {
    db = await createTestDb();
    app = buildServer({ db, appSecret: SECRET, clock: () => agora });
    postoId = await posto(db, 'Posto Teste');
    for (const q of ['ana', 'bia', 'caio']) tok[q] = (await call('POST', '/v1/auth/register', undefined, { email: `${q}@x.test`, password: 'senha-de-teste-1' })).body.token;
    tok.anon = (await call('POST', '/v1/users')).body.token;
    tok.anon2 = (await call('POST', '/v1/users')).body.token;
  });
  afterAll(async () => {
    await app.close();
    await db.close();
  });

  it('anônimo não confere preço (voto nem reporte igual) e não denuncia; o app mostra a mensagem', async () => {
    const c = await call('POST', '/v1/contributions', 'ana', { kind: 'price', stationId: postoId, fuel: 'GASOLINA', price: 6.19, position: perto });
    const voto = await call('POST', `/v1/contributions/${c.body.contribution.id}/votes`, 'anon', { vote: 1, position: perto });
    expect(voto).toMatchObject({ status: 403, body: { error: 'account_required' } });
    expect(voto.body.message).toContain('conta');
    const igual = await call('POST', '/v1/contributions', 'anon2', { kind: 'price', stationId: postoId, fuel: 'GASOLINA', price: 6.19, position: perto });
    expect(igual).toMatchObject({ status: 403, body: { error: 'account_required' } });
    expect((await call('POST', `/v1/contributions/${c.body.contribution.id}/votes`, 'bia', { vote: 1, position: perto })).status).toBe(200);

    const av = await call('POST', `/v1/stations/${postoId}/reviews`, 'ana', { rating: 2, tags: [], comment: 'ruim', position: perto });
    expect((await call('POST', `/v1/reviews/${av.body.review.id}/reports`, 'anon')).body.error).toBe('account_required');
  });

  it('avaliação escondida pelo administrador continua escondida quando o autor refaz', async () => {
    const av = await call('POST', `/v1/stations/${postoId}/reviews`, 'bia', { rating: 1, tags: [], comment: 'propaganda', position: perto });
    const id = av.body.review.id;
    await call('POST', `/v1/reviews/${id}/reports`, 'caio');
    const { moderarAvaliacao } = await import('../src/services/admin');
    await moderarAvaliacao(db, id, true);
    agora = new Date(NOW.getTime() + 31 * 86_400_000);
    expect((await call('POST', `/v1/stations/${postoId}/reviews`, 'bia', { rating: 5, tags: [], comment: 'outra propaganda', position: perto })).status).toBe(201);
    const { rows } = await db.query('select hidden, hidden_by_admin, (select count(*)::int from review_reports where review_id = $1) as denuncias from reviews where id = $1', [id]);
    expect(rows[0]).toEqual({ hidden: true, hidden_by_admin: true, denuncias: 1 });
    agora = NOW;
  });

  it('fundir postos leva as avaliações (com as denúncias); quem já avaliou o outro fica com a de lá', async () => {
    const de = await posto(db, 'Só OSM', offsetM(PAULISTA, 0, 5000));
    const para = await posto(db, 'Da ANP', offsetM(PAULISTA, 0, 5000), '99999999000199');
    const { rows: u } = await db.query<{ id: string; email: string }>("select id, email from users where email in ('ana@x.test', 'bia@x.test', 'caio@x.test')");
    const id = (e: string) => u.find((x) => x.email === e)!.id;
    const ins = async (station: number, user: string, nota: number) =>
      (await db.query<{ id: number }>('insert into reviews (station_id, user_id, rating, created_at, updated_at) values ($1, $2, $3, $4, $4) returning id', [station, user, nota, NOW])).rows[0]!.id;
    const daAna = await ins(de, id('ana@x.test'), 4);
    await db.query('insert into review_reports (review_id, user_id, created_at) values ($1, $2, $3)', [daAna, id('caio@x.test'), NOW]);
    await ins(de, id('bia@x.test'), 1);
    await ins(para, id('bia@x.test'), 5);
    await fundirPostos(db, de, para);
    const { rows } = await db.query<{ user_id: string; rating: number }>('select user_id, rating from reviews where station_id = $1 order by rating', [para]);
    expect(rows.map((r) => r.rating)).toEqual([4, 5]);
    expect((await db.query('select 1 from review_reports where review_id = $1', [daAna])).rows).toHaveLength(1);
  });

  it('busca por perto com mais de 2000 postos na caixa: o mais perto não fica de fora', async () => {
    const centro = { lat: -10.5, lng: -40.5 };
    // 2100 postos no canto da caixa (fora do raio de 1 km, dentro da caixa) inseridos antes
    const canto = offsetM(offsetM(centro, 950, 0), 0, 950);
    await db.query(
      `insert into stations (name, lat, lng, location_source, source)
       select 'Canto ' || g, $1 + g * 1e-9, $2, 'osm', 'osm' from generate_series(1, 2100) g`,
      [canto.lat, canto.lng],
    );
    await posto(db, 'O mais perto', offsetM(centro, 20, 0));
    const r = await call('GET', `/v1/stations/nearby?lat=${centro.lat}&lng=${centro.lng}&radius=1000`);
    expect(r.body.stations.map((s: { name: string }) => s.name)).toEqual(['O mais perto']);
  });

  it('lugar pelo endereço: erro do Nominatim não marca o posto como procurado', async () => {
    const { rows } = await db.query<{ id: number }>(
      `insert into stations (cnpj, name, address, uf, municipality, source) values ('88888888000188', 'POSTO X', 'R AUGUSTA, 1200', 'SP', 'SAO PAULO', 'anp') returning id`,
    );
    await db.query("insert into price_observations (station_id, fuel, price_milli, source, observed_at) values ($1, 'GASOLINA', 6290, 'anp', $2)", [rows[0]!.id, NOW]);
    const caiu: Geocodificador = { procurar: async () => { throw new Error('Nominatim HTTP 429'); } };
    const r = await geocodificarPostos(db, caiu, { now: NOW, municipios: [{ uf: 'SP', nome: 'SAO PAULO', lat: -23.55, lng: -46.63 }] });
    expect(r.erros).toBe(1);
    expect((await db.query('select geocode_tried_at from stations where id = $1', [rows[0]!.id])).rows[0].geocode_tried_at).toBeNull();
  });

  it('tarefa de hora: expira pendências e apaga erros com mais de 90 dias', async () => {
    await db.query("insert into error_reports (received_at, fingerprint, kind, exception) values ($1, 'x', 'erro', 'E')", [new Date(NOW.getTime() - 91 * 86_400_000)]);
    const r = await tarefaDeHora(db, new Date(NOW.getTime() + 49 * 3_600_000));
    expect(r.errosApagados).toBe(1);
    expect(r.expiradas).toBeGreaterThanOrEqual(1);
  });
});

describe('painel: proxy, IP bloqueado, cookie, arquivos, e-mail em produção e excluir conta', () => {
  let db: Db;
  const servidores: ReturnType<typeof buildServer>[] = [];
  const novo = (o: Partial<Parameters<typeof buildServer>[0]> = {}) => {
    const s = buildServer({ db, appSecret: SECRET, clock: () => NOW, admin: { caminho: CAMINHO, ips: [], cookieSeguro: false }, ...o });
    servidores.push(s);
    return s;
  };

  beforeAll(async () => {
    db = await createTestDb();
  });
  afterAll(async () => {
    for (const s of servidores) await s.close();
    await db.close();
  });

  it('atrás de proxy: X-Forwarded-For só vale vindo do proxy; não fura o ADMIN_IPS', async () => {
    const app = novo({ trustProxy: ['127.0.0.1'], admin: { caminho: CAMINHO, ips: ['1.2.3.4'], cookieSeguro: false } });
    const pedir = (remoteAddress: string, xff: string) => app.inject({ method: 'GET', url: `${CAMINHO}/`, remoteAddress, headers: { 'x-forwarded-for': xff } });
    expect((await pedir('10.0.0.5', '1.2.3.4')).statusCode).toBe(404); // cliente direto inventando o IP
    expect((await pedir('127.0.0.1', '1.2.3.4')).statusCode).toBe(200); // o proxy diz o IP real
    expect((await pedir('127.0.0.1', '1.2.3.4, 5.6.7.8')).statusCode).toBe(404); // o da esquerda é do cliente
  });

  it('IP bloqueado recebe exatamente a mesma resposta de uma rota que não existe', async () => {
    const fechado = novo({ admin: { caminho: CAMINHO, ips: ['10.9.9.9'], cookieSeguro: false } });
    const semPainel = novo({ admin: undefined });
    for (const url of [`${CAMINHO}/`, `${CAMINHO}/api/eu`]) {
      const a = await fechado.inject({ method: 'GET', url });
      const b = await semPainel.inject({ method: 'GET', url });
      expect(a.statusCode).toBe(404);
      expect(a.body).toBe(b.body);
      expect(Object.keys(a.headers).sort()).toEqual(Object.keys(b.headers).sort());
      expect(a.headers['content-type']).toBe(b.headers['content-type']);
    }
  });

  it('cookie malformado e nome de arquivo herdado não dão 500', async () => {
    const app = novo();
    expect((await app.inject({ method: 'GET', url: `${CAMINHO}/api/eu`, headers: { cookie: 'cc_admin=%E0%A4%A' } })).statusCode).toBe(401);
    for (const f of ['constructor', 'toString', '__proto__']) expect((await app.inject({ method: 'GET', url: `${CAMINHO}/${f}` })).statusCode).toBe(404);
  });

  it('"mandar código" em produção sem e-mail configurado responde 503 (o código não vai para o log)', async () => {
    const logado: string[] = [];
    const app = novo({ producao: true, correio: new CorreioNoLog((m) => logado.push(m)) });
    const u = (await app.inject({ method: 'POST', url: '/v1/auth/register', payload: { email: 'dani@x.test', password: 'senha-de-teste-1' } })).json();
    const { senha } = await criarAdmin(db, 'dono@x.test', 'Dono', NOW);
    await db.query("update admins set must_change_password = false, totp_secret = $1 where email = 'dono@x.test'", [SEGREDO_2FA]);
    const login = await app.inject({ method: 'POST', url: `${CAMINHO}/api/login`, headers: { 'x-painel': '1' }, payload: { email: 'dono@x.test', senha, codigo: codigoEm(SEGREDO_2FA, NOW) } });
    expect(login.statusCode).toBe(200);
    const cookie = String(login.headers['set-cookie']).split(';')[0]!;
    const painel = (url: string, payload?: object) => app.inject({ method: 'POST', url: `${CAMINHO}/api${url}`, headers: { cookie, 'x-painel': '1' }, payload });
    const r = await painel(`/contas/${u.user.id}/redefinir`);
    expect(r.statusCode).toBe(503);
    expect(logado).toHaveLength(0);

    // excluir conta apaga erros (prints), assinaturas e o lugar de onde informou
    const id = u.user.id;
    await db.query("insert into error_reports (user_id, received_at, fingerprint, kind, exception) values ($1, $2, 'x', 'erro', 'E')", [id, NOW]);
    await db.query("insert into subscriptions (purchase_token, user_id, product_id, state, verified_at, created_at) values ('tok-dani-0001', $1, 'corrida_certa_pro', 'SUBSCRIPTION_STATE_ACTIVE', $2, $2)", [id, NOW]);
    const st = await posto(db, 'P');
    await db.query(
      "insert into contributions (kind, station_id, user_id, reporter_lat, reporter_lng, score, required_score, created_at, expires_at) values ('station_closed', $1, $2, -23.5, -46.6, 1, 3, $3, $3)",
      [st, id, NOW],
    );
    expect((await painel(`/contas/${id}/excluir`, { confirmacao: 'dani@x.test' })).statusCode).toBe(200);
    const conta = async (sql: string) => (await db.query(sql, [id])).rows;
    expect(await conta('select 1 from error_reports where user_id = $1')).toHaveLength(0);
    expect(await conta('select 1 from subscriptions where user_id = $1')).toHaveLength(0);
    expect(await conta('select reporter_lat, reporter_lng from contributions where user_id = $1')).toEqual([{ reporter_lat: null, reporter_lng: null }]);
  });
});
