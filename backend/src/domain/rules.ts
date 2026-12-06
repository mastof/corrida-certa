import { PRICE_BOUNDS_MILLI, type Fuel } from './fuel';

/**
 * Regras da validação colaborativa (estilo Waze). Tudo aqui é puro e testável;
 * os serviços só aplicam estas decisões no banco.
 *
 * Resumo:
 * - Cada contribuição começa com score = peso do autor (depende da reputação).
 * - Cada voto soma +peso (confirma) ou -peso (nega) do votante.
 * - Confirma em score >= 3 (ou >= 5 se o preço for "suspeito"); rejeita em <= -2.
 * - Autor confiável (reputação alta) com preço não suspeito confirma na hora.
 * - Precisa estar fisicamente perto do posto (GPS) para reportar ou votar.
 * - Pendentes expiram: preço em 48 h, dados do posto em 14 dias.
 */
export const RULES = {
  confirmScore: 3,
  suspiciousConfirmScore: 5,
  rejectScore: -2,
  maxDistanceM: 300,
  duplicateStationRadiusM: 50,
  ttlHours: { price: 48, station_location: 24 * 14, station_closed: 24 * 14, new_station: 24 * 14 },
  /** Dois reportes com até R$ 0,02 de diferença contam como o mesmo preço. */
  samePriceToleranceMilli: 20,
  /** Diferença relativa ao preço de referência que marca o reporte como suspeito. */
  suspiciousDeviation: 0.25,
  dailyContributionLimit: 30,
  reputation: { confirmed: 10, rejected: -15, voteAgreed: 2, voteDisagreed: -2 },
} as const;

export type ContributionKind = keyof typeof RULES.ttlHours;
export type Outcome = 'confirmed' | 'rejected';

export type Level = 'suspeito' | 'novato' | 'colaborador' | 'confiavel';

export function levelFor(reputation: number): Level {
  if (reputation < 0) return 'suspeito';
  if (reputation < 50) return 'novato';
  if (reputation < 200) return 'colaborador';
  return 'confiavel';
}

export function weightFor(reputation: number): number {
  switch (levelFor(reputation)) {
    case 'suspeito':
      return 0.5;
    case 'novato':
      return 1;
    case 'colaborador':
      return 1.5;
    case 'confiavel':
      return 2;
  }
}

export type PriceCheck = { ok: true; suspicious: boolean } | { ok: false; reason: 'out_of_bounds' };

/** `referenceMilli`: preço atual do posto ou mediana da cidade (ANP), se houver. */
export function checkPrice(fuel: Fuel, priceMilli: number, referenceMilli?: number | null): PriceCheck {
  const [min, max] = PRICE_BOUNDS_MILLI[fuel];
  if (!Number.isFinite(priceMilli) || priceMilli < min || priceMilli > max) return { ok: false, reason: 'out_of_bounds' };
  const suspicious =
    referenceMilli != null && referenceMilli > 0 && Math.abs(priceMilli - referenceMilli) / referenceMilli > RULES.suspiciousDeviation;
  return { ok: true, suspicious };
}

export function initialState(reporterReputation: number, suspicious: boolean) {
  const weight = weightFor(reporterReputation);
  return {
    score: weight,
    requiredScore: suspicious ? RULES.suspiciousConfirmScore : RULES.confirmScore,
    autoConfirm: levelFor(reporterReputation) === 'confiavel' && !suspicious,
  };
}

export function evaluate(score: number, requiredScore: number): Outcome | 'pending' {
  if (score >= requiredScore) return 'confirmed';
  if (score <= RULES.rejectScore) return 'rejected';
  return 'pending';
}

export function expiresAt(kind: ContributionKind, createdAt: Date): Date {
  return new Date(createdAt.getTime() + RULES.ttlHours[kind] * 3_600_000);
}

/** Variação de reputação de autor e votantes quando a contribuição é resolvida. */
export function reputationDeltas(
  outcome: Outcome,
  reporterId: string,
  votes: ReadonlyArray<{ userId: string; vote: 1 | -1 }>,
): Map<string, number> {
  const deltas = new Map<string, number>();
  const add = (id: string, d: number) => deltas.set(id, (deltas.get(id) ?? 0) + d);
  add(reporterId, outcome === 'confirmed' ? RULES.reputation.confirmed : RULES.reputation.rejected);
  const winning = outcome === 'confirmed' ? 1 : -1;
  for (const v of votes) {
    add(v.userId, v.vote === winning ? RULES.reputation.voteAgreed : RULES.reputation.voteDisagreed);
  }
  return deltas;
}

/**
 * Inatividade: quem some perde pontos aos poucos, para o nível refletir quem
 * participa hoje. Conta como atividade informar, conferir (votar) ou avaliar posto.
 * Depois da carência, perde `pontosPorSemana` a cada semana inteira parado.
 * Nunca leva ninguém abaixo do piso (inatividade não torna ninguém "suspeito").
 */
export const INATIVIDADE = { carenciaDias: 30, pontosPorSemana: 5, piso: 0 } as const;

const DIA_MS = 86_400_000;
const SEMANA_MS = 7 * DIA_MS;

/** Semanas inteiras de inatividade depois da carência (0 enquanto dentro dela). */
export function semanasInativas(ultimaAtividade: Date, now: Date): number {
  const alem = now.getTime() - ultimaAtividade.getTime() - INATIVIDADE.carenciaDias * DIA_MS;
  return alem < 0 ? 0 : Math.floor(alem / SEMANA_MS);
}

/** Quando o motorista perde os próximos pontos se continuar parado. */
export function proximaPerda(ultimaAtividade: Date, now: Date): Date {
  const inicio = ultimaAtividade.getTime() + INATIVIDADE.carenciaDias * DIA_MS;
  if (now.getTime() < inicio) return new Date(inicio);
  return new Date(inicio + (semanasInativas(ultimaAtividade, now) + 1) * SEMANA_MS);
}

/**
 * Pontos a tirar agora (valor <= 0). `jaCobradas` = semanas desta mesma
 * inatividade que já foram descontadas, para o job poder rodar várias vezes.
 */
export function perdaPorInatividade(reputacao: number, semanas: number, jaCobradas: number): number {
  const novas = Math.max(0, semanas - jaCobradas);
  if (novas === 0 || reputacao <= INATIVIDADE.piso) return 0;
  return -Math.min(novas * INATIVIDADE.pontosPorSemana, reputacao - INATIVIDADE.piso);
}
