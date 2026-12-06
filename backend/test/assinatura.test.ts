import { generateKeyPairSync } from 'node:crypto';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { buildServer } from '../src/api/server';
import type { Db } from '../src/db';
import { descontoAnual, liquido, liquidoPorMes, TAXA_LOJA } from '../src/domain/planos';
import { contaOfuscada, criarVerificadorPlay, receitaLiquidaMensal, reverificarAssinaturas, type AssinaturaPlay, type VerificadorPlay } from '../src/services/assinatura';
import { darProCortesia } from '../src/services/admin';
import { AppError } from '../src/services/errors';
import { NOW, createTestDb } from './helpers';

const SECRET = 'segredo-de-teste-com-mais-de-32-caracteres';
const dias = (n: number) => new Date(NOW.getTime() + n * 86_400_000);

describe('preço e taxa da loja', () => {
  it('a Play fica com 15% e o líquido sai daí', () => {
    expect(TAXA_LOJA.play).toBe(0.15);
    expect(liquido(9.9)).toBe(8.42);
    expect(liquido(79.9)).toBe(67.92);
    expect(liquidoPorMes('mensal')).toBe(8.42);
    expect(liquidoPorMes('anual')).toBe(5.66);
    expect(liquido(9.9, TAXA_LOJA.appleSemPrograma)).toBe(6.93);
    expect(descontoAnual()).toBe(33);
  });
});

describe('assinatura pela Google Play', () => {
  let db: Db;
  let app: ReturnType<typeof buildServer>;
  let ana = '';
  let bia = '';
  const compras = new Map<string, AssinaturaPlay>();
  const reconhecidas: string[] = [];
  const play: VerificadorPlay = {
    async verificar(token) {
      const c = compras.get(token);
      if (!c) throw new Error('não existe');
      return c;
    },
    async reconhecer(_p, token) { reconhecidas.push(token); },
  };
  const compra = (o: Partial<AssinaturaPlay>): AssinaturaPlay => ({
    estado: 'SUBSCRIPTION_STATE_ACTIVE', productId: 'corrida_certa_pro', basePlan: 'mensal', offerId: null,
    expiraEm: dias(30), renovaSozinha: true, reconhecida: false, teste: false, ...o,
  });
  const comprar = (token: string, quem: string) =>
    app.inject({ method: 'POST', url: '/v1/billing/play', headers: { authorization: `Bearer ${quem}` }, payload: { productId: 'corrida_certa_pro', purchaseToken: token } });
  const me = async (quem: string) => (await app.inject({ method: 'GET', url: '/v1/me', headers: { authorization: `Bearer ${quem}` } })).json().pro;

  beforeAll(async () => {
    db = await createTestDb();
    app = buildServer({ db, appSecret: SECRET, clock: () => NOW, play });
    ana = (await app.inject({ method: 'POST', url: '/v1/auth/register', payload: { email: 'ana@x.test', password: 'senha-da-ana' } })).json().token;
    bia = (await app.inject({ method: 'POST', url: '/v1/auth/register', payload: { email: 'bia@x.test', password: 'senha-da-bia' } })).json().token;
  });
  afterAll(async () => { await app.close(); await db.close(); });

  it('sem conta de serviço da Google, assinar responde indisponível', async () => {
    const sem = buildServer({ db, appSecret: SECRET, clock: () => NOW });
    const r = await sem.inject({ method: 'POST', url: '/v1/billing/play', headers: { authorization: `Bearer ${ana}` }, payload: { productId: 'corrida_certa_pro', purchaseToken: 'token-qualquer-1' } });
    expect(r.statusCode).toBe(503);
    expect((await sem.inject({ method: 'GET', url: '/v1/plans' })).json().billingAvailable).toBe(false);
    await sem.close();
  });

  it('teste de 7 dias libera o Pro, reconhece a compra e marca "em teste"', async () => {
    compras.set('token-ana-0001', compra({ offerId: 'teste-7-dias', expiraEm: dias(7) }));
    const r = await comprar('token-ana-0001', ana);
    expect(r.statusCode).toBe(200);
    expect(r.json().pro).toMatchObject({ active: true, source: 'play', plan: 'mensal', trial: true });
    expect(reconhecidas).toEqual(['token-ana-0001']);
    expect((await me(ana)).active).toBe(true);
  });

  it('a mesma assinatura não libera outra conta', async () => {
    const r = await comprar('token-ana-0001', bia);
    expect(r.statusCode).toBe(409);
    expect((await me(bia)).active).toBe(false);
  });

  it('renovou e virou pagante: conta na receita líquida (sem os 15%)', async () => {
    compras.set('token-ana-0001', compra({ offerId: null, expiraEm: dias(37), reconhecida: true }));
    await comprar('token-ana-0001', ana);
    compras.set('token-bia-0001', compra({ basePlan: 'anual', expiraEm: dias(365) }));
    await comprar('token-bia-0001', bia);
    expect(await receitaLiquidaMensal(db, NOW)).toEqual({ liquidoPorMes: 14.08, pagantes: 2, emTeste: 0 });
  });

  it('expirou: o Pro da Play sai', async () => {
    compras.set('token-bia-0001', compra({ basePlan: 'anual', estado: 'SUBSCRIPTION_STATE_EXPIRED', expiraEm: dias(-1), reconhecida: true }));
    await comprar('token-bia-0001', bia);
    expect((await me(bia)).active).toBe(false);
  });

  it('planos públicos com preço de tabela e desconto do anual', async () => {
    const p = (await app.inject({ method: 'GET', url: '/v1/plans' })).json();
    expect(p).toMatchObject({ productId: 'corrida_certa_pro', trialDays: 7, annualDiscountPercent: 33, billingAvailable: true });
    expect(p.plans).toEqual([{ id: 'mensal', price: 9.9, months: 1 }, { id: 'anual', price: 79.9, months: 12 }]);
  });
});

describe('assinatura: corrida, conta ofuscada, cortesia e reverificação', () => {
  let db: Db;
  let app: ReturnType<typeof buildServer>;
  const t: Record<string, string> = {};
  const ids: Record<string, string> = {};
  const compras = new Map<string, AssinaturaPlay>();
  let falharReconhecer = false;
  let lento = 0;
  const reconhecidas: string[] = [];
  const play: VerificadorPlay = {
    async verificar(token) {
      if (lento) await new Promise((r) => setTimeout(r, lento));
      const c = compras.get(token);
      if (!c) throw new AppError(422, 'invalid_purchase', 'A Google não reconheceu essa compra');
      return c;
    },
    async reconhecer(_p, token) {
      if (falharReconhecer) throw new Error('Play acknowledge HTTP 500');
      reconhecidas.push(token);
    },
  };
  const compra = (o: Partial<AssinaturaPlay>): AssinaturaPlay => ({
    estado: 'SUBSCRIPTION_STATE_ACTIVE', productId: 'corrida_certa_pro', basePlan: 'mensal', offerId: null,
    expiraEm: dias(30), renovaSozinha: true, reconhecida: false, teste: false, ...o,
  });
  const comprar = (token: string, quem: string) =>
    app.inject({ method: 'POST', url: '/v1/billing/play', headers: { authorization: `Bearer ${t[quem]}` }, payload: { productId: 'corrida_certa_pro', purchaseToken: token } });
  const me = async (quem: string) => (await app.inject({ method: 'GET', url: '/v1/me', headers: { authorization: `Bearer ${t[quem]}` } })).json().pro;

  beforeAll(async () => {
    db = await createTestDb();
    app = buildServer({ db, appSecret: SECRET, clock: () => NOW, play });
    for (const quem of ['ana', 'bia', 'caio', 'davi']) {
      const r = (await app.inject({ method: 'POST', url: '/v1/auth/register', payload: { email: `${quem}@x.test`, password: 'senha-de-teste-1' } })).json();
      t[quem] = r.token;
      ids[quem] = r.user.id;
    }
  });
  afterAll(async () => { await app.close(); await db.close(); });

  it('dois pedidos ao mesmo tempo com o mesmo token: só uma conta ganha o Pro', async () => {
    compras.set('token-corrida-01', compra({}));
    lento = 50;
    const [a, b] = await Promise.all([comprar('token-corrida-01', 'ana'), comprar('token-corrida-01', 'bia')]);
    lento = 0;
    expect([a.statusCode, b.statusCode].sort()).toEqual([200, 409]);
    const ativos = [(await me('ana')).active, (await me('bia')).active];
    expect(ativos.filter(Boolean)).toHaveLength(1);
  });

  it('compra com o id ofuscado de outra conta é recusada; com o da própria (ou sem), vale', async () => {
    compras.set('token-ofuscado-1', compra({ contaOfuscada: contaOfuscada(ids.davi!) }));
    expect((await comprar('token-ofuscado-1', 'caio')).statusCode).toBe(409);
    expect((await me('caio')).active).toBe(false);
    expect(contaOfuscada(ids.davi!)).toMatch(/^[0-9a-f]{64}$/);
    const r = await comprar('token-ofuscado-1', 'davi');
    expect(r.statusCode).toBe(200);
    expect(r.json().pro.active).toBe(true);
  });

  it('teste grátis: segue a fase da oferta da Google e sai do "em teste" quando vira pago', async () => {
    compras.set('token-teste-0001', compra({ offerId: 'teste-7-dias', periodoGratis: true, expiraEm: dias(7) }));
    expect((await comprar('token-teste-0001', 'caio')).json().pro.trial).toBe(true);
    // converteu: a oferta continua "teste-7-dias", mas a fase agora é o preço cheio
    compras.set('token-teste-0001', compra({ offerId: 'teste-7-dias', periodoGratis: false, expiraEm: dias(37), reconhecida: true }));
    expect((await comprar('token-teste-0001', 'caio')).json().pro.trial).toBe(false);
    // sem a fase: a oferta de teste só conta como teste nos primeiros dias desde o início
    compras.set('token-teste-0001', compra({ offerId: 'teste-7-dias', periodoGratis: null, inicio: dias(-30), expiraEm: dias(7), reconhecida: true }));
    expect((await comprar('token-teste-0001', 'caio')).json().pro.trial).toBe(false);
  });

  it('reconhecer falhou: o Pro sai do mesmo jeito e a reverificação diária reconhece depois', async () => {
    compras.set('token-ack-00001', compra({ expiraEm: dias(30) }));
    falharReconhecer = true;
    const r = await comprar('token-ack-00001', 'bia');
    falharReconhecer = false;
    expect(r.statusCode).toBe(200);
    expect(r.json().pro.active).toBe(true);
    expect((await db.query('select acknowledged from subscriptions where purchase_token = $1', ['token-ack-00001'])).rows[0].acknowledged).toBe(false);
    const s = await reverificarAssinaturas(db, play, NOW, () => {});
    expect(s.reconhecidas).toBeGreaterThanOrEqual(1);
    expect(reconhecidas).toContain('token-ack-00001');
  });

  it('cortesia e Play ficam separadas: sincronizar não apaga a cortesia, tirar a cortesia não tira a Play', async () => {
    // bia: Play até +30 dias; cortesia de 60 dias soma a partir do fim do Pro atual
    await darProCortesia(db, ids.bia!, 60, NOW);
    expect(await me('bia')).toMatchObject({ active: true, source: 'cortesia' });
    const ate = (await me('bia')).until;
    await comprar('token-ack-00001', 'bia');
    expect((await me('bia')).until).toBe(ate);
    await darProCortesia(db, ids.bia!, 0, NOW);
    expect(await me('bia')).toMatchObject({ active: true, source: 'play', until: dias(30).toISOString() });
  });

  it('reembolso/revogação vistos na reverificação tiram o Pro da Play', async () => {
    compras.set('token-ofuscado-1', compra({ estado: 'SUBSCRIPTION_STATE_EXPIRED', expiraEm: dias(-1), reconhecida: true }));
    compras.delete('token-teste-0001'); // a Google não conhece mais
    const s = await reverificarAssinaturas(db, play, NOW, () => {});
    expect(s.sairam).toBeGreaterThanOrEqual(2);
    expect((await me('davi')).active).toBe(false);
    expect((await me('caio')).active).toBe(false);
  });

  it('a conta de serviço pode vir como JSON no .env (não só caminho de arquivo)', async () => {
    const { privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048, privateKeyEncoding: { type: 'pkcs8', format: 'pem' }, publicKeyEncoding: { type: 'spki', format: 'pem' } });
    const json = JSON.stringify({ client_email: 'play@projeto.iam.gserviceaccount.com', private_key: privateKey });
    const f = (async (url: string) => {
      if (url.includes('oauth2')) return Response.json({ access_token: 'acesso', expires_in: 3600 });
      return Response.json({
        subscriptionState: 'SUBSCRIPTION_STATE_ACTIVE', startTime: '2026-11-01T10:00:00Z',
        externalAccountIdentifiers: { obfuscatedExternalAccountId: 'abc' },
        lineItems: [{ productId: 'corrida_certa_pro', expiryTime: '2026-12-31T10:00:00Z', offerDetails: { basePlanId: 'mensal', offerId: 'teste-7-dias' }, offerPhase: { basePrice: {} } }],
      });
    }) as unknown as typeof fetch;
    const v = criarVerificadorPlay(json, 'app.corridacerta', f);
    expect(await v.verificar('qualquer')).toMatchObject({ estado: 'SUBSCRIPTION_STATE_ACTIVE', periodoGratis: false, contaOfuscada: 'abc', basePlan: 'mensal' });
  });
});
