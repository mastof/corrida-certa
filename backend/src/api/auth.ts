import { createHmac, timingSafeEqual } from 'node:crypto';

/**
 * Token do app: `userId.assinatura` (versão 0, o formato antigo) ou
 * `userId.vN.assinatura` depois que a senha foi trocada N vezes. Trocar a
 * senha aumenta a versão no banco e derruba os tokens antigos.
 */
export function signToken(userId: string, secret: string, versao = 0): string {
  const corpo = versao > 0 ? `${userId}.v${versao}` : userId;
  const sig = createHmac('sha256', secret).update(corpo).digest('base64url');
  return `${corpo}.${sig}`;
}

export interface TokenLido {
  userId: string;
  versao: number;
}

export function lerToken(token: string, secret: string): TokenLido | null {
  const partes = token.split('.');
  let userId: string;
  let versao = 0;
  if (partes.length === 2) {
    userId = partes[0]!;
  } else if (partes.length === 3 && /^v\d{1,6}$/.test(partes[1]!)) {
    userId = partes[0]!;
    versao = Number(partes[1]!.slice(1));
  } else {
    return null;
  }
  if (!userId) return null;
  const expected = Buffer.from(signToken(userId, secret, versao));
  const given = Buffer.from(token);
  return expected.length === given.length && timingSafeEqual(expected, given) ? { userId, versao } : null;
}

/** Só a assinatura (sem conferir a versão no banco). */
export function verifyToken(token: string, secret: string): string | null {
  return lerToken(token, secret)?.userId ?? null;
}
