import { randomBytes, scrypt as scryptCb, timingSafeEqual } from 'node:crypto';
import { promisify } from 'node:util';

const scrypt = promisify(scryptCb) as (senha: string, sal: Buffer, tamanho: number, opcoes: object) => Promise<Buffer>;

export const REGRAS_CONTA = { senhaMinima: 8, senhaMaxima: 200, emailMaximo: 254 } as const;

/** E-mail em minúsculas e sem espaços; null se não parece e-mail. */
export function normalizarEmail(entrada: string): string | null {
  const e = entrada.trim().toLowerCase();
  if (e.length > REGRAS_CONTA.emailMaximo) return null;
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(e) ? e : null;
}

export function senhaValida(senha: string): boolean {
  return senha.length >= REGRAS_CONTA.senhaMinima && senha.length <= REGRAS_CONTA.senhaMaxima;
}

const N = 16384, R = 8, P = 1, TAMANHO = 32;

/** scrypt com sal aleatório: "scrypt$N$r$p$sal$hash" (base64url). */
export async function hashSenha(senha: string): Promise<string> {
  const sal = randomBytes(16);
  const h = await scrypt(senha, sal, TAMANHO, { N, r: R, p: P });
  return ['scrypt', N, R, P, sal.toString('base64url'), h.toString('base64url')].join('$');
}

export async function conferirSenha(senha: string, guardado: string): Promise<boolean> {
  const partes = guardado.split('$');
  if (partes.length !== 6 || partes[0] !== 'scrypt') return false;
  const [, n, r, p, salB64, hashB64] = partes;
  const esperado = Buffer.from(hashB64!, 'base64url');
  const h = await scrypt(senha, Buffer.from(salB64!, 'base64url'), esperado.length, { N: Number(n), r: Number(r), p: Number(p) });
  return h.length === esperado.length && timingSafeEqual(h, esperado);
}
