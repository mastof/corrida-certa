import type { Queryable } from '../db';
import { conferirSenha, hashSenha, normalizarEmail, REGRAS_CONTA, senhaValida } from '../domain/conta';
import { AppError } from './errors';
import { createUser, getActiveUser, type User } from './users';

/** Hash de mentira para o login gastar o mesmo tempo quando o e-mail não existe. */
let hashFalso: Promise<string> | null = null;

function validar(emailBruto: string, senha: string): string {
  const email = normalizarEmail(emailBruto);
  if (!email) throw new AppError(422, 'invalid_email', 'Esse e-mail não parece certo');
  if (!senhaValida(senha)) throw new AppError(422, 'weak_password', `A senha precisa ter pelo menos ${REGRAS_CONTA.senhaMinima} caracteres`);
  return email;
}

/**
 * Cria a conta. Se já existe um usuário anônimo (token no app), e-mail e senha
 * vão para ele: pontos, preços e avaliações continuam dele. Nesse caso a versão
 * da sessão sobe: o token anônimo antigo deixa de valer e vale o que volta aqui.
 */
export async function registrar(db: Queryable, emailBruto: string, senha: string, usuarioAtual: string | null): Promise<{ user: User; versao: number }> {
  const email = validar(emailBruto, senha);
  const tomado = () => new AppError(409, 'email_taken', 'Já existe uma conta com esse e-mail. Entre com a sua senha.');
  const existe = await db.query('select 1 from users where email = $1', [email]);
  if (existe.rows.length) throw tomado();
  const hash = await hashSenha(senha);
  let id: string;
  let virouConta = false;
  if (usuarioAtual) {
    const u = await getActiveUser(db, usuarioAtual);
    const { rows } = await db.query<{ email: string | null }>('select email from users where id = $1', [u.id]);
    // anônimo vira conta; quem já tem conta cria outra do zero
    virouConta = !rows[0]?.email;
    id = virouConta ? u.id : (await createUser(db)).id;
  } else {
    id = (await createUser(db)).id;
  }
  const { rows: v } = await db
    .query<{ session_version: number }>(
      'update users set email = $2, password_hash = $3, session_version = session_version + $4 where id = $1 returning session_version',
      [id, email, hash, virouConta ? 1 : 0],
    )
    .catch((e: unknown) => {
      // dois cadastros com o mesmo e-mail ao mesmo tempo: o índice único segura
      throw (e as { code?: string }).code === '23505' ? tomado() : e;
    });
  return { user: await getActiveUser(db, id), versao: v[0]!.session_version };
}

export async function entrar(db: Queryable, emailBruto: string, senha: string): Promise<User> {
  const email = normalizarEmail(emailBruto);
  const { rows } = email
    ? await db.query<{ id: string; password_hash: string | null }>('select id, password_hash from users where email = $1', [email])
    : { rows: [] as { id: string; password_hash: string | null }[] };
  const guardado = rows[0]?.password_hash ?? (await (hashFalso ??= hashSenha('senha-que-ninguem-tem')));
  const ok = await conferirSenha(senha, guardado);
  if (!rows[0] || !ok) throw new AppError(401, 'invalid_credentials', 'E-mail ou senha não conferem');
  return getActiveUser(db, rows[0].id);
}

export async function emailDe(db: Queryable, id: string): Promise<string | null> {
  const { rows } = await db.query<{ email: string | null }>('select email from users where id = $1', [id]);
  return rows[0]?.email ?? null;
}

/* ---------- veículo (JSON do app) ---------- */

export const TAMANHO_MAXIMO_VEICULO = 32 * 1024;

export async function lerVeiculo(db: Queryable, id: string) {
  const { rows } = await db.query<{ vehicle: unknown; vehicle_updated_at: Date | null }>('select vehicle, vehicle_updated_at from users where id = $1', [id]);
  return { vehicle: rows[0]?.vehicle ?? null, updatedAt: rows[0]?.vehicle_updated_at ? new Date(rows[0].vehicle_updated_at).toISOString() : null };
}

export async function salvarVeiculo(db: Queryable, id: string, veiculo: unknown, now: Date) {
  await getActiveUser(db, id);
  if (JSON.stringify(veiculo).length > TAMANHO_MAXIMO_VEICULO) throw new AppError(413, 'vehicle_too_big', 'Configuração grande demais');
  await db.query('update users set vehicle = $2, vehicle_updated_at = $3 where id = $1', [id, JSON.stringify(veiculo), now]);
  return lerVeiculo(db, id);
}
