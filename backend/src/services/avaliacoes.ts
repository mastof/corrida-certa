import type { Db, Queryable } from '../db';
import {
  ITENS_AVALIACAO,
  REGRAS_AVALIACAO,
  diasParaAvaliarDeNovo,
  eItem,
  itensValidos,
  limparComentario,
  type ItemAvaliacao,
} from '../domain/avaliacoes';
import { distanceM, type LatLng } from '../domain/geo';
import { levelFor } from '../domain/rules';
import { AppError, notFound } from './errors';
import { getStation } from './stations';
import { exigirConta, getActiveUser, urlDaFoto } from './users';

export interface Avaliacao {
  id: number;
  rating: number;
  tags: { tag: ItemAvaliacao; label: string }[];
  comment: string | null;
  createdAt: string;
  updatedAt: string;
  author: { id: string; name: string | null; level: string; photoUrl: string | null };
}

export interface ResumoAvaliacoes {
  average: number | null;
  count: number;
  tags: { tag: ItemAvaliacao; label: string; count: number }[];
  recent: Avaliacao[];
}

const comRotulo = (tags: readonly string[]) =>
  itensValidos(tags).map((tag) => ({ tag, label: ITENS_AVALIACAO[tag] }));

// eslint-disable-next-line @typescript-eslint/no-explicit-any
function paraAvaliacao(r: any): Avaliacao {
  return {
    id: r.id,
    rating: r.rating,
    tags: comRotulo(r.tags ?? []),
    comment: r.comment,
    createdAt: new Date(r.created_at).toISOString(),
    updatedAt: new Date(r.updated_at).toISOString(),
    author: { id: r.user_id, name: r.user_name, level: levelFor(r.user_reputation), photoUrl: urlDaFoto(r.user_id, r.photo_updated_at) },
  };
}

const SELECT_AVALIACAO = `
  select r.id, r.rating, r.tags, r.comment, r.created_at, r.updated_at, r.user_id,
         u.name as user_name, u.reputation as user_reputation, u.photo_updated_at
    from reviews r join users u on u.id = r.user_id`;

export interface EntradaAvaliacao {
  rating: number;
  tags: string[];
  comment?: string | null;
  position: LatLng;
}

/** Cria ou refaz (depois de 30 dias) a avaliação do motorista para o posto. */
export async function avaliarPosto(db: Db, userId: string, stationId: number, e: EntradaAvaliacao, now: Date): Promise<Avaliacao> {
  return db.transaction(async (tx) => {
    await getActiveUser(tx, userId);
    const posto = await getStation(tx, stationId);
    if (posto.status !== 'active') throw new AppError(409, 'station_closed', 'Posto marcado como fechado');
    if (posto.lat == null || posto.lng == null) throw new AppError(409, 'station_without_location', 'Posto ainda sem localização');
    const d = distanceM(e.position, { lat: posto.lat, lng: posto.lng });
    if (d > REGRAS_AVALIACAO.distanciaMaximaM) {
      throw new AppError(403, 'too_far', `Você precisa estar a até ${REGRAS_AVALIACAO.distanciaMaximaM} m do posto para avaliar`, {
        distanceM: Math.round(d),
      });
    }
    if (!Number.isInteger(e.rating) || e.rating < 1 || e.rating > 5) throw new AppError(422, 'rating', 'A nota vai de 1 a 5');
    const comentario = limparComentario(e.comment);
    if (comentario && comentario.length > REGRAS_AVALIACAO.comentarioMaximo) {
      throw new AppError(422, 'comment_too_long', `O comentário pode ter até ${REGRAS_AVALIACAO.comentarioMaximo} letras`);
    }

    const { rows: antes } = await tx.query<{ updated_at: Date }>(
      'select updated_at from reviews where station_id = $1 and user_id = $2 for update',
      [stationId, userId],
    );
    if (antes[0]) {
      const faltam = diasParaAvaliarDeNovo(new Date(antes[0].updated_at), now);
      if (faltam > 0) {
        throw new AppError(409, 'recently_reviewed', `Você já avaliou este posto. Dá para avaliar de novo em ${faltam} ${faltam === 1 ? 'dia' : 'dias'}.`, {
          daysLeft: faltam,
        });
      }
    }
    // refazer a avaliação limpa as denúncias antigas (o texto é outro), menos a
    // que o administrador escondeu: essa continua escondida e com as denúncias
    const { rows } = await tx.query<{ id: number; hidden_by_admin: boolean }>(
      `insert into reviews (station_id, user_id, rating, tags, comment, created_at, updated_at)
       values ($1, $2, $3, $4, $5, $6, $6)
       on conflict (station_id, user_id) do update
         set rating = excluded.rating, tags = excluded.tags, comment = excluded.comment, updated_at = excluded.updated_at,
             hidden = reviews.hidden_by_admin
       returning id, hidden_by_admin`,
      [stationId, userId, e.rating, itensValidos(e.tags), comentario, now],
    );
    const id = rows[0]!.id;
    if (!rows[0]!.hidden_by_admin) await tx.query('delete from review_reports where review_id = $1', [id]);
    const { rows: r } = await tx.query(`${SELECT_AVALIACAO} where r.id = $1`, [id]);
    return paraAvaliacao(r[0]);
  });
}

export async function resumoDoPosto(db: Queryable, stationId: number): Promise<ResumoAvaliacoes> {
  const { rows: m } = await db.query<{ media: number | null; total: number }>(
    'select round(avg(rating)::numeric, 1)::float8 as media, count(*)::int as total from reviews where station_id = $1 and not hidden',
    [stationId],
  );
  const { rows: t } = await db.query<{ tag: string; total: number }>(
    `select tag, count(*)::int as total from reviews, unnest(tags) as tag
      where station_id = $1 and not hidden group by tag order by total desc, tag`,
    [stationId],
  );
  const { rows: rec } = await db.query(
    `${SELECT_AVALIACAO} where r.station_id = $1 and not r.hidden order by (r.comment is null), r.updated_at desc, r.id desc limit $2`,
    [stationId, REGRAS_AVALIACAO.recentesNoDetalhe],
  );
  return {
    average: m[0]?.media ?? null,
    count: m[0]?.total ?? 0,
    tags: t.filter((x) => eItem(x.tag)).map((x) => ({ tag: x.tag as ItemAvaliacao, label: ITENS_AVALIACAO[x.tag as ItemAvaliacao], count: x.total })),
    recent: rec.map(paraAvaliacao),
  };
}

export async function listarAvaliacoes(db: Queryable, stationId: number, limite: number, deslocamento: number): Promise<Avaliacao[]> {
  await getStation(db, stationId);
  const { rows } = await db.query(
    `${SELECT_AVALIACAO} where r.station_id = $1 and not r.hidden order by r.updated_at desc, r.id desc limit $2 offset $3`,
    [stationId, limite, deslocamento],
  );
  return rows.map(paraAvaliacao);
}

/** Denúncia: com 3 pessoas diferentes, o comentário sai do ar. */
export async function denunciarAvaliacao(db: Db, userId: string, reviewId: number, now: Date): Promise<{ hidden: boolean }> {
  return db.transaction(async (tx) => {
    await getActiveUser(tx, userId);
    await exigirConta(tx, userId, 'denunciar comentários');
    const { rows } = await tx.query<{ user_id: string }>('select user_id from reviews where id = $1 for update', [reviewId]);
    if (!rows[0]) throw notFound('Avaliação');
    if (rows[0].user_id === userId) throw new AppError(403, 'own_review', 'Você não pode denunciar a própria avaliação');
    const { rows: ins } = await tx.query(
      'insert into review_reports (review_id, user_id, created_at) values ($1, $2, $3) on conflict do nothing returning review_id',
      [reviewId, userId, now],
    );
    if (ins.length === 0) throw new AppError(409, 'already_reported', 'Você já denunciou este comentário');
    const { rows: c } = await tx.query<{ n: number }>('select count(*)::int as n from review_reports where review_id = $1', [reviewId]);
    const hidden = (c[0]?.n ?? 0) >= REGRAS_AVALIACAO.denunciasParaEsconder;
    if (hidden) await tx.query('update reviews set hidden = true where id = $1', [reviewId]);
    return { hidden };
  });
}
