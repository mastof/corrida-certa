import type { Queryable } from '../db';
import { AppError } from './errors';
import { getActiveUser } from './users';

export const ORIGENS = ['manual', 'notificacao', 'tela', 'importada'] as const;

export interface CorridaEntrada {
  startedAt: string;
  platform: string;
  amount: number; // reais
  distanceKm: number;
  pickupKm: number;
  minutes: number | null;
  origin: (typeof ORIGENS)[number];
}

interface Linha {
  id: string; started_at: Date; platform: string; amount_cents: number; distance_m: number; pickup_m: number; minutes: number | null; origin: string; updated_at: Date;
}

function dto(r: Linha) {
  return {
    id: r.id,
    startedAt: new Date(r.started_at).toISOString(),
    platform: r.platform,
    amount: r.amount_cents / 100,
    distanceKm: r.distance_m / 1000,
    pickupKm: r.pickup_m / 1000,
    minutes: r.minutes,
    origin: r.origin,
    updatedAt: new Date(r.updated_at).toISOString(),
  };
}

/** Grava ou corrige a corrida (o id vem do app: reenviar não duplica). */
export async function salvarCorrida(db: Queryable, userId: string, id: string, c: CorridaEntrada, now: Date) {
  await getActiveUser(db, userId);
  const dono = await db.query<{ user_id: string }>('select user_id from rides where id = $1', [id]);
  if (dono.rows[0] && dono.rows[0].user_id !== userId) throw new AppError(404, 'not_found', 'Corrida não encontrada');
  await db.query(
    `insert into rides (id, user_id, started_at, platform, amount_cents, distance_m, pickup_m, minutes, origin, created_at, updated_at)
     values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $10)
     on conflict (id) do update set started_at = excluded.started_at, platform = excluded.platform, amount_cents = excluded.amount_cents,
       distance_m = excluded.distance_m, pickup_m = excluded.pickup_m, minutes = excluded.minutes, origin = excluded.origin,
       updated_at = excluded.updated_at, deleted_at = null`,
    [id, userId, new Date(c.startedAt), c.platform, Math.round(c.amount * 100), Math.round(c.distanceKm * 1000), Math.round(c.pickupKm * 1000), c.minutes, c.origin, now],
  );
  const { rows } = await db.query<Linha>('select * from rides where id = $1', [id]);
  return dto(rows[0]!);
}

/** Grátis: histórico dos últimos 3 meses (o atual e os 2 anteriores, no calendário de Brasília). */
export const MESES_HISTORICO_GRATIS = 3;

/** 1º dia do mês, 00:00 em Brasília (UTC-3, sem horário de verão), de MESES_HISTORICO_GRATIS meses atrás contando o atual. */
export function inicioDoHistoricoGratis(agora: Date): Date {
  const brasilia = new Date(agora.getTime() - 3 * 3_600_000);
  return new Date(Date.UTC(brasilia.getUTCFullYear(), brasilia.getUTCMonth() - (MESES_HISTORICO_GRATIS - 1), 1, 3));
}

/**
 * Corridas do período. Sem Pro, o começo fica limitado aos últimos 3 meses:
 * `limitedFrom` diz desde quando, e `hidden` quantas corridas (e quanto) ficaram
 * de fora, para o app mostrar "R$ X em N corridas guardadas · disponível no Pro".
 */
export async function listarCorridas(db: Queryable, userId: string, desde: Date, ate: Date, opts: { pro: boolean; agora: Date } = { pro: true, agora: new Date() }) {
  let de = desde;
  let limitedFrom: string | null = null;
  let hidden: { count: number; amount: number } | null = null;
  if (!opts.pro) {
    const limite = inicioDoHistoricoGratis(opts.agora);
    if (desde < limite) {
      de = limite;
      limitedFrom = limite.toISOString();
      const { rows } = await db.query<{ n: number; total: number | null }>(
        `select count(*)::int as n, sum(amount_cents)::float8 as total from rides
          where user_id = $1 and deleted_at is null and started_at >= $2 and started_at < least($3::timestamptz, $4::timestamptz)`,
        [userId, desde, ate, limite],
      );
      hidden = { count: rows[0]?.n ?? 0, amount: (rows[0]?.total ?? 0) / 100 };
    }
  }
  const { rows } = await db.query<Linha>(
    `select * from rides where user_id = $1 and deleted_at is null and started_at >= $2 and started_at < $3
      order by started_at desc limit 1000`,
    [userId, de, ate],
  );
  return { rides: rows.map(dto), limitedFrom, hidden };
}

export async function apagarCorrida(db: Queryable, userId: string, id: string, now: Date) {
  const r = await db.query('update rides set deleted_at = $3, updated_at = $3 where id = $1 and user_id = $2 and deleted_at is null returning id', [id, userId, now]);
  if (!r.rows.length) throw new AppError(404, 'not_found', 'Corrida não encontrada');
}
