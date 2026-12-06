import { createHash, createSign } from 'node:crypto';
import { readFileSync } from 'node:fs';
import type { Queryable } from '../db';
import { DIAS_TESTE, liquidoPorMes, OFERTA_TESTE, PRODUTO_PRO, type Plano } from '../domain/planos';
import { AppError } from './errors';

/*
 * Assinatura do Pro pela Google Play. O app compra pela Play Billing e manda o
 * token; o servidor confere com a Google (API Play Developer) e só então
 * libera o Pro na conta. Nunca confia no que o app diz sobre a compra.
 */

/** O que a Google diz da assinatura (purchases.subscriptionsv2). */
export interface AssinaturaPlay {
  estado: string;
  productId: string;
  basePlan: string | null;
  offerId: string | null;
  expiraEm: Date | null;
  renovaSozinha: boolean | null;
  reconhecida: boolean;
  teste: boolean;
  /** lineItems[].offerPhase: true = no período grátis; null = a Google não disse. */
  periodoGratis?: boolean | null;
  /** Início da assinatura (startTime). */
  inicio?: Date | null;
  /** externalAccountIdentifiers.obfuscatedExternalAccountId (o app manda o sha256 do id da conta). */
  contaOfuscada?: string | null;
}

export interface VerificadorPlay {
  verificar(token: string): Promise<AssinaturaPlay>;
  reconhecer(productId: string, token: string): Promise<void>;
}

/** O que o app passa em setObfuscatedAccountId: sha256 do id do usuário, em hex (64 letras). */
export const contaOfuscada = (userId: string) => createHash('sha256').update(userId).digest('hex').slice(0, 64);

/** Estados em que o Pro vale (cancelada vale até o fim do período pago). */
const VALE = new Set(['SUBSCRIPTION_STATE_ACTIVE', 'SUBSCRIPTION_STATE_IN_GRACE_PERIOD', 'SUBSCRIPTION_STATE_CANCELED']);
const ESTADOS_QUE_VALEM = [...VALE];

interface ContaServico { client_email: string; private_key: string }

/**
 * Verificador de verdade: conta de serviço do Google Cloud com acesso ao Play Console.
 * `contaServico`: o JSON da conta (começa com "{") ou o caminho do arquivo.
 */
export function criarVerificadorPlay(contaServico: string, pacote: string, fetchImpl: typeof fetch = fetch): VerificadorPlay {
  const texto = contaServico.trim().startsWith('{') ? contaServico : readFileSync(contaServico.trim(), 'utf8');
  const conta = JSON.parse(texto) as ContaServico;
  let acesso: { token: string; ate: number } | null = null;
  const b64 = (o: unknown) => Buffer.from(JSON.stringify(o)).toString('base64url');

  async function tokenDeAcesso(): Promise<string> {
    if (acesso && acesso.ate > Date.now() + 60_000) return acesso.token;
    const agora = Math.floor(Date.now() / 1000);
    const corpo = `${b64({ alg: 'RS256', typ: 'JWT' })}.${b64({
      iss: conta.client_email,
      scope: 'https://www.googleapis.com/auth/androidpublisher',
      aud: 'https://oauth2.googleapis.com/token',
      iat: agora,
      exp: agora + 3600,
    })}`;
    const assinatura = createSign('RSA-SHA256').update(corpo).sign(conta.private_key).toString('base64url');
    const res = await fetchImpl('https://oauth2.googleapis.com/token', {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion: `${corpo}.${assinatura}` }).toString(),
    });
    if (!res.ok) throw new Error(`Google OAuth HTTP ${res.status}`);
    const j = (await res.json()) as { access_token: string; expires_in: number };
    acesso = { token: j.access_token, ate: Date.now() + j.expires_in * 1000 };
    return acesso.token;
  }

  const base = `https://androidpublisher.googleapis.com/androidpublisher/v3/applications/${encodeURIComponent(pacote)}`;
  return {
    async verificar(token) {
      const res = await fetchImpl(`${base}/purchases/subscriptionsv2/tokens/${encodeURIComponent(token)}`, {
        headers: { Authorization: `Bearer ${await tokenDeAcesso()}` },
      });
      if (res.status === 404 || res.status === 400) throw new AppError(422, 'invalid_purchase', 'A Google não reconheceu essa compra');
      if (!res.ok) throw new Error(`Play Developer API HTTP ${res.status}`);
      const j = (await res.json()) as {
        subscriptionState: string;
        acknowledgementState?: string;
        testPurchase?: object;
        startTime?: string;
        externalAccountIdentifiers?: { obfuscatedExternalAccountId?: string };
        lineItems?: {
          productId: string; expiryTime?: string; offerDetails?: { basePlanId?: string; offerId?: string };
          autoRenewingPlan?: { autoRenewEnabled?: boolean }; offerPhase?: { freeTrial?: object };
        }[];
      };
      const item = j.lineItems?.[0];
      return {
        estado: j.subscriptionState,
        productId: item?.productId ?? '',
        basePlan: item?.offerDetails?.basePlanId ?? null,
        offerId: item?.offerDetails?.offerId ?? null,
        expiraEm: item?.expiryTime ? new Date(item.expiryTime) : null,
        renovaSozinha: item?.autoRenewingPlan?.autoRenewEnabled ?? null,
        reconhecida: j.acknowledgementState === 'ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED',
        teste: !!j.testPurchase,
        periodoGratis: item?.offerPhase ? !!item.offerPhase.freeTrial : null,
        inicio: j.startTime ? new Date(j.startTime) : null,
        contaOfuscada: j.externalAccountIdentifiers?.obfuscatedExternalAccountId ?? null,
      };
    },
    async reconhecer(productId, token) {
      const res = await fetchImpl(`${base}/purchases/subscriptions/${encodeURIComponent(productId)}/tokens/${encodeURIComponent(token)}:acknowledge`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${await tokenDeAcesso()}`, 'Content-Type': 'application/json' },
        body: '{}',
      });
      if (!res.ok) throw new Error(`Play acknowledge HTTP ${res.status}`);
    },
  };
}

export interface SituacaoPro {
  active: boolean;
  until: string | null;
  source: string | null;
  plan: Plano | null;
  trial: boolean;
  autoRenew: boolean | null;
}

/** Pro da conta: cortesia (painel) ou assinatura da Play, o que durar mais. */
export async function situacaoPro(db: Queryable, userId: string, agora: Date): Promise<SituacaoPro> {
  const { rows } = await db.query<{ pro_until: Date | null; pro_source: string | null }>('select pro_until, pro_source from users where id = $1', [userId]);
  const ate = rows[0]?.pro_until ? new Date(rows[0].pro_until) : null;
  const { rows: ass } = await db.query<{ base_plan: string | null; in_trial: boolean; auto_renew: boolean | null }>(
    'select base_plan, in_trial, auto_renew from subscriptions where user_id = $1 and state = any($2::text[]) order by expires_at desc nulls last limit 1',
    [userId, ESTADOS_QUE_VALEM],
  );
  const play = rows[0]?.pro_source === 'play' ? ass[0] : undefined;
  return {
    active: !!ate && ate > agora,
    until: ate?.toISOString() ?? null,
    source: rows[0]?.pro_source ?? null,
    plan: play?.base_plan === 'mensal' || play?.base_plan === 'anual' ? play.base_plan : null,
    trial: !!play?.in_trial,
    autoRenew: play?.auto_renew ?? null,
  };
}

/** Pro valendo agora? */
export async function temPro(db: Queryable, userId: string, agora: Date): Promise<boolean> {
  const { rows } = await db.query<{ ok: boolean }>('select coalesce(pro_until > $2, false) as ok from users where id = $1', [userId, agora]);
  return !!rows[0]?.ok;
}

/**
 * Recalcula o Pro que vale: o maior entre a cortesia (painel) e a assinatura
 * da Play em estado válido. Uma não apaga a outra.
 */
export async function recalcularPro(db: Queryable, userId: string): Promise<void> {
  await db.query(
    `update users u set pro_until = x.ate,
            pro_source = case when x.ate is null then null when x.play is not null and x.play >= x.ate then 'play' else 'cortesia' end
       from (select greatest(c.cortesia_until, p.play) as ate, p.play
               from users c,
                    (select max(expires_at) as play from subscriptions where user_id = $1 and state = any($2::text[])) p
              where c.id = $1) x
      where u.id = $1`,
    [userId, ESTADOS_QUE_VALEM],
  );
}

/** Em teste grátis? A fase da oferta diz; sem ela, a oferta de teste só vale nos primeiros dias desde o início. */
function estaEmTeste(a: AssinaturaPlay): boolean {
  if (a.periodoGratis != null) return a.periodoGratis;
  if (a.offerId !== OFERTA_TESTE) return false;
  if (a.inicio && a.expiraEm) return a.expiraEm.getTime() - a.inicio.getTime() <= (DIAS_TESTE + 1) * 86_400_000;
  return true;
}

/**
 * Grava o que a Google disse e recalcula o Pro. O upsert só mexe se o token for
 * desta conta (ou novo): devolve false se já é de outra (sem corrida entre dois pedidos).
 */
async function gravarAssinatura(db: Queryable, userId: string, token: string, a: AssinaturaPlay, agora: Date): Promise<boolean> {
  const { rows } = await db.query<{ user_id: string }>(
    `insert into subscriptions (purchase_token, user_id, product_id, base_plan, offer_id, state, in_trial, auto_renew, expires_at, test_purchase, acknowledged, verified_at, created_at)
     values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $12)
     on conflict (purchase_token) do update set base_plan = excluded.base_plan, offer_id = excluded.offer_id, state = excluded.state,
       in_trial = excluded.in_trial, auto_renew = excluded.auto_renew, expires_at = excluded.expires_at,
       acknowledged = subscriptions.acknowledged or excluded.acknowledged, verified_at = excluded.verified_at
     where subscriptions.user_id = excluded.user_id
     returning user_id`,
    [token, userId, PRODUTO_PRO, a.basePlan, a.offerId, a.estado, estaEmTeste(a), a.renovaSozinha, a.expiraEm, a.teste, a.reconhecida, agora],
  );
  if (!rows[0]) return false;
  await recalcularPro(db, userId);
  return true;
}

const emUso = () => new AppError(409, 'purchase_in_use', 'Essa assinatura já está ligada a outra conta do Corrida Certa. Entre nela para usar o Pro.');

/** Reconhece a compra (sem isso a Google devolve o dinheiro em 3 dias). Falhou: fica para a reverificação diária. */
async function reconhecer(db: Queryable, play: VerificadorPlay, token: string, log: (m: string) => void, tentativas = 2, esperaMs = 1000): Promise<boolean> {
  for (let i = 0; i < tentativas; i++) {
    try {
      await play.reconhecer(PRODUTO_PRO, token);
      await db.query('update subscriptions set acknowledged = true where purchase_token = $1', [token]);
      return true;
    } catch (e) {
      if (i < tentativas - 1) await new Promise((r) => setTimeout(r, esperaMs));
      else log(`Play: não deu para reconhecer a compra ${token.slice(0, 12)}…: ${(e as Error).message}`);
    }
  }
  return false;
}

/**
 * Registra a compra: confere com a Google, guarda, libera o Pro até o fim do
 * período e só então reconhece a compra. Cortesia continua valendo à parte.
 */
export async function registrarCompraPlay(
  db: Queryable, play: VerificadorPlay, userId: string, productId: string, token: string, agora: Date,
  log: (m: string) => void = (m) => console.warn(m),
): Promise<SituacaoPro> {
  if (productId !== PRODUTO_PRO) throw new AppError(422, 'invalid_product', 'Produto desconhecido');
  // atalho antes de chamar a Google (a garantia mesmo é o upsert em gravarAssinatura)
  const { rows: dono } = await db.query<{ user_id: string }>('select user_id from subscriptions where purchase_token = $1', [token]);
  if (dono[0] && dono[0].user_id !== userId) throw emUso();
  const a = await play.verificar(token);
  if (a.productId && a.productId !== PRODUTO_PRO) throw new AppError(422, 'invalid_product', 'Produto desconhecido');
  // comprada com o id ofuscado de outra conta (compras antigas vêm sem: aceita)
  if (a.contaOfuscada && a.contaOfuscada.toLowerCase() !== contaOfuscada(userId)) throw emUso();
  if (!(await gravarAssinatura(db, userId, token, a, agora))) throw emUso();
  if (VALE.has(a.estado) && !a.reconhecida) await reconhecer(db, play, token, log);
  return situacaoPro(db, userId, agora);
}

/**
 * Reverificação diária: pergunta de novo à Google pelas assinaturas que ainda
 * valem (pega reembolso, revogação e renovação sem o app abrir) e tenta de
 * novo reconhecer as que ficaram sem reconhecimento.
 */
export async function reverificarAssinaturas(db: Queryable, play: VerificadorPlay, agora: Date, log: (m: string) => void = (m) => console.warn(m)) {
  const { rows } = await db.query<{ purchase_token: string; user_id: string }>(
    `select purchase_token, user_id from subscriptions
      where state = any($1::text[]) and (expires_at is null or expires_at > $2)
      order by verified_at limit 5000`,
    [ESTADOS_QUE_VALEM, new Date(agora.getTime() - 3 * 86_400_000)],
  );
  const stats = { conferidas: 0, sairam: 0, reconhecidas: 0, erros: 0 };
  for (const r of rows) {
    try {
      let a: AssinaturaPlay;
      try {
        a = await play.verificar(r.purchase_token);
      } catch (e) {
        if (!(e instanceof AppError && e.code === 'invalid_purchase')) throw e;
        // a Google não conhece mais o token: não vale mais
        await db.query("update subscriptions set state = 'SUBSCRIPTION_STATE_EXPIRED', verified_at = $2 where purchase_token = $1", [r.purchase_token, agora]);
        await recalcularPro(db, r.user_id);
        stats.sairam++;
        continue;
      }
      await gravarAssinatura(db, r.user_id, r.purchase_token, a, agora);
      stats.conferidas++;
      if (!VALE.has(a.estado)) stats.sairam++;
      else if (!a.reconhecida && (await reconhecer(db, play, r.purchase_token, log, 1))) stats.reconhecidas++;
    } catch (e) {
      stats.erros++;
      log(`Play: falha ao reverificar ${r.purchase_token.slice(0, 12)}…: ${(e as Error).message}`);
    }
  }
  return stats;
}

/** Receita líquida estimada por mês (assinantes pagantes ativos, sem os em teste), já sem a taxa da loja. */
export async function receitaLiquidaMensal(db: Queryable, agora: Date) {
  const { rows } = await db.query<{ base_plan: string; n: number; teste: number }>(
    `select base_plan, count(*) filter (where not in_trial)::int n, count(*) filter (where in_trial)::int teste
       from subscriptions where expires_at > $1 and not test_purchase and state = any($2::text[])
      group by base_plan`,
    [agora, ESTADOS_QUE_VALEM],
  );
  let liquido = 0;
  let pagantes = 0;
  let emTeste = 0;
  for (const r of rows) {
    emTeste += r.teste;
    if (r.base_plan === 'mensal' || r.base_plan === 'anual') {
      liquido += r.n * liquidoPorMes(r.base_plan);
      pagantes += r.n;
    }
  }
  return { liquidoPorMes: Math.round(liquido * 100) / 100, pagantes, emTeste };
}
