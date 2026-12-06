import type { Db, Queryable } from '../db';
import { INATIVIDADE, levelFor, perdaPorInatividade, proximaPerda, semanasInativas } from '../domain/rules';

/** Última vez que o motorista informou, conferiu ou avaliou (ou criou a conta). */
const ULTIMA_ATIVIDADE = `greatest(
  u.created_at,
  (select max(c.created_at) from contributions c where c.user_id = u.id),
  (select max(v.created_at) from votes v where v.user_id = u.id),
  (select max(r.updated_at) from reviews r where r.user_id = u.id)
)`;

export async function ultimaAtividade(db: Queryable, userId: string): Promise<Date> {
  const { rows } = await db.query<{ ultima: Date }>(`select ${ULTIMA_ATIVIDADE} as ultima from users u where u.id = $1`, [userId]);
  return new Date(rows[0]!.ultima);
}

/** Situação para mostrar no perfil: há quanto tempo parado e quando perde os próximos pontos. */
export async function situacaoDeInatividade(db: Queryable, userId: string, reputacao: number, now: Date) {
  const ultima = await ultimaAtividade(db, userId);
  return {
    lastActivityAt: ultima.toISOString(),
    nextLossAt: reputacao > INATIVIDADE.piso ? proximaPerda(ultima, now).toISOString() : null,
    pointsPerWeek: INATIVIDADE.pontosPorSemana,
    graceDays: INATIVIDADE.carenciaDias,
  };
}

/** Desconta os pontos de quem está parado. Pode rodar quantas vezes quiser: só cobra semanas novas. */
export async function aplicarInatividade(db: Db, now: Date) {
  return db.transaction(async (tx) => {
    const { rows } = await tx.query<{ id: string; reputation: number; inativo_desde: Date | null; semanas_cobradas: number; ultima: Date }>(
      `select u.id, u.reputation, u.inativo_desde, u.semanas_cobradas, ${ULTIMA_ATIVIDADE} as ultima
         from users u where not u.banned`,
    );
    let usuarios = 0;
    let pontos = 0;
    let caiuDeNivel = 0;
    for (const r of rows) {
      const ultima = new Date(r.ultima);
      // voltou a participar desde a última cobrança: começa uma inatividade nova
      const mesma = r.inativo_desde != null && new Date(r.inativo_desde).getTime() === ultima.getTime();
      const jaCobradas = mesma ? r.semanas_cobradas : 0;
      const semanas = semanasInativas(ultima, now);
      const delta = perdaPorInatividade(r.reputation, semanas, jaCobradas);
      if (!mesma || semanas !== jaCobradas || delta !== 0) {
        await tx.query('update users set reputation = reputation + $2, inativo_desde = $3, semanas_cobradas = $4 where id = $1', [
          r.id,
          delta,
          ultima,
          Math.max(semanas, jaCobradas),
        ]);
      }
      if (delta !== 0) {
        usuarios++;
        pontos -= delta;
        if (levelFor(r.reputation) !== levelFor(r.reputation + delta)) caiuDeNivel++;
      }
    }
    return { usuarios, pontos, caiuDeNivel };
  });
}
