/**
 * Regras da avaliação de postos e do perfil público (nome e foto).
 * Puro e testável; os serviços só aplicam no banco.
 */

/** Itens que o motorista marca. O id vai para o banco; o rótulo, para a tela. */
export const ITENS_AVALIACAO = {
  pix: 'Aceita Pix',
  calibrador: 'Calibrador funciona',
  banheiro: 'Banheiro limpo',
  agua_cafe: 'Água e café',
  seguro_noite: 'Seguro à noite',
  atendimento_rapido: 'Atendimento rápido',
} as const;
export type ItemAvaliacao = keyof typeof ITENS_AVALIACAO;

export const REGRAS_AVALIACAO = {
  /** Mesma regra do preço: só avalia quem está no posto. */
  distanciaMaximaM: 300,
  /** Pode refazer a avaliação do mesmo posto depois disso. */
  intervaloDias: 30,
  comentarioMaximo: 280,
  /** Pessoas diferentes denunciando para o comentário sumir. */
  denunciasParaEsconder: 3,
  /** Comentários que aparecem no detalhe do posto. */
  recentesNoDetalhe: 2,
} as const;

export const REGRAS_PERFIL = {
  nomeMinimo: 2,
  nomeMaximo: 40,
  /** A foto chega já reduzida pelo app (~256x256); isso é folga. */
  fotoMaximaBytes: 300_000,
} as const;

/** Só as chaves do próprio objeto ("constructor" e "__proto__" não são itens). */
export const eItem = (t: string): t is ItemAvaliacao => Object.hasOwn(ITENS_AVALIACAO, t);

export function itensValidos(entrada: readonly string[]): ItemAvaliacao[] {
  return [...new Set(entrada)].filter(eItem);
}

/** Limpa o comentário: sem caractere de controle, espaços colapsados, vazio vira null. */
export function limparComentario(texto: string | null | undefined): string | null {
  const limpo = (texto ?? '')
    .replace(/[\u0000-\u0008\u000B-\u001F\u007F]/g, '')
    .replace(/[ \t]+/g, ' ')
    .replace(/\n{3,}/g, '\n\n')
    .trim();
  return limpo === '' ? null : limpo;
}

export type NomeCheck = { ok: true; nome: string | null } | { ok: false; motivo: 'curto' | 'longo' | 'link' };

/** Nome público: 2 a 40 letras, sem link (evita propaganda). Vazio = remover o nome. */
export function validarNome(entrada: string | null | undefined): NomeCheck {
  const nome = (entrada ?? '').replace(/[\u0000-\u001F\u007F]/g, '').replace(/\s+/g, ' ').trim();
  if (nome === '') return { ok: true, nome: null };
  if (/(https?:|www\.|\.com\b|\.br\b|@)/i.test(nome)) return { ok: false, motivo: 'link' };
  if (nome.length < REGRAS_PERFIL.nomeMinimo) return { ok: false, motivo: 'curto' };
  if (nome.length > REGRAS_PERFIL.nomeMaximo) return { ok: false, motivo: 'longo' };
  return { ok: true, nome };
}

/** Confere pelos primeiros bytes que a foto é mesmo JPEG, PNG ou WebP. */
export function tipoDaImagem(b: Uint8Array): 'image/jpeg' | 'image/png' | 'image/webp' | null {
  if (b.length > 3 && b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff) return 'image/jpeg';
  if (b.length > 8 && b[0] === 0x89 && b[1] === 0x50 && b[2] === 0x4e && b[3] === 0x47) return 'image/png';
  if (b.length > 12 && String.fromCharCode(...b.slice(0, 4)) === 'RIFF' && String.fromCharCode(...b.slice(8, 12)) === 'WEBP') return 'image/webp';
  return null;
}

/** Dias que faltam para poder avaliar de novo (0 = já pode). */
export function diasParaAvaliarDeNovo(ultimaVez: Date, agora: Date): number {
  const passou = (agora.getTime() - ultimaVez.getTime()) / 86_400_000;
  return Math.max(0, Math.ceil(REGRAS_AVALIACAO.intervaloDias - passou));
}
