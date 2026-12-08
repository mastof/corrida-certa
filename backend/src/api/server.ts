import Fastify, { type FastifyRequest } from 'fastify';
import { z, ZodError } from 'zod';
import type { Db } from '../db';
import { FUELS, type Fuel } from '../domain/fuel';
import type { ResolvedPrice } from '../domain/prices';
import { createContribution, pendingNearby, voteOnContribution, type Contribution, type ContributionInput } from '../services/contributions';
import { AppError } from '../services/errors';
import { findNearby, stationDetails, type PendingPriceReport, type Station } from '../services/stations';
import { createUser, definirFoto, definirNome, getActiveUser, lerFoto, publicProfile, removerFoto } from '../services/users';
import { avaliarPosto, denunciarAvaliacao, listarAvaliacoes, resumoDoPosto } from '../services/avaliacoes';
import { REGRAS_AVALIACAO, REGRAS_PERFIL } from '../domain/avaliacoes';
import { lerToken, signToken } from './auth';
import { CorreioNoLog, type Correio } from '../services/correio';
import { CotaDeBytes, Limitador, minutosDeEspera } from '../services/limite';
import { pedirCodigo, redefinirSenha, versaoDaSessao } from '../services/recuperar';
import { situacaoDeInatividade } from '../services/inatividade';
import { emailDe, entrar, lerVeiculo, registrar, salvarVeiculo } from '../services/conta';
import { apagarCorrida, listarCorridas, ORIGENS, salvarCorrida } from '../services/corridas';
import { guardarRelatorio } from '../services/erros';
import { registrarCompraPlay, situacaoPro, temPro, type VerificadorPlay } from '../services/assinatura';
import { DIAS_TESTE, OFERTA_TESTE, PLANOS, PRODUTO_PRO, descontoAnual } from '../domain/planos';
import type { ProxyConfiavel } from '../config';
import { registrarPainel } from './admin';
import { excluirConta } from '../services/admin';
import { registrarPaginasLegais, type DadosLegais } from '../legal/legal';

export interface ServerDeps {
  db: Db;
  appSecret: string;
  clock?: () => Date;
  logger?: boolean;
  /** Envio do código de recuperação; sem isso, o código vai para o log (só desenvolvimento). */
  correio?: Correio;
  /** Em produção, sem correio configurado, a recuperação responde "indisponível". */
  producao?: boolean;
  /** Painel de administração no caminho secreto (sem isso, desligado). */
  admin?: { caminho: string; ips: string[]; cookieSeguro: boolean; semDoisFatores?: boolean };
  /** Confere as compras na Google Play; sem isso, assinar responde "indisponível". */
  play?: VerificadorPlay;
  /** Atrás de proxy (Caddy, nginx): só aceita o X-Forwarded-For destes endereços (ou deste número de saltos). */
  trustProxy?: ProxyConfiavel;
  /** Quem responde pelos dados, nas páginas /termos, /privacidade e /conta/apagar. */
  legal?: DadosLegais;
}

/** Maior id que cabe numa coluna integer do Postgres (acima disso o banco dá erro). */
const INT4 = 2_147_483_647;
const idInt = z.number().int().positive().max(INT4);

/**
 * Texto que o Postgres não aceita: NUL (\u0000) em text/jsonb e meio emoji
 * (surrogate sozinho) em jsonb. Sai antes de chegar ao banco (senão vira 500).
 */
// eslint-disable-next-line no-control-regex
const RUINS = /\u0000|[\ud800-\udbff](?![\udc00-\udfff])|(?<![\ud800-\udbff])[\udc00-\udfff]/g;
function limparTextos(v: unknown, fundo = 0): unknown {
  if (typeof v === 'string') return v.replace(RUINS, (c) => (c === '\u0000' ? '' : '�'));
  if (fundo > 20 || v === null || typeof v !== 'object' || Buffer.isBuffer(v)) return v;
  if (Array.isArray(v)) return v.map((x) => limparTextos(x, fundo + 1));
  const out: Record<string, unknown> = {};
  for (const [k, x] of Object.entries(v)) out[limparTextos(k) as string] = limparTextos(x, fundo + 1);
  return out;
}

const lat = z.coerce.number().min(-90).max(90);
const lng = z.coerce.number().min(-180).max(180);
const position = z.object({ lat, lng });
const fuel = z.enum(FUELS);
/** Preço em reais, ex.: 6.29 */
const priceReais = z.number().positive().max(50);

const nearbyQuery = z.object({
  lat,
  lng,
  radius: z.coerce.number().int().min(100).max(20_000).default(3000),
  fuel: fuel.optional(),
  sort: z.enum(['distance', 'price']).default('distance'),
  limit: z.coerce.number().int().min(1).max(200).default(120),
});

const contributionBody = z.discriminatedUnion('kind', [
  z.object({ kind: z.literal('price'), stationId: idInt, fuel, price: priceReais, position }),
  z.object({ kind: z.literal('station_location'), stationId: idInt, location: position, position }),
  z.object({ kind: z.literal('station_closed'), stationId: idInt, position }),
  z.object({ kind: z.literal('new_station'), name: z.string().trim().min(2).max(120), brand: z.string().trim().max(60).optional(), position }),
]);

const voteBody = z.object({ vote: z.union([z.literal(1), z.literal(-1)]), position });
const idParam = z.object({ id: z.coerce.number().int().positive().max(INT4) });
const contaBody = z.object({ email: z.string().max(300), password: z.string().max(400) });
const corridaBody = z.object({
  startedAt: z.string().datetime({ offset: true }),
  platform: z.string().trim().min(1).max(40),
  amount: z.number().min(0).max(5000),
  distanceKm: z.number().min(0).max(2000),
  pickupKm: z.number().min(0).max(500).default(0),
  minutes: z.number().int().min(0).max(24 * 60).nullable().default(null),
  origin: z.enum(ORIGENS).default('manual'),
});
const uuidParam = z.object({ id: z.string().uuid() });
const reviewBody = z.object({
  rating: z.number().int().min(1).max(5),
  tags: z.array(z.string().max(40)).max(10).default([]),
  comment: z.string().max(REGRAS_AVALIACAO.comentarioMaximo * 2).nullish(),
  position,
});

const toReais = (milli: number) => Math.round(milli) / 1000;

function pricesDto(prices: Partial<Record<Fuel, ResolvedPrice>>) {
  return Object.fromEntries(
    Object.entries(prices).map(([f, p]) => [f, { price: toReais(p.priceMilli), source: p.source, observedAt: p.observedAt.toISOString(), author: p.author ?? null }]),
  );
}

function pendingDto(p: PendingPriceReport) {
  return {
    contributionId: p.contributionId,
    author: p.author,
    fuel: p.fuel,
    price: toReais(p.priceMilli),
    score: p.score,
    requiredScore: p.requiredScore,
    createdAt: p.createdAt.toISOString(),
  };
}

function stationDto(s: Station & { distanceM?: number }) {
  return {
    id: s.id,
    name: s.name,
    brand: s.brand,
    address: s.address,
    neighborhood: s.neighborhood,
    municipality: s.municipality,
    uf: s.uf,
    location: s.lat != null && s.lng != null ? { lat: s.lat, lng: s.lng } : null,
    status: s.status,
    ...(s.distanceM != null ? { distanceM: s.distanceM } : {}),
  };
}

function contributionDto(c: Contribution) {
  return {
    id: c.id,
    kind: c.kind,
    stationId: c.stationId,
    status: c.status,
    fuel: c.fuel,
    price: c.priceMilli != null ? toReais(c.priceMilli) : null,
    score: c.score,
    requiredScore: c.requiredScore,
    suspicious: c.suspicious,
    createdAt: c.createdAt.toISOString(),
    expiresAt: c.expiresAt.toISOString(),
  };
}

export function buildServer(deps: ServerDeps) {
  const { db, appSecret } = deps;
  const clock = deps.clock ?? (() => new Date());
  // número = quantos proxies na frente (os N saltos mais próximos); lista = só esses endereços
  const proxy = deps.trustProxy ?? false;
  const app = Fastify({ logger: deps.logger ?? false, trustProxy: typeof proxy === 'number' ? (_end: string, salto: number) => salto < proxy : proxy });
  const correio = deps.correio ?? new CorreioNoLog((m) => app.log.warn(m));
  const agoraMs = () => clock().getTime();
  // limites de tentativa (memória; uma instância só)
  const loginPorEmail = new Limitador(10, 15 * 60_000, agoraMs);
  const loginPorIp = new Limitador(30, 15 * 60_000, agoraMs);
  const codigoPorEmail = new Limitador(3, 15 * 60_000, agoraMs);
  const codigoPorIp = new Limitador(10, 60 * 60_000, agoraMs);
  const trocaPorIp = new Limitador(20, 15 * 60_000, agoraMs);
  const errosPorIp = new Limitador(60, 60 * 60_000, agoraMs);
  // espaço dos relatórios de erro (prints) por IP por dia
  const espacoErrosPorIp = new CotaDeBytes(10 * 1024 * 1024, 24 * 60 * 60_000, agoraMs);
  // cadastro: o 409 (e-mail já existe) diria quem tem conta; com limite, não dá para varrer
  const cadastroPorIp = new Limitador(20, 60 * 60_000, agoraMs);
  const cadastroPorEmail = new Limitador(5, 15 * 60_000, agoraMs);
  // conta anônima (legado): por IP e no total
  const anonimoPorIp = new Limitador(10, 60 * 60_000, agoraMs);
  const anonimoTotal = new Limitador(300, 60 * 60_000, agoraMs);
  const barrar = (espera: number) => {
    if (espera > 0) {
      const min = minutosDeEspera(espera);
      throw new AppError(429, 'too_many_attempts', `Muitas tentativas. Espere ${min} ${min === 1 ? 'minuto' : 'minutos'} e tente de novo.`, { retryAfterMinutes: min });
    }
  };

  // NUL e meio emoji saem de todo texto que chega (JSON e query), antes de validar
  app.addHook('preValidation', async (req) => {
    if (req.body && typeof req.body === 'object' && !Buffer.isBuffer(req.body)) req.body = limparTextos(req.body);
    if (req.query && typeof req.query === 'object') req.query = limparTextos(req.query);
  });

  // token: assinatura + versão da sessão (trocar a senha derruba os tokens antigos)
  app.decorateRequest('usuarioVerificado', null);
  app.addHook('preHandler', async (req) => {
    const header = req.headers.authorization ?? '';
    if (!header.startsWith('Bearer ')) return;
    const t = lerToken(header.slice(7), appSecret);
    if (!t) return;
    const versao = await versaoDaSessao(db, t.userId);
    if (versao === null || versao === t.versao) {
      (req as unknown as { usuarioVerificado: string | null }).usuarioVerificado = t.userId;
      // último acesso, no máximo uma escrita por hora
      const agora = clock();
      await db.query('update users set last_seen_at = $2 where id = $1 and (last_seen_at is null or last_seen_at < $3)', [t.userId, agora, new Date(agora.getTime() - 3_600_000)]);
    }
  });

  const authUserId = (req: FastifyRequest): string => {
    const userId = (req as unknown as { usuarioVerificado: string | null }).usuarioVerificado;
    if (!userId) throw new AppError(401, 'unauthorized', 'Token ausente ou inválido');
    return userId;
  };

  const usuarioOpcional = (req: FastifyRequest): string | null => {
    try { return authUserId(req); } catch { return null; }
  };

  app.setErrorHandler((err, _req, reply) => {
    if (err instanceof AppError) {
      return reply.status(err.status).send({ error: err.code, message: err.message, ...(err.details ?? {}) });
    }
    if (err instanceof ZodError) {
      return reply.status(400).send({ error: 'invalid_request', issues: err.issues });
    }
    const status = (err as { statusCode?: number }).statusCode;
    if (status && status < 500) return reply.status(status).send({ error: 'bad_request', message: (err as Error).message });
    app.log.error(err);
    return reply.status(500).send({ error: 'internal_error' });
  });

  // Foto do perfil chega crua (image/jpeg, png ou webp), já reduzida pelo app.
  app.addContentTypeParser(['image/jpeg', 'image/png', 'image/webp'], { parseAs: 'buffer', bodyLimit: REGRAS_PERFIL.fotoMaximaBytes + 1 }, (_req, corpo, pronto) =>
    pronto(null, corpo),
  );

  app.get('/health', async () => ({ ok: true }));

  // Planos do Pro (o app mostra o preço que vem da Play Store; este é o de tabela, para quando a loja não responde).
  app.get('/v1/plans', async () => ({
    productId: PRODUTO_PRO,
    trialOffer: OFERTA_TESTE,
    trialDays: DIAS_TESTE,
    annualDiscountPercent: descontoAnual(),
    plans: Object.entries(PLANOS).map(([id, p]) => ({ id, price: p.preco, months: p.meses })),
    billingAvailable: !!deps.play,
  }));

  // Compra feita na Play: o servidor confere com a Google antes de liberar o Pro.
  app.post('/v1/billing/play', async (req) => {
    const userId = authUserId(req);
    if (!deps.play) throw new AppError(503, 'billing_unavailable', 'A assinatura ainda não está ligada no servidor. Tente mais tarde.');
    const { productId, purchaseToken } = z.object({ productId: z.string().max(100), purchaseToken: z.string().min(10).max(2000) }).parse(req.body);
    return { pro: await registrarCompraPlay(db, deps.play, userId, productId, purchaseToken, clock(), (m) => app.log.warn(m)) };
  });

  // Relatório de erro do app (crash ou erro inesperado): só o erro técnico. O app não manda mais
  // print de tela; o campo "screenshot" de versões antigas é aceito e jogado fora (nunca é guardado).
  const relatorioBody = z.object({
    kind: z.enum(['crash', 'erro']),
    exception: z.string().min(1).max(300),
    message: z.string().max(4000).nullish(),
    stack: z.string().max(32_000).nullish(),
    screen: z.string().max(200).nullish(),
    appVersion: z.string().max(60).nullish(),
    android: z.string().max(60).nullish(),
    device: z.string().max(200).nullish(),
    happenedAt: z.string().max(40).nullish(),
    context: z.record(z.string(), z.unknown()).nullish(),
    screenshot: z.string().max(900_000).nullish(),
  });
  app.post('/v1/errors', { bodyLimit: 1024 * 1024 }, async (req, reply) => {
    barrar(errosPorIp.esperaMs(req.ip));
    errosPorIp.registrar(req.ip);
    const recebido = relatorioBody.parse(req.body);
    // a cota conta o que chegou (com o print que versões antigas mandam), mas o print não é guardado
    const tamanho = JSON.stringify(recebido).length;
    const { screenshot: _semPrint, ...corpo } = recebido;
    if (!espacoErrosPorIp.cabe(req.ip, tamanho)) throw new AppError(429, 'too_many_attempts', 'Muitos relatórios hoje. Tente amanhã.');
    const r = await guardarRelatorio(db, usuarioOpcional(req), corpo, clock());
    espacoErrosPorIp.registrar(req.ip, tamanho);
    return reply.status(201).send(r);
  });

  app.post('/v1/users', async (req, reply) => {
    barrar(Math.max(anonimoPorIp.esperaMs(req.ip), anonimoTotal.esperaMs('todos')));
    anonimoPorIp.registrar(req.ip);
    anonimoTotal.registrar('todos');
    const user = await createUser(db);
    return reply.status(201).send({ user: publicProfile(user), token: signToken(user.id, appSecret) });
  });

  app.get('/v1/me', async (req) => {
    const u = await getActiveUser(db, authUserId(req));
    return {
      user: publicProfile(u), email: await emailDe(db, u.id), inactivity: await situacaoDeInatividade(db, u.id, u.reputation, clock()),
      pro: await situacaoPro(db, u.id, clock()),
    };
  });

  // A pessoa apaga a própria conta (LGPD art. 18; a Google Play exige isso dentro do app).
  // Conta com e-mail pede a senha. Senha errada é 403, e não 401: 401 o app entende como "sessão acabou".
  app.delete('/v1/me', async (req) => {
    const userId = authUserId(req);
    const { password } = z.object({ password: z.string().max(200).optional() }).parse(req.body ?? {});
    const email = await emailDe(db, userId);
    if (email) {
      barrar(Math.max(loginPorEmail.esperaMs(email), loginPorIp.esperaMs(req.ip)));
      if (!password) throw new AppError(422, 'password_required', 'Digite a sua senha para confirmar');
      let dono: string | null = null;
      try {
        dono = (await entrar(db, email, password)).id;
      } catch (e) {
        if (!(e instanceof AppError && e.status === 401)) throw e;
      }
      if (dono !== userId) {
        loginPorEmail.registrar(email);
        loginPorIp.registrar(req.ip);
        throw new AppError(403, 'wrong_password', 'A senha não confere');
      }
    }
    await excluirConta(db, userId, email ?? userId);
    return { ok: true };
  });

  // Conta com e-mail e senha. Com token anônimo no cabeçalho, a conta é ligada a ele.
  app.post('/v1/auth/register', async (req, reply) => {
    const { email, password } = contaBody.parse(req.body);
    const chave = email.trim().toLowerCase();
    barrar(Math.max(cadastroPorEmail.esperaMs(chave), cadastroPorIp.esperaMs(req.ip)));
    cadastroPorEmail.registrar(chave);
    cadastroPorIp.registrar(req.ip);
    // anônimo que vira conta: a versão da sessão sobe e o token novo volta aqui (o anônimo antigo deixa de valer)
    const { user: u, versao } = await registrar(db, email, password, usuarioOpcional(req));
    return reply.status(201).send({ user: publicProfile(u), email: await emailDe(db, u.id), token: signToken(u.id, appSecret, versao) });
  });
  app.post('/v1/auth/login', async (req) => {
    const { email, password } = contaBody.parse(req.body);
    const chave = email.trim().toLowerCase();
    barrar(Math.max(loginPorEmail.esperaMs(chave), loginPorIp.esperaMs(req.ip)));
    try {
      const u = await entrar(db, email, password);
      loginPorEmail.limpar(chave);
      const versao = (await versaoDaSessao(db, u.id)) ?? 0;
      return { user: publicProfile(u), email: await emailDe(db, u.id), token: signToken(u.id, appSecret, versao) };
    } catch (e) {
      if (e instanceof AppError && e.status === 401) { loginPorEmail.registrar(chave); loginPorIp.registrar(req.ip); }
      throw e;
    }
  });

  // Esqueci a senha: código de 6 dígitos no e-mail, vale 15 minutos e 5 tentativas.
  app.post('/v1/auth/forgot', async (req, reply) => {
    const { email } = z.object({ email: z.string().max(300) }).parse(req.body);
    if (deps.producao && !correio.configurado) {
      throw new AppError(503, 'mail_unavailable', 'Recuperar a senha está fora do ar agora. Tente mais tarde.');
    }
    const chave = email.trim().toLowerCase();
    barrar(Math.max(codigoPorEmail.esperaMs(chave), codigoPorIp.esperaMs(req.ip)));
    codigoPorEmail.registrar(chave);
    codigoPorIp.registrar(req.ip);
    // o e-mail sai em segundo plano: mesma resposta (e mesmo tempo) com ou sem conta,
    // ninguém descobre quais e-mails estão cadastrados; falha de envio vai para o log
    await pedirCodigo(db, correio, appSecret, email, clock(), { aoFalhar: (e) => app.log.error({ err: e }, 'falha ao mandar o código de senha') });
    return reply.status(202).send({ ok: true });
  });
  app.post('/v1/auth/reset', async (req) => {
    const { email, code, password } = z.object({ email: z.string().max(300), code: z.string().max(20), password: z.string().max(400) }).parse(req.body);
    barrar(trocaPorIp.esperaMs(req.ip));
    trocaPorIp.registrar(req.ip);
    const { user: u, versao } = await redefinirSenha(db, appSecret, email, code, password, clock());
    return { user: publicProfile(u), email: await emailDe(db, u.id), token: signToken(u.id, appSecret, versao) };
  });

  // Veículo e configuração: o app manda o JSON inteiro, para voltar ao trocar de celular.
  app.get('/v1/me/vehicle', async (req) => lerVeiculo(db, authUserId(req)));
  app.put('/v1/me/vehicle', async (req) => {
    const { vehicle } = z.object({ vehicle: z.record(z.string(), z.unknown()) }).parse(req.body);
    return salvarVeiculo(db, authUserId(req), vehicle, clock());
  });

  // Extrato de corridas.
  app.get('/v1/rides', async (req) => {
    const q = z.object({ from: z.string().datetime({ offset: true }), to: z.string().datetime({ offset: true }) }).parse(req.query);
    const userId = authUserId(req);
    const agora = clock();
    // grátis: só os últimos 3 meses (limitedFrom diz desde quando; hidden, o que ficou de fora)
    return listarCorridas(db, userId, new Date(q.from), new Date(q.to), { pro: await temPro(db, userId, agora), agora });
  });
  app.put('/v1/rides/:id', async (req) => {
    const { id } = uuidParam.parse(req.params);
    return { ride: await salvarCorrida(db, authUserId(req), id, corridaBody.parse(req.body), clock()) };
  });
  app.delete('/v1/rides/:id', async (req, reply) => {
    const { id } = uuidParam.parse(req.params);
    await apagarCorrida(db, authUserId(req), id, clock());
    return reply.status(204).send();
  });

  app.patch('/v1/me', async (req) => {
    const userId = authUserId(req);
    const { name } = z.object({ name: z.string().max(200).nullable() }).parse(req.body);
    return { user: publicProfile(await definirNome(db, userId, name)) };
  });

  app.put('/v1/me/photo', async (req) => {
    const userId = authUserId(req);
    if (!Buffer.isBuffer(req.body)) throw new AppError(415, 'photo_type', 'Envie a foto como image/jpeg, image/png ou image/webp');
    return { user: publicProfile(await definirFoto(db, userId, new Uint8Array(req.body), clock())) };
  });

  app.delete('/v1/me/photo', async (req) => ({ user: publicProfile(await removerFoto(db, authUserId(req))) }));

  app.get('/v1/users/:id/photo', async (req, reply) => {
    const { id } = z.object({ id: z.uuid() }).parse(req.params);
    const foto = await lerFoto(db, id);
    return reply
      .header('content-type', foto.mime)
      .header('cache-control', 'public, max-age=86400')
      .header('last-modified', foto.updatedAt.toUTCString())
      .send(Buffer.from(foto.data));
  });

  app.get('/v1/stations/nearby', async (req) => {
    const q = nearbyQuery.parse(req.query);
    const stations = await findNearby(db, { lat: q.lat, lng: q.lng, radiusM: q.radius, fuel: q.fuel, sort: q.sort, limit: q.limit }, clock());
    return {
      stations: stations.map((s) => ({ ...stationDto(s), prices: pricesDto(s.prices), pendingReports: s.pendingReports.map(pendingDto) })),
    };
  });

  app.get('/v1/stations/:id', async (req) => {
    const { id } = idParam.parse(req.params);
    const d = await stationDetails(db, id, clock());
    const avaliacoes = await resumoDoPosto(db, id);
    return {
      station: stationDto(d.station),
      prices: pricesDto(d.prices),
      sources: d.observations.map((o) => ({ fuel: o.fuel, source: o.source, price: toReais(o.priceMilli), observedAt: o.observedAt.toISOString() })),
      pendingReports: d.pendingReports.map(pendingDto),
      rating: avaliacoes,
    };
  });

  app.get('/v1/stations/:id/reviews', async (req) => {
    const { id } = idParam.parse(req.params);
    const q = z.object({ limit: z.coerce.number().int().min(1).max(50).default(20), offset: z.coerce.number().int().min(0).max(100_000).default(0) }).parse(req.query);
    return { reviews: await listarAvaliacoes(db, id, q.limit, q.offset) };
  });

  app.post('/v1/stations/:id/reviews', async (req, reply) => {
    const userId = authUserId(req);
    const { id } = idParam.parse(req.params);
    const body = reviewBody.parse(req.body);
    const review = await avaliarPosto(db, userId, id, body, clock());
    return reply.status(201).send({ review });
  });

  app.post('/v1/reviews/:id/reports', async (req) => {
    const userId = authUserId(req);
    const { id } = idParam.parse(req.params);
    return denunciarAvaliacao(db, userId, id, clock());
  });

  app.post('/v1/contributions', async (req, reply) => {
    const userId = authUserId(req);
    const body = contributionBody.parse(req.body);
    const input: ContributionInput =
      body.kind === 'price'
        ? { kind: 'price', stationId: body.stationId, fuel: body.fuel, priceMilli: Math.round(body.price * 1000), position: body.position }
        : body;
    const r = await createContribution(db, userId, input, clock());
    return reply.status(r.result === 'created' ? 201 : 200).send({ result: r.result, contribution: contributionDto(r.contribution) });
  });

  app.post('/v1/contributions/:id/votes', async (req) => {
    const userId = authUserId(req);
    const { id } = idParam.parse(req.params);
    const body = voteBody.parse(req.body);
    const c = await voteOnContribution(db, userId, id, body.vote, body.position, clock());
    return { contribution: contributionDto(c) };
  });

  app.get('/v1/contributions/nearby', async (req) => {
    const userId = authUserId(req);
    const q = z.object({ lat, lng, radius: z.coerce.number().int().min(100).max(5000).default(1000) }).parse(req.query);
    const rows = await pendingNearby(db, userId, q, q.radius, clock());
    return {
      contributions: rows.map((r) => ({
        id: r.id,
        kind: r.kind,
        stationId: r.station_id,
        stationName: r.station_name ?? r.payload?.name ?? null,
        fuel: r.fuel,
        price: r.price_milli != null ? toReais(r.price_milli) : null,
        location: { lat: r.lat, lng: r.lng },
        distanceM: r.distanceM,
        score: r.score,
        requiredScore: r.required_score,
        createdAt: new Date(r.created_at).toISOString(),
        author: r.author,
      })),
    };
  });

  registrarPaginasLegais(app, deps.legal ?? {});
  if (deps.admin) registrarPainel(app, { db, ...deps.admin, appSecret, correio, clock, producao: !!deps.producao });

  return app;
}
