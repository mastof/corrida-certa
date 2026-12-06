import type { Db, Queryable } from '../db';
import type { Fuel } from '../domain/fuel';
import { boundingBox, distanceM, type LatLng } from '../domain/geo';
import {
  RULES,
  checkPrice,
  evaluate,
  expiresAt,
  initialState,
  reputationDeltas,
  weightFor,
  type ContributionKind,
  type Outcome,
} from '../domain/rules';
import { AppError, notFound } from './errors';
import { COLUNAS_AUTOR, getStation, referencePriceMilli, STATION_COLUMNS, type Station } from './stations';
import { autorPublico, exigirConta, getActiveUser, type User } from './users';

export type ContributionInput =
  | { kind: 'price'; stationId: number; fuel: Fuel; priceMilli: number; position: LatLng }
  | { kind: 'station_location'; stationId: number; location: LatLng; position: LatLng }
  | { kind: 'station_closed'; stationId: number; position: LatLng }
  | { kind: 'new_station'; name: string; brand?: string; position: LatLng };

export interface Contribution {
  id: number;
  kind: ContributionKind;
  stationId: number | null;
  userId: string;
  fuel: Fuel | null;
  priceMilli: number | null;
  proposedLat: number | null;
  proposedLng: number | null;
  payload: Record<string, unknown>;
  status: 'pending' | 'confirmed' | 'rejected' | 'expired';
  score: number;
  requiredScore: number;
  suspicious: boolean;
  createdAt: Date;
  expiresAt: Date;
}

export type CreateResult =
  | { result: 'created'; contribution: Contribution }
  /** Alguém já tinha reportado o mesmo preço: o reporte virou voto de confirmação. */
  | { result: 'merged'; contribution: Contribution };

const COLUMNS = `id, kind, station_id, user_id, fuel, price_milli, proposed_lat, proposed_lng, payload,
  status, score, required_score, suspicious, created_at, expires_at`;

// eslint-disable-next-line @typescript-eslint/no-explicit-any
function toContribution(r: any): Contribution {
  return {
    id: r.id,
    kind: r.kind,
    stationId: r.station_id,
    userId: r.user_id,
    fuel: r.fuel,
    priceMilli: r.price_milli,
    proposedLat: r.proposed_lat,
    proposedLng: r.proposed_lng,
    payload: r.payload ?? {},
    status: r.status,
    score: r.score,
    requiredScore: r.required_score,
    suspicious: r.suspicious,
    createdAt: new Date(r.created_at),
    expiresAt: new Date(r.expires_at),
  };
}

function assertNear(position: LatLng, target: LatLng, what: string) {
  const d = distanceM(position, target);
  if (d > RULES.maxDistanceM) {
    throw new AppError(403, 'too_far', `Você precisa estar a até ${RULES.maxDistanceM} m ${what}`, {
      distanceM: Math.round(d),
    });
  }
}

function stationPoint(s: Station): LatLng {
  if (s.lat == null || s.lng == null) throw new AppError(409, 'station_without_location', 'Posto ainda sem localização');
  return { lat: s.lat, lng: s.lng };
}

async function activeStation(tx: Queryable, id: number): Promise<Station> {
  const s = await getStation(tx, id, { forUpdate: true });
  if (s.status !== 'active') throw new AppError(409, 'station_closed', 'Posto marcado como fechado');
  return s;
}

export async function createContribution(db: Db, userId: string, input: ContributionInput, now: Date): Promise<CreateResult> {
  return db.transaction(async (tx) => {
    const user = await getActiveUser(tx, userId);
    const { rows: countRows } = await tx.query<{ n: number }>(
      `select count(*)::int as n from contributions where user_id = $1 and created_at > $2::timestamptz - interval '24 hours'`,
      [userId, now],
    );
    if ((countRows[0]?.n ?? 0) >= RULES.dailyContributionLimit) {
      throw new AppError(429, 'daily_limit', 'Limite diário de contribuições atingido');
    }

    let stationId: number | null = null;
    let fuel: Fuel | null = null;
    let priceMilli: number | null = null;
    let proposed: LatLng | null = null;
    let payload: Record<string, unknown> = {};
    let suspicious = false;

    switch (input.kind) {
      case 'price': {
        const station = await activeStation(tx, input.stationId);
        assertNear(input.position, stationPoint(station), 'do posto para informar o preço');
        const reference = await referencePriceMilli(tx, station, input.fuel, now);
        const check = checkPrice(input.fuel, input.priceMilli, reference);
        if (!check.ok) throw new AppError(422, 'price_out_of_bounds', 'Preço fora da faixa aceitável');
        suspicious = check.suspicious;

        // Já existe reporte pendente desse combustível nesse posto?
        const { rows: pend } = await tx.query(
          `select ${COLUMNS} from contributions
            where kind = 'price' and status = 'pending' and station_id = $1 and fuel = $2 and expires_at > $3
            order by created_at for update`,
          [station.id, input.fuel, now],
        );
        // Mesmo preço (± R$ 0,02) de outra pessoa = voto de confirmação.
        // Preço diferente NÃO conta como voto contra: o preço pode ter mudado de verdade.
        for (const p of pend.map(toContribution)) {
          if (p.userId === userId) throw new AppError(409, 'already_reported', 'Você já reportou esse preço; aguarde a validação');
          if (Math.abs((p.priceMilli ?? 0) - input.priceMilli) <= RULES.samePriceToleranceMilli) {
            // vira voto: a mesma regra do voto (conta com e-mail)
            await exigirConta(tx, userId, 'confirmar preços');
            return { result: 'merged', contribution: await castVote(tx, p, user, 1, now) };
          }
        }
        stationId = station.id;
        fuel = input.fuel;
        priceMilli = input.priceMilli;
        break;
      }
      case 'station_location': {
        const station = await activeStation(tx, input.stationId);
        assertNear(input.position, input.location, 'do local informado');
        stationId = station.id;
        proposed = input.location;
        break;
      }
      case 'station_closed': {
        const station = await activeStation(tx, input.stationId);
        assertNear(input.position, stationPoint(station), 'do posto');
        stationId = station.id;
        break;
      }
      case 'new_station': {
        const near = await stationsWithin(tx, input.position, RULES.duplicateStationRadiusM);
        if (near.length > 0) {
          throw new AppError(409, 'station_exists', 'Já existe um posto cadastrado aqui', { stationId: near[0]!.id });
        }
        proposed = input.position;
        payload = { name: input.name, brand: input.brand ?? null };
        break;
      }
    }

    const init = initialState(user.reputation, suspicious);
    const { rows } = await tx.query(
      `insert into contributions (kind, station_id, user_id, fuel, price_milli, proposed_lat, proposed_lng, payload,
                                  reporter_lat, reporter_lng, score, required_score, suspicious, created_at, expires_at)
       values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15)
       returning ${COLUMNS}`,
      [
        input.kind,
        stationId,
        userId,
        fuel,
        priceMilli,
        proposed?.lat ?? null,
        proposed?.lng ?? null,
        JSON.stringify(payload),
        input.position.lat,
        input.position.lng,
        init.score,
        init.requiredScore,
        suspicious,
        now,
        expiresAt(input.kind, now),
      ],
    );
    let contribution = toContribution(rows[0]);
    if (init.autoConfirm) contribution = await resolve(tx, contribution, 'confirmed', now);
    return { result: 'created', contribution };
  });
}

export async function voteOnContribution(
  db: Db,
  userId: string,
  contributionId: number,
  vote: 1 | -1,
  position: LatLng,
  now: Date,
): Promise<Contribution> {
  return db.transaction(async (tx) => {
    const user = await getActiveUser(tx, userId);
    const { rows } = await tx.query(`select ${COLUMNS} from contributions where id = $1 for update`, [contributionId]);
    if (!rows[0]) throw notFound('Contribuição');
    const c = toContribution(rows[0]);
    if (c.status !== 'pending' || c.expiresAt <= now) throw new AppError(409, 'not_pending', 'Essa contribuição já foi resolvida');
    if (c.userId === userId) throw new AppError(403, 'own_contribution', 'Você não pode votar na própria contribuição');
    await exigirConta(tx, userId, c.kind === 'price' ? 'conferir preços' : 'conferir dados dos postos');

    const target =
      c.proposedLat != null && c.proposedLng != null
        ? { lat: c.proposedLat, lng: c.proposedLng }
        : stationPoint(await getStation(tx, c.stationId!));
    assertNear(position, target, 'do local para votar');
    return castVote(tx, c, user, vote, now);
  });
}

async function castVote(tx: Queryable, c: Contribution, voter: User, vote: 1 | -1, now: Date): Promise<Contribution> {
  const weight = weightFor(voter.reputation);
  const { rows: ins } = await tx.query(
    `insert into votes (contribution_id, user_id, vote, weight, created_at) values ($1, $2, $3, $4, $5)
     on conflict do nothing returning contribution_id`,
    [c.id, voter.id, vote, weight, now],
  );
  if (ins.length === 0) throw new AppError(409, 'already_voted', 'Você já votou nessa contribuição');

  const score = c.score + vote * weight;
  await tx.query('update contributions set score = $2 where id = $1', [c.id, score]);
  const updated = { ...c, score };
  const outcome = evaluate(score, c.requiredScore);
  return outcome === 'pending' ? updated : resolve(tx, updated, outcome, now);
}

async function resolve(tx: Queryable, c: Contribution, outcome: Outcome, now: Date): Promise<Contribution> {
  let stationId = c.stationId;
  if (outcome === 'confirmed') stationId = await applyEffects(tx, c, now);

  await tx.query('update contributions set status = $2, resolved_at = $3, station_id = $4 where id = $1', [
    c.id,
    outcome,
    now,
    stationId,
  ]);

  const { rows: votes } = await tx.query<{ user_id: string; vote: 1 | -1 }>(
    'select user_id, vote from votes where contribution_id = $1',
    [c.id],
  );
  const deltas = reputationDeltas(
    outcome,
    c.userId,
    votes.map((v) => ({ userId: v.user_id, vote: v.vote })),
  );
  for (const [id, delta] of deltas) {
    await tx.query('update users set reputation = reputation + $2 where id = $1', [id, delta]);
  }
  return { ...c, status: outcome, stationId };
}

/** Aplica no "mundo real" uma contribuição confirmada. Retorna o id do posto afetado. */
async function applyEffects(tx: Queryable, c: Contribution, now: Date): Promise<number | null> {
  switch (c.kind) {
    case 'price':
      await tx.query(
        `insert into price_observations (station_id, fuel, price_milli, source, observed_at, contribution_id)
         values ($1, $2, $3, 'user', $4, $5) on conflict do nothing`,
        [c.stationId, c.fuel, c.priceMilli, c.createdAt, c.id],
      );
      return c.stationId;
    case 'station_location':
      await tx.query(
        `update stations set lat = $2, lng = $3, location_source = 'community', updated_at = $4 where id = $1`,
        [c.stationId, c.proposedLat, c.proposedLng, now],
      );
      return c.stationId;
    case 'station_closed':
      await tx.query(`update stations set status = 'closed', updated_at = $2 where id = $1`, [c.stationId, now]);
      return c.stationId;
    case 'new_station': {
      const { rows } = await tx.query<{ id: number }>(
        `insert into stations (name, brand, lat, lng, location_source, source, created_at, updated_at)
         values ($1, $2, $3, $4, 'community', 'community', $5, $5) returning id`,
        [String(c.payload.name), c.payload.brand ?? null, c.proposedLat, c.proposedLng, now],
      );
      return rows[0]!.id;
    }
  }
}

async function stationsWithin(tx: Queryable, p: LatLng, radiusM: number): Promise<Station[]> {
  const b = boundingBox(p, radiusM);
  const { rows } = await tx.query<Station>(
    `select ${STATION_COLUMNS} from stations
      where status = 'active' and lat between $1 and $2 and lng between $3 and $4`,
    [b.minLat, b.maxLat, b.minLng, b.maxLng],
  );
  return rows.filter((s) => distanceM(p, { lat: s.lat!, lng: s.lng! }) <= radiusM);
}

/** Pendentes perto do usuário, para o app perguntar "esse preço confere?". */
export async function pendingNearby(db: Queryable, userId: string, p: LatLng, radiusM: number, now: Date) {
  const b = boundingBox(p, radiusM);
  const { rows } = await db.query(
    `select c.id, c.kind, c.station_id, c.fuel, c.price_milli, c.payload, c.score, c.required_score, c.created_at,
            s.name as station_name, ${COLUNAS_AUTOR},
            coalesce(c.proposed_lat, s.lat) as lat, coalesce(c.proposed_lng, s.lng) as lng
       from contributions c left join stations s on s.id = c.station_id
       join users u on u.id = c.user_id
      where c.status = 'pending' and c.expires_at > $1
        and coalesce(c.proposed_lat, s.lat) between $2 and $3
        and coalesce(c.proposed_lng, s.lng) between $4 and $5
        and c.user_id <> $6
        and not exists (select 1 from votes v where v.contribution_id = c.id and v.user_id = $6)
      order by c.created_at desc
      limit 200`,
    [now, b.minLat, b.maxLat, b.minLng, b.maxLng, userId],
  );
  return rows
    .map((r) => ({ ...r, author: autorPublico(r), distanceM: Math.round(distanceM(p, { lat: r.lat, lng: r.lng })) }))
    .filter((r) => r.distanceM <= radiusM);
}

export async function expireContributions(db: Queryable, now: Date): Promise<number> {
  const { rows } = await db.query(
    `update contributions set status = 'expired', resolved_at = $1
      where status = 'pending' and expires_at <= $1 returning id`,
    [now],
  );
  return rows.length;
}
