import { createHmac, randomBytes, timingSafeEqual } from 'node:crypto';

/*
 * Código de 6 dígitos que muda a cada 30 s (RFC 6238), o mesmo do Google
 * Authenticator, Authy, 1Password etc. Usado no login do painel de administração.
 */

const ALFABETO = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';

export function base32(bytes: Buffer): string {
  let bits = 0;
  let valor = 0;
  let out = '';
  for (const b of bytes) {
    valor = (valor << 8) | b;
    bits += 8;
    while (bits >= 5) {
      out += ALFABETO[(valor >>> (bits - 5)) & 31];
      bits -= 5;
    }
  }
  if (bits > 0) out += ALFABETO[(valor << (5 - bits)) & 31];
  return out;
}

export function deBase32(texto: string): Buffer {
  const limpo = texto.toUpperCase().replace(/[^A-Z2-7]/g, '');
  let bits = 0;
  let valor = 0;
  const out: number[] = [];
  for (const ch of limpo) {
    valor = (valor << 5) | ALFABETO.indexOf(ch);
    bits += 5;
    if (bits >= 8) {
      out.push((valor >>> (bits - 8)) & 255);
      bits -= 8;
    }
  }
  return Buffer.from(out);
}

/** Segredo novo (160 bits), em base32 para digitar no aplicativo de códigos. */
export const novoSegredo = (): string => base32(randomBytes(20));

export function codigoEm(segredo: string, quando: Date, passo = 30): string {
  const contador = Math.floor(quando.getTime() / 1000 / passo);
  const msg = Buffer.alloc(8);
  msg.writeBigUInt64BE(BigInt(contador));
  const h = createHmac('sha1', deBase32(segredo)).update(msg).digest();
  const off = h[h.length - 1]! & 15;
  const n = ((h[off]! & 127) << 24) | (h[off + 1]! << 16) | (h[off + 2]! << 8) | h[off + 3]!;
  return String(n % 1_000_000).padStart(6, '0');
}

/**
 * Aceita o código de agora e o de 30 s antes ou depois (relógio do celular um
 * pouco fora). Devolve o passo (contador de 30 s) do código, para guardar o
 * último usado e não aceitar o mesmo código duas vezes; null = errado.
 */
export function passoDoCodigo(segredo: string, codigo: string, agora: Date, passo = 30): number | null {
  const c = codigo.replace(/\s/g, '');
  if (!/^\d{6}$/.test(c)) return null;
  const atual = Math.floor(agora.getTime() / 1000 / passo);
  for (const d of [-1, 0, 1]) {
    const esperado = Buffer.from(codigoEm(segredo, new Date((atual + d) * passo * 1000), passo));
    if (timingSafeEqual(esperado, Buffer.from(c))) return atual + d;
  }
  return null;
}

export const conferirCodigo = (segredo: string, codigo: string, agora: Date): boolean => passoDoCodigo(segredo, codigo, agora) !== null;

/** Link otpauth:// que os aplicativos de código entendem. */
export const linkOtpauth = (segredo: string, email: string, emissor = 'Corrida Certa') =>
  `otpauth://totp/${encodeURIComponent(`${emissor}:${email}`)}?secret=${segredo}&issuer=${encodeURIComponent(emissor)}&digits=6&period=30`;
