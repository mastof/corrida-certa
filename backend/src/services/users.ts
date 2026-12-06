import { randomUUID } from 'node:crypto';
import type { Queryable } from '../db';
import { REGRAS_PERFIL, tipoDaImagem, validarNome } from '../domain/avaliacoes';
import { levelFor, weightFor } from '../domain/rules';
import { AppError, notFound } from './errors';

export interface User {
  id: string;
  reputation: number;
  banned: boolean;
  name: string | null;
  photo_updated_at: Date | null;
}

const COLUNAS = 'id, reputation, banned, name, photo_updated_at';

export async function createUser(db: Queryable): Promise<User> {
  const id = randomUUID();
  await db.query('insert into users (id) values ($1)', [id]);
  return { id, reputation: 0, banned: false, name: null, photo_updated_at: null };
}

export async function getActiveUser(db: Queryable, id: string): Promise<User> {
  const { rows } = await db.query<User>(`select ${COLUNAS} from users where id = $1`, [id]);
  const user = rows[0];
  if (!user) throw new AppError(401, 'unknown_user', 'Usuário não encontrado');
  if (user.banned) throw new AppError(403, 'banned', 'Usuário bloqueado');
  return user;
}

/**
 * Conferir preço e denunciar comentário pedem conta com e-mail: conta anônima
 * sai de graça e serviria para votar várias vezes.
 */
export async function exigirConta(db: Queryable, id: string, para: string): Promise<void> {
  const { rows } = await db.query<{ email: string | null }>('select email from users where id = $1', [id]);
  if (!rows[0]?.email) throw new AppError(403, 'account_required', `Entre com sua conta (e-mail e senha) para ${para}.`);
}

/** Endereço da foto, com a versão no fim para o app saber quando mudou. */
export function urlDaFoto(id: string, atualizadaEm: Date | null): string | null {
  return atualizadaEm ? `/v1/users/${id}/photo?v=${new Date(atualizadaEm).getTime()}` : null;
}

/** Autor público de uma contribuição; usuário bloqueado aparece sem nome e sem foto. */
export function autorPublico(r: { autor_id: string | null; autor_nome: string | null; autor_reputacao: number | null; autor_foto: Date | null; autor_bloqueado?: boolean | null }) {
  if (!r.autor_id) return null;
  const bloqueado = !!r.autor_bloqueado;
  return {
    id: r.autor_id,
    name: bloqueado ? null : r.autor_nome,
    level: levelFor(r.autor_reputacao ?? 0),
    photoUrl: bloqueado ? null : urlDaFoto(r.autor_id, r.autor_foto),
  };
}

export function publicProfile(u: User) {
  return {
    id: u.id,
    name: u.name,
    photoUrl: urlDaFoto(u.id, u.photo_updated_at),
    reputation: u.reputation,
    level: levelFor(u.reputation),
    voteWeight: weightFor(u.reputation),
  };
}

export async function definirNome(db: Queryable, id: string, entrada: string | null): Promise<User> {
  await getActiveUser(db, id);
  const r = validarNome(entrada);
  if (!r.ok) {
    const msg = {
      curto: `O nome precisa ter pelo menos ${REGRAS_PERFIL.nomeMinimo} letras`,
      longo: `O nome pode ter até ${REGRAS_PERFIL.nomeMaximo} letras`,
      link: 'O nome não pode ter link, e-mail ou @',
    }[r.motivo];
    throw new AppError(422, `name_${r.motivo}`, msg);
  }
  await db.query('update users set name = $2 where id = $1', [id, r.nome]);
  return getActiveUser(db, id);
}

export async function definirFoto(db: Queryable, id: string, bytes: Uint8Array, now: Date): Promise<User> {
  await getActiveUser(db, id);
  if (bytes.length > REGRAS_PERFIL.fotoMaximaBytes) throw new AppError(413, 'photo_too_big', 'A foto é grande demais');
  const mime = tipoDaImagem(bytes);
  if (!mime) throw new AppError(415, 'photo_type', 'A foto precisa ser JPEG, PNG ou WebP');
  await db.query(
    `insert into user_photos (user_id, mime, data, updated_at) values ($1, $2, $3, $4)
     on conflict (user_id) do update set mime = excluded.mime, data = excluded.data, updated_at = excluded.updated_at`,
    [id, mime, bytes, now],
  );
  await db.query('update users set photo_updated_at = $2 where id = $1', [id, now]);
  return getActiveUser(db, id);
}

export async function removerFoto(db: Queryable, id: string): Promise<User> {
  await getActiveUser(db, id);
  await db.query('delete from user_photos where user_id = $1', [id]);
  await db.query('update users set photo_updated_at = null where id = $1', [id]);
  return getActiveUser(db, id);
}

export async function lerFoto(db: Queryable, id: string): Promise<{ mime: string; data: Uint8Array; updatedAt: Date }> {
  const { rows } = await db.query<{ mime: string; data: Uint8Array; updated_at: Date }>(
    `select p.mime, p.data, p.updated_at from user_photos p join users u on u.id = p.user_id
      where p.user_id = $1 and not u.banned`,
    [id],
  );
  if (!rows[0]) throw notFound('Foto');
  return { mime: rows[0].mime, data: rows[0].data, updatedAt: new Date(rows[0].updated_at) };
}
