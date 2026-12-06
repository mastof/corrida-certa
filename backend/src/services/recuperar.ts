import { createHmac, randomInt, timingSafeEqual } from 'node:crypto';
import type { Queryable } from '../db';
import { hashSenha, normalizarEmail, REGRAS_CONTA, senhaValida } from '../domain/conta';
import type { Correio } from './correio';
import { AppError } from './errors';
import { getActiveUser, type User } from './users';

export const REGRAS_RECUPERAR = {
  digitos: 6,
  validadeMin: 15,
  tentativas: 5,
} as const;

function hashCodigo(segredo: string, userId: string, codigo: string): string {
  return createHmac('sha256', segredo).update(`reset:${userId}:${codigo}`).digest('base64url');
}

/** Código de 6 dígitos com zeros à esquerda ("004213"). */
export function novoCodigo(): string {
  return String(randomInt(0, 10 ** REGRAS_RECUPERAR.digitos)).padStart(REGRAS_RECUPERAR.digitos, '0');
}

export function textoDoEmail(codigo: string): { assunto: string; texto: string } {
  return {
    assunto: `${codigo} é seu código do Corrida Certa`,
    texto: [
      `Seu código para criar uma senha nova no Corrida Certa: ${codigo}`,
      '',
      `Ele vale por ${REGRAS_RECUPERAR.validadeMin} minutos. Ao trocar a senha, o app sai da conta nos outros celulares.`,
      'Se não foi você que pediu, ignore este e-mail: sua senha continua a mesma.',
    ].join('\n'),
  };
}

/**
 * Pede o código. Responde igual exista ou não a conta (para ninguém descobrir
 * quais e-mails têm conta); só manda e-mail quando existe. Com `aoFalhar`, o
 * e-mail sai em segundo plano (a resposta não espera nem revela o envio); sem,
 * espera o envio (painel).
 */
export async function pedirCodigo(
  db: Queryable, correio: Correio, segredo: string, emailBruto: string, agora: Date,
  opts: { gerar?: () => string; aoFalhar?: (e: unknown) => void } = {},
): Promise<void> {
  const email = normalizarEmail(emailBruto);
  if (!email) throw new AppError(422, 'invalid_email', 'Esse e-mail não parece certo');
  const { rows } = await db.query<{ id: string; banned: boolean }>('select id, banned from users where email = $1', [email]);
  const u = rows[0];
  if (!u || u.banned) return;
  const codigo = (opts.gerar ?? novoCodigo)();
  // pedir de novo vence o código anterior
  await db.query('update password_resets set used_at = $2 where user_id = $1 and used_at is null', [u.id, agora]);
  await db.query(
    'insert into password_resets (user_id, code_hash, created_at, expires_at) values ($1, $2, $3, $4)',
    [u.id, hashCodigo(segredo, u.id, codigo), agora, new Date(agora.getTime() + REGRAS_RECUPERAR.validadeMin * 60_000)],
  );
  const { assunto, texto } = textoDoEmail(codigo);
  if (opts.aoFalhar) {
    const falhou = opts.aoFalhar;
    correio.enviar(email, assunto, texto).catch((e) => falhou(e));
  } else {
    await correio.enviar(email, assunto, texto);
  }
}

/**
 * Troca a senha com o código. Acertou: senha nova, código usado e a versão da
 * sessão sobe (os outros celulares saem). Errou: conta a tentativa.
 */
export async function redefinirSenha(db: Queryable, segredo: string, emailBruto: string, codigo: string, senha: string, agora: Date): Promise<{ user: User; versao: number }> {
  const email = normalizarEmail(emailBruto);
  if (!senhaValida(senha)) throw new AppError(422, 'weak_password', `A senha precisa ter pelo menos ${REGRAS_CONTA.senhaMinima} caracteres`);
  const invalido = new AppError(400, 'invalid_code', 'Código errado ou vencido. Confira o e-mail ou peça outro.');
  if (!email || !/^\d{6}$/.test(codigo.trim())) throw invalido;
  const { rows: us } = await db.query<{ id: string }>('select id from users where email = $1', [email]);
  const u = us[0];
  if (!u) throw invalido;
  const { rows } = await db.query<{ id: string; code_hash: string; attempts: number }>(
    'select id, code_hash, attempts from password_resets where user_id = $1 and used_at is null and expires_at > $2 order by created_at desc limit 1',
    [u.id, agora],
  );
  const pedido = rows[0];
  if (!pedido) throw invalido;
  // conta a tentativa antes de conferir, numa escrita só: pedidos ao mesmo tempo não passam de 5
  const { rows: conta } = await db.query(
    'update password_resets set attempts = attempts + 1 where id = $1 and attempts < $2 returning attempts',
    [pedido.id, REGRAS_RECUPERAR.tentativas],
  );
  if (!conta[0]) throw new AppError(429, 'too_many_attempts', 'Muitas tentativas com esse código. Peça um código novo.');
  const esperado = Buffer.from(pedido.code_hash);
  const dado = Buffer.from(hashCodigo(segredo, u.id, codigo.trim()));
  if (esperado.length !== dado.length || !timingSafeEqual(esperado, dado)) throw invalido;
  const hash = await hashSenha(senha);
  // só um pedido usa o código
  const { rows: usou } = await db.query('update password_resets set used_at = $2 where id = $1 and used_at is null returning id', [pedido.id, agora]);
  if (!usou[0]) throw invalido;
  const { rows: v } = await db.query<{ session_version: number }>(
    'update users set password_hash = $2, session_version = session_version + 1 where id = $1 returning session_version',
    [u.id, hash],
  );
  return { user: await getActiveUser(db, u.id), versao: v[0]!.session_version };
}

export async function versaoDaSessao(db: Queryable, userId: string): Promise<number | null> {
  const { rows } = await db.query<{ session_version: number }>('select session_version from users where id = $1', [userId]);
  return rows[0]?.session_version ?? null;
}
