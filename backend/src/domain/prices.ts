import type { Fuel } from './fuel';

export type PriceSource = 'anp' | 'google' | 'user';

/** Quem informou (só para preço da comunidade). Nome e foto são opcionais. */
export interface Autor {
  id: string;
  name: string | null;
  level: string;
  photoUrl: string | null;
}

export interface Observation {
  stationId: number;
  fuel: Fuel;
  source: PriceSource;
  priceMilli: number;
  observedAt: Date;
  author?: Autor | null;
}

export interface ResolvedPrice {
  priceMilli: number;
  source: PriceSource;
  observedAt: Date;
  author?: Autor | null;
}

/** Idade máxima para uma observação ainda valer, por fonte. */
export const MAX_AGE_HOURS: Readonly<Record<PriceSource, number>> = {
  user: 24 * 7,
  google: 24 * 14,
  anp: 24 * 30,
};

/** Em caso de empate de data, a comunidade ganha do Google, que ganha da ANP. */
const SOURCE_RANK: Readonly<Record<PriceSource, number>> = { user: 3, google: 2, anp: 1 };

export function isFresh(o: Pick<Observation, 'source' | 'observedAt'>, now: Date): boolean {
  const ageH = (now.getTime() - o.observedAt.getTime()) / 3_600_000;
  return ageH >= -1 && ageH <= MAX_AGE_HOURS[o.source];
}

/** Para cada posto e combustível, escolhe a observação válida mais recente. */
export function resolvePrices(observations: Iterable<Observation>, now: Date): Map<number, Partial<Record<Fuel, ResolvedPrice>>> {
  const out = new Map<number, Partial<Record<Fuel, ResolvedPrice>>>();
  for (const o of observations) {
    if (!isFresh(o, now)) continue;
    const byFuel = out.get(o.stationId) ?? {};
    const cur = byFuel[o.fuel];
    const newer =
      !cur ||
      o.observedAt.getTime() > cur.observedAt.getTime() ||
      (o.observedAt.getTime() === cur.observedAt.getTime() && SOURCE_RANK[o.source] > SOURCE_RANK[cur.source]);
    if (newer) byFuel[o.fuel] = { priceMilli: o.priceMilli, source: o.source, observedAt: o.observedAt, author: o.author ?? null };
    out.set(o.stationId, byFuel);
  }
  return out;
}
