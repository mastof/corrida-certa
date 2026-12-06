import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { buildServer } from '../src/api/server';
import type { Db } from '../src/db';
import { diasParaAvaliarDeNovo, itensValidos, limparComentario, tipoDaImagem, validarNome } from '../src/domain/avaliacoes';
import { offsetM } from '../src/domain/geo';
import { runWeekly } from '../src/jobs/weekly';
import { NOW, PAULISTA, createTestDb, fakePlacesClient, fixture, hoursLater } from './helpers';

const SECRET = 'segredo-de-teste-com-mais-de-32-caracteres';
const JPEG = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01, 0xff, 0xd9]);

describe('regras de avaliação e perfil', () => {
  it('nome: limpa, valida tamanho e barra link', () => {
    expect(validarNome('  Ana   Lima ')).toEqual({ ok: true, nome: 'Ana Lima' });
    expect(validarNome('')).toEqual({ ok: true, nome: null });
    expect(validarNome('A')).toEqual({ ok: false, motivo: 'curto' });
    expect(validarNome('x'.repeat(41))).toEqual({ ok: false, motivo: 'longo' });
    expect(validarNome('Ana www.posto.com')).toEqual({ ok: false, motivo: 'link' });
    expect(validarNome('@ana')).toEqual({ ok: false, motivo: 'link' });
  });

  it('itens, comentário e tipo da foto', () => {
    expect(itensValidos(['pix', 'pix', 'inventado', 'banheiro'])).toEqual(['pix', 'banheiro']);
    expect(limparComentario('  bom   posto \u0007 ')).toBe('bom posto');
    expect(limparComentario('   ')).toBeNull();
    expect(tipoDaImagem(JPEG)).toBe('image/jpeg');
    expect(tipoDaImagem(new TextEncoder().encode('<svg>oi</svg>'))).toBeNull();
  });

  it('intervalo de 30 dias para avaliar de novo', () => {
    expect(diasParaAvaliarDeNovo(NOW, hoursLater(24))).toBe(29);
    expect(diasParaAvaliarDeNovo(NOW, hoursLater(24 * 30))).toBe(0);
  });
});

describe('API: perfil, foto e avaliações', () => {
  let db: Db;
  let now = NOW;
  let app: ReturnType<typeof buildServer>;
  let postoId: number;
  const tokens: Record<string, string> = {};
  const ids: Record<string, string> = {};
  const perto = (m = 30) => offsetM(PAULISTA, m, 0);

  const call = async (method: 'GET' | 'POST' | 'PATCH' | 'PUT' | 'DELETE', url: string, who?: string, payload?: unknown, tipo?: string) => {
    const headers: Record<string, string> = who ? { authorization: `Bearer ${tokens[who]}` } : {};
    if (tipo) headers['content-type'] = tipo;
    const res = await app.inject({ method, url, payload: payload as never, headers });
    return { status: res.statusCode, body: res.headers['content-type']?.toString().startsWith('application/json') ? res.json() : res.rawPayload, headers: res.headers };
  };

  beforeAll(async () => {
    db = await createTestDb();
    await db.query('insert into areas (name, lat, lng, radius_m) values ($1, $2, $3, $4)', ['Paulista', PAULISTA.lat, PAULISTA.lng, 2000]);
    await runWeekly(db, { now: NOW, registrySource: fixture('anp-cadastro.csv'), priceSources: [fixture('anp-precos.csv')], places: fakePlacesClient(), googleMaxRequests: 10 });
    app = buildServer({ db, appSecret: SECRET, clock: () => now });
    for (const who of ['ana', 'bia', 'caio', 'davi', 'edu']) {
      // conferir e denunciar pedem conta com e-mail
      const r = await call('POST', '/v1/auth/register', undefined, { email: `${who}@exemplo.test`, password: 'senha-de-teste-1' });
      tokens[who] = r.body.token;
      ids[who] = r.body.user.id;
    }
    postoId = (await db.query<{ id: number }>("select id from stations where cnpj = '11111111000111'")).rows[0]!.id;
  });
  afterAll(async () => {
    await app.close();
    await db.close();
  });

  it('nome: define, recusa inválido e remove', async () => {
    expect((await call('PATCH', '/v1/me', 'ana', { name: '  Ana Lima ' })).body.user.name).toBe('Ana Lima');
    const curto = await call('PATCH', '/v1/me', 'ana', { name: 'A' });
    expect(curto.status).toBe(422);
    expect(curto.body.error).toBe('name_curto');
    expect((await call('PATCH', '/v1/me', 'bia', { name: 'www.meuposto.com' })).body.error).toBe('name_link');
    await call('PATCH', '/v1/me', 'bia', { name: 'Bia' });
    expect((await call('PATCH', '/v1/me', 'bia', { name: null })).body.user.name).toBeNull();
  });

  it('foto: envia, serve, recusa o que não é imagem e remove', async () => {
    const r = await call('PUT', '/v1/me/photo', 'ana', Buffer.from(JPEG), 'image/jpeg');
    expect(r.status).toBe(200);
    const url: string = r.body.user.photoUrl;
    expect(url).toMatch(new RegExp(`^/v1/users/${ids.ana}/photo\\?v=\\d+$`));
    const foto = await call('GET', url);
    expect(foto.status).toBe(200);
    expect(foto.headers['content-type']).toBe('image/jpeg');
    expect(new Uint8Array(foto.body as Buffer)).toEqual(JPEG);

    expect((await call('PUT', '/v1/me/photo', 'bia', Buffer.from('<svg/>'), 'image/png')).status).toBe(415);
    expect((await call('PUT', '/v1/me/photo', 'bia', Buffer.alloc(400_000), 'image/jpeg')).status).toBe(413);

    await call('PUT', '/v1/me/photo', 'bia', Buffer.from(JPEG), 'image/jpeg');
    expect((await call('DELETE', '/v1/me/photo', 'bia')).body.user.photoUrl).toBeNull();
    expect((await call('GET', `/v1/users/${ids.bia}/photo`)).status).toBe(404);
  });

  it('avaliação: só no posto, limpa itens e comentário, aparece no detalhe com nome e foto', async () => {
    const longe = await call('POST', `/v1/stations/${postoId}/reviews`, 'ana', { rating: 5, tags: ['pix'], position: offsetM(PAULISTA, 2000, 0) });
    expect(longe.status).toBe(403);
    expect(longe.body).toMatchObject({ error: 'too_far' });

    const r = await call('POST', `/v1/stations/${postoId}/reviews`, 'ana', {
      rating: 5,
      tags: ['pix', 'calibrador', 'pix', 'nao-existe'],
      comment: '  Calibrador   funcionando e frentista rápido. ',
      position: perto(),
    });
    expect(r.status).toBe(201);
    expect(r.body.review).toMatchObject({
      rating: 5,
      tags: [{ tag: 'pix', label: 'Aceita Pix' }, { tag: 'calibrador', label: 'Calibrador funciona' }],
      comment: 'Calibrador funcionando e frentista rápido.',
      author: { name: 'Ana Lima', level: 'novato', photoUrl: expect.stringContaining('/photo') },
    });

    await call('POST', `/v1/stations/${postoId}/reviews`, 'caio', { rating: 3, tags: ['pix'], comment: 'Banheiro fechado à noite.', position: perto(60) });
    await call('POST', `/v1/stations/${postoId}/reviews`, 'davi', { rating: 4, tags: [], position: perto(90) });

    const d = await call('GET', `/v1/stations/${postoId}`);
    expect(d.body.rating).toMatchObject({
      average: 4,
      count: 3,
      tags: [{ tag: 'pix', count: 2 }, { tag: 'calibrador', count: 1 }],
    });
    // os recentes priorizam quem escreveu comentário
    expect(d.body.rating.recent.map((x: { comment: string | null }) => x.comment)).toEqual(['Banheiro fechado à noite.', 'Calibrador funcionando e frentista rápido.']);
    expect((await call('GET', `/v1/stations/${postoId}/reviews`)).body.reviews).toHaveLength(3);
  });

  it('não deixa reavaliar antes de 30 dias, deixa depois', async () => {
    const cedo = await call('POST', `/v1/stations/${postoId}/reviews`, 'ana', { rating: 2, tags: [], position: perto() });
    expect(cedo.status).toBe(409);
    expect(cedo.body).toMatchObject({ error: 'recently_reviewed', daysLeft: 30 });
    now = hoursLater(24 * 31);
    const depois = await call('POST', `/v1/stations/${postoId}/reviews`, 'ana', { rating: 2, tags: [], comment: '', position: perto() });
    expect(depois.status).toBe(201);
    expect(depois.body.review).toMatchObject({ rating: 2, comment: null });
    now = NOW;
  });

  it('denúncia: não vale a própria; com 3 pessoas o comentário some', async () => {
    const alvo = (await call('GET', `/v1/stations/${postoId}/reviews`)).body.reviews.find((x: { comment: string | null }) => x.comment?.startsWith('Banheiro'));
    expect((await call('POST', `/v1/reviews/${alvo.id}/reports`, 'caio')).status).toBe(403);
    expect((await call('POST', `/v1/reviews/${alvo.id}/reports`, 'ana')).body).toEqual({ hidden: false });
    expect((await call('POST', `/v1/reviews/${alvo.id}/reports`, 'ana')).status).toBe(409);
    await call('POST', `/v1/reviews/${alvo.id}/reports`, 'bia');
    expect((await call('POST', `/v1/reviews/${alvo.id}/reports`, 'edu')).body).toEqual({ hidden: true });
    const d = await call('GET', `/v1/stations/${postoId}`);
    expect(d.body.rating.count).toBe(2);
  });

  it('perfil público traz nome e foto', async () => {
    const me = await call('GET', '/v1/me', 'ana');
    expect(me.body.user).toMatchObject({ name: 'Ana Lima', photoUrl: expect.any(String), level: 'novato' });
  });
});
