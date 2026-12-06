import { createHash, randomBytes } from 'node:crypto';
import type { Queryable } from '../db';
import { conferirSenha, hashSenha, normalizarEmail } from '../domain/conta';
import { passoDoCodigo } from '../domain/totp';
import { receitaLiquidaMensal, recalcularPro } from './assinatura';
import { AppError } from './errors';

/*
 * Painel de administração (dono do Corrida Certa). Login separado do dos
 * motoristas, sessão de 12 h, senha de 12+ caracteres e 2FA obrigatório.
 * Das contas, só vê dados cadastrais e contagens: nunca valores de corrida,
 * custo do veículo ou localização.
 */

export const REGRAS_ADMIN = { senhaMinima: 12, horasSessao: 12 } as const;

export interface Admin {
  id: number;
  email: string;
  name: string;
  must_change_password: boolean;
  tem_2fa: boolean;
}

export const sha = (s: string) => createHash('sha256').update(s).digest('hex');

/** Senha provisória legível (sem 0/O, 1/l): 16 caracteres. */
export function senhaProvisoria(): string {
  const letras = 'abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  return Array.from(randomBytes(16), (b) => letras[b % letras.length]).join('');
}

const senhaAdminValida = (s: string) => s.length >= REGRAS_ADMIN.senhaMinima && s.length <= 200;

export async function registrarAcao(db: Queryable, admin: { id: number; name: string } | null, acao: string, userId: string | null, detalhes: string | null, ip: string, agora: Date) {
  await db.query('insert into admin_log (admin_id, admin_name, action, user_id, details, ip, created_at) values ($1, $2, $3, $4, $5, $6, $7)', [
    admin?.id ?? null, admin?.name ?? null, acao, userId, detalhes ? detalhes.slice(0, 1000) : null, ip.slice(0, 60), agora,
  ]);
}

/* ---------------- administradores ---------------- */

/** Cria (ou, se já existe, gera senha provisória nova). Devolve a senha para mostrar uma vez. */
export async function criarAdmin(db: Queryable, emailBruto: string, nome: string, agora: Date): Promise<{ id: number; senha: string; novo: boolean }> {
  const email = normalizarEmail(emailBruto);
  if (!email) throw new AppError(422, 'invalid_email', 'E-mail inválido');
  const n = nome.trim().slice(0, 80);
  if (n.length < 2) throw new AppError(422, 'invalid_name', 'Nome muito curto');
  const senha = senhaProvisoria();
  const hash = await hashSenha(senha);
  const existe = await db.query<{ id: number }>('select id from admins where email = $1', [email]);
  if (existe.rows[0]) {
    await db.query('update admins set password_hash = $2, must_change_password = true, active = true where id = $1', [existe.rows[0].id, hash]);
    await db.query('delete from admin_sessions where admin_id = $1', [existe.rows[0].id]);
    return { id: existe.rows[0].id, senha, novo: false };
  }
  const { rows } = await db.query<{ id: number }>(
    'insert into admins (email, name, password_hash, must_change_password, created_at) values ($1, $2, $3, true, $4) returning id',
    [email, n, hash, agora],
  );
  return { id: rows[0]!.id, senha, novo: true };
}

let hashFalso: Promise<string> | null = null;

/**
 * Confere e-mail, senha e (quando já configurado) o código do 2FA. Devolve o
 * token da sessão (vai no cookie) e o administrador.
 */
export async function entrarAdmin(db: Queryable, emailBruto: string, senha: string, codigo: string | null, ip: string, agora: Date) {
  const email = normalizarEmail(emailBruto) ?? '';
  const { rows } = await db.query<{ id: number; name: string; password_hash: string; totp_secret: string | null; active: boolean }>(
    'select id, name, password_hash, totp_secret, active from admins where email = $1',
    [email],
  );
  const a = rows[0];
  const ok = await conferirSenha(senha, a?.password_hash ?? (await (hashFalso ??= hashSenha('ninguem-tem-esta-senha'))));
  if (!a || !ok || !a.active) {
    await registrarAcao(db, null, 'login_falhou', null, `e-mail: ${email || '(vazio)'}`, ip, agora);
    throw new AppError(401, 'invalid_credentials', 'E-mail ou senha não conferem');
  }
  if (a.totp_secret) {
    if (!codigo) throw new AppError(401, 'code_required', 'Digite o código do aplicativo de autenticação', { pedirCodigo: true });
    const passo = passoDoCodigo(a.totp_secret, codigo, agora);
    // o mesmo código (ou um mais velho que o último usado) não entra de novo
    const { rows: usado } = passo === null ? { rows: [] } : await db.query(
      'update admins set totp_last_step = $2 where id = $1 and (totp_last_step is null or totp_last_step < $2) returning id',
      [a.id, passo],
    );
    if (!usado[0]) {
      await registrarAcao(db, { id: a.id, name: a.name }, 'login_falhou', null, passo === null ? 'código 2FA errado' : 'código 2FA repetido', ip, agora);
      throw new AppError(401, 'invalid_code', 'Código errado ou vencido', { pedirCodigo: true });
    }
  }
  const token = randomBytes(32).toString('base64url');
  await db.query('insert into admin_sessions (id, admin_id, created_at, expires_at, ip) values ($1, $2, $3, $4, $5)', [
    sha(token), a.id, agora, new Date(agora.getTime() + REGRAS_ADMIN.horasSessao * 3_600_000), ip.slice(0, 60),
  ]);
  await db.query('update admins set last_login_at = $2 where id = $1', [a.id, agora]);
  await db.query('delete from admin_sessions where expires_at < $1', [agora]);
  await registrarAcao(db, { id: a.id, name: a.name }, 'login', null, null, ip, agora);
  return { token, adminId: a.id };
}

export async function adminDaSessao(db: Queryable, token: string | undefined, agora: Date): Promise<Admin | null> {
  if (!token || token.length > 100) return null;
  const { rows } = await db.query<Admin>(
    `select a.id, a.email, a.name, a.must_change_password, a.totp_secret is not null as tem_2fa
       from admin_sessions s join admins a on a.id = s.admin_id
      where s.id = $1 and s.expires_at > $2 and a.active`,
    [sha(token), agora],
  );
  return rows[0] ?? null;
}

export async function sairAdmin(db: Queryable, token: string | undefined) {
  if (token) await db.query('delete from admin_sessions where id = $1', [sha(token)]);
}

export async function trocarSenhaAdmin(db: Queryable, adminId: number, atual: string, nova: string, tokenAtual: string) {
  if (!senhaAdminValida(nova)) throw new AppError(422, 'weak_password', `A senha precisa ter pelo menos ${REGRAS_ADMIN.senhaMinima} caracteres`);
  const { rows } = await db.query<{ password_hash: string }>('select password_hash from admins where id = $1', [adminId]);
  if (!rows[0] || !(await conferirSenha(atual, rows[0].password_hash))) throw new AppError(401, 'invalid_credentials', 'A senha atual não confere');
  if (atual === nova) throw new AppError(422, 'same_password', 'A senha nova precisa ser diferente da provisória');
  await db.query('update admins set password_hash = $2, must_change_password = false where id = $1', [adminId, await hashSenha(nova)]);
  // derruba as outras sessões
  await db.query('delete from admin_sessions where admin_id = $1 and id <> $2', [adminId, sha(tokenAtual)]);
}

export async function ativar2fa(db: Queryable, adminId: number, segredo: string, codigo: string, agora: Date) {
  const passo = passoDoCodigo(segredo, codigo, agora);
  if (passo === null) throw new AppError(422, 'invalid_code', 'Código errado. Confira o horário do celular e tente de novo.');
  await db.query('update admins set totp_secret = $2, totp_last_step = $3 where id = $1', [adminId, segredo, passo]);
}

export async function listarAdmins(db: Queryable) {
  const { rows } = await db.query(
    'select id, email, name, active, must_change_password, totp_secret is not null as tem_2fa, created_at, last_login_at from admins order by id',
  );
  return rows;
}

export async function definirAdminAtivo(db: Queryable, id: number, ativo: boolean, quem: number) {
  if (id === quem && !ativo) throw new AppError(422, 'self', 'Você não pode desativar a si mesmo');
  if (!ativo) {
    const { rows } = await db.query<{ n: number }>('select count(*)::int as n from admins where active and id <> $1', [id]);
    if (!rows[0]?.n) throw new AppError(422, 'last_admin', 'Precisa sobrar pelo menos um administrador ativo');
  }
  await db.query('update admins set active = $2 where id = $1', [id, ativo]);
  if (!ativo) await db.query('delete from admin_sessions where admin_id = $1', [id]);
}

/** Tira o 2FA (perdeu o celular): no próximo login, configura de novo. */
export async function zerar2fa(db: Queryable, id: number) {
  await db.query('update admins set totp_secret = null, totp_last_step = null where id = $1', [id]);
  await db.query('delete from admin_sessions where admin_id = $1', [id]);
}

export async function lerRegistro(db: Queryable, limite = 300, userId: string | null = null) {
  const { rows } = await db.query(
    `select l.id, l.admin_name, l.action, l.user_id, u.email, l.details, l.ip, l.created_at
       from admin_log l left join users u on u.id = l.user_id
      where ($2::uuid is null or l.user_id = $2) order by l.id desc limit $1`,
    [limite, userId],
  );
  return rows.map((r: Record<string, unknown>) => ({ ...r, id: Number(r.id) }));
}

/* ---------------- painel ---------------- */

export async function resumoDoPainel(db: Queryable, agora: Date) {
  const dia = 86_400_000;
  const d7 = new Date(agora.getTime() - 7 * dia);
  const d30 = new Date(agora.getTime() - 30 * dia);
  const h24 = new Date(agora.getTime() - dia);
  const um = async (sql: string, p: unknown[] = []) => Number((await db.query<{ n: number }>(sql, p)).rows[0]?.n ?? 0);
  const totais = {
    contas: await um('select count(*)::int as n from users where email is not null'),
    anonimos: await um('select count(*)::int as n from users where email is null'),
    novas7: await um('select count(*)::int as n from users where email is not null and created_at >= $1', [d7]),
    novas30: await um('select count(*)::int as n from users where email is not null and created_at >= $1', [d30]),
    ativas7: await um('select count(*)::int as n from users where last_seen_at >= $1', [d7]),
    pro: await um('select count(*)::int as n from users where pro_until > $1', [agora]),
    proCortesia: await um("select count(*)::int as n from users where pro_until > $1 and pro_source = 'cortesia'", [agora]),
    bloqueadas: await um('select count(*)::int as n from users where banned'),
    corridas7: await um('select count(*)::int as n from rides where created_at >= $1 and deleted_at is null', [d7]),
    precos7: await um("select count(*)::int as n from contributions where kind = 'price' and created_at >= $1", [d7]),
    denuncias: await um('select count(distinct r.id)::int as n from reviews r join review_reports rr on rr.review_id = r.id where not r.hidden'),
    errosAbertos: await um('select count(*)::int as n from (select fingerprint from error_reports group by fingerprint having bool_or(resolved_at is null)) x'),
    erros24: await um('select count(*)::int as n from error_reports where received_at >= $1', [h24]),
    crashes24: await um("select count(*)::int as n from error_reports where received_at >= $1 and kind = 'crash'", [h24]),
  };
  const serie = async (sql: string) =>
    (await db.query<{ dia: string; n: number }>(sql, [d30])).rows.map((r) => ({ dia: String(r.dia), n: Number(r.n) }));
  const novasPorDia = await serie(
    "select to_char(created_at at time zone 'America/Sao_Paulo', 'YYYY-MM-DD') as dia, count(*)::int as n from users where email is not null and created_at >= $1 group by dia order by dia",
  );
  const errosPorDia = await serie(
    "select to_char(received_at at time zone 'America/Sao_Paulo', 'YYYY-MM-DD') as dia, count(*)::int as n from error_reports where received_at >= $1 group by dia order by dia",
  );
  const recentes = (
    await db.query('select id, email, name, created_at from users where email is not null order by created_at desc limit 6')
  ).rows;
  return { totais, receita: await receitaLiquidaMensal(db, agora), novasPorDia, errosPorDia, recentes };
}

/* ---------------- contas ---------------- */

const COLUNAS_CONTA = `u.id, u.email, u.name, u.reputation, u.banned, u.created_at, u.last_seen_at, u.pro_until, u.pro_source, u.cortesia_until,
  (select count(*)::int from rides r where r.user_id = u.id and r.deleted_at is null) as corridas,
  (select count(*)::int from contributions c where c.user_id = u.id) as contribuicoes,
  (select count(*)::int from reviews v where v.user_id = u.id) as avaliacoes`;

export type FiltroConta = 'todas' | 'pro' | 'bloqueadas' | 'ativas' | 'anonimas';

export async function listarContas(db: Queryable, busca: string | null, filtro: FiltroConta, agora: Date) {
  const condicoes: string[] = [];
  const p: unknown[] = [];
  if (busca) {
    p.push(`%${busca.trim().toLowerCase()}%`);
    condicoes.push(`(lower(coalesce(u.email, '')) like $${p.length} or lower(coalesce(u.name, '')) like $${p.length} or u.id::text like $${p.length})`);
  }
  if (filtro === 'pro') { p.push(agora); condicoes.push(`u.pro_until > $${p.length}`); }
  if (filtro === 'bloqueadas') condicoes.push('u.banned');
  if (filtro === 'anonimas') condicoes.push('u.email is null');
  if (filtro === 'ativas') { p.push(new Date(agora.getTime() - 7 * 86_400_000)); condicoes.push(`u.last_seen_at >= $${p.length}`); }
  if (filtro !== 'anonimas' && !busca) condicoes.push('u.email is not null');
  const where = condicoes.length ? `where ${condicoes.join(' and ')}` : '';
  const { rows } = await db.query(`select ${COLUNAS_CONTA} from users u ${where} order by u.created_at desc limit 300`, p);
  return rows;
}

export async function lerConta(db: Queryable, id: string, agora: Date) {
  const { rows } = await db.query(
    `select ${COLUNAS_CONTA}, u.admin_note, u.session_version,
       (select count(*)::int from rides r where r.user_id = u.id and r.deleted_at is null and r.created_at >= $2) as corridas30,
       (select max(r.created_at) from rides r where r.user_id = u.id) as ultima_corrida,
       (select count(*)::int from error_reports e where e.user_id = u.id) as erros
     from users u where u.id = $1`,
    [id, new Date(agora.getTime() - 30 * 86_400_000)],
  );
  if (!rows[0]) throw new AppError(404, 'not_found', 'Conta não encontrada');
  return { ...rows[0], registro: await lerRegistro(db, 50, id) };
}

/**
 * Pro por cortesia: soma dias a partir de hoje (ou do fim do Pro atual). dias = 0 tira a cortesia.
 * Fica na própria coluna: a assinatura da Play não apaga a cortesia, e tirar a cortesia não mexe na Play.
 */
export async function darProCortesia(db: Queryable, id: string, dias: number, agora: Date) {
  const { rows } = await db.query<{ pro_until: Date | null; cortesia_until: Date | null }>('select pro_until, cortesia_until from users where id = $1', [id]);
  if (!rows[0]) throw new AppError(404, 'not_found', 'Conta não encontrada');
  if (dias <= 0) {
    await db.query('update users set cortesia_until = null where id = $1', [id]);
  } else {
    const fins = [agora, rows[0].pro_until, rows[0].cortesia_until].filter((d): d is Date => !!d).map((d) => new Date(d).getTime());
    await db.query('update users set cortesia_until = $2 where id = $1', [id, new Date(Math.max(...fins) + dias * 86_400_000)]);
  }
  await recalcularPro(db, id);
}

/** Bloquear derruba as sessões do app (a versão da sessão muda). */
export async function bloquearConta(db: Queryable, id: string, bloquear: boolean) {
  await db.query(
    bloquear ? 'update users set banned = true, session_version = session_version + 1 where id = $1' : 'update users set banned = false where id = $1',
    [id],
  );
}

export async function anotarConta(db: Queryable, id: string, nota: string | null) {
  await db.query('update users set admin_note = $2 where id = $1', [id, nota?.trim() ? nota.trim().slice(0, 2000) : null]);
}

/**
 * Excluir: apaga e-mail, senha, nome, foto, veículo, corridas, relatórios de
 * erro (com os prints), assinaturas (a pessoa pode ligar a compra a outra
 * conta) e o lugar de onde informou, e bloqueia. Preços e avaliações ficam,
 * sem nome (são da comunidade).
 */
export async function excluirConta(db: Queryable, id: string, confirmacao: string) {
  const { rows } = await db.query<{ email: string | null }>('select email from users where id = $1', [id]);
  if (!rows[0]) throw new AppError(404, 'not_found', 'Conta não encontrada');
  const esperado = rows[0].email ?? id;
  if (confirmacao.trim().toLowerCase() !== esperado.toLowerCase()) throw new AppError(422, 'confirm', 'Digite o e-mail da conta para confirmar');
  await db.query('delete from rides where user_id = $1', [id]);
  await db.query('delete from user_photos where user_id = $1', [id]);
  await db.query('delete from password_resets where user_id = $1', [id]);
  await db.query('delete from error_reports where user_id = $1', [id]);
  await db.query('delete from subscriptions where user_id = $1', [id]);
  await db.query('update contributions set reporter_lat = null, reporter_lng = null where user_id = $1', [id]);
  await db.query(
    `update users set email = null, password_hash = null, name = null, photo_updated_at = null, vehicle = null, vehicle_updated_at = null,
       admin_note = null, pro_until = null, pro_source = null, cortesia_until = null, banned = true, session_version = session_version + 1 where id = $1`,
    [id],
  );
  return esperado;
}

/* ---------------- moderação ---------------- */

export async function listarDenuncias(db: Queryable, incluirOcultas: boolean) {
  const { rows } = await db.query(
    `select r.id, r.rating, r.comment, r.tags, r.hidden, r.created_at, s.name as posto, s.municipality as cidade,
            u.id as autor_id, u.name as autor, u.email as autor_email, count(rr.user_id)::int as denuncias, max(rr.created_at) as ultima_denuncia
       from reviews r join review_reports rr on rr.review_id = r.id join stations s on s.id = r.station_id join users u on u.id = r.user_id
      where ($1 or not r.hidden)
      group by r.id, s.name, s.municipality, u.id order by max(rr.created_at) desc limit 200`,
    [incluirOcultas],
  );
  return rows;
}

/** Ocultar some com o comentário (mesmo se o autor refizer); manter apaga as denúncias e mostra de novo. */
export async function moderarAvaliacao(db: Queryable, id: number, ocultar: boolean) {
  const { rows } = await db.query('update reviews set hidden = $2, hidden_by_admin = $2 where id = $1 returning id', [id, ocultar]);
  if (!rows[0]) throw new AppError(404, 'not_found', 'Avaliação não encontrada');
  if (!ocultar) await db.query('delete from review_reports where review_id = $1', [id]);
}
