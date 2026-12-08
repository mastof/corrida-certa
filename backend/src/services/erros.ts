import { createHash } from 'node:crypto';
import type { Queryable } from '../db';
import { AppError } from './errors';

/*
 * Relatórios de erro que o app manda sozinho: crash (o app fechou) ou erro
 * inesperado: só o erro técnico (o print de tela saiu do app; o servidor não guarda
 * mais nenhum). Ficam 90 dias.
 */

export const REGRAS_ERROS = {
  printMaximoBytes: 600 * 1024,
  pilhaMaxima: 16_000,
  diasGuardados: 90,
} as const;

export interface RelatorioEntrada {
  kind: 'crash' | 'erro';
  exception: string;
  message?: string | null;
  stack?: string | null;
  screen?: string | null;
  appVersion?: string | null;
  android?: string | null;
  device?: string | null;
  happenedAt?: string | null;
  context?: Record<string, unknown> | null;
  /** JPEG ou PNG em base64. */
  screenshot?: string | null;
}

/**
 * Mesmo erro = mesma exceção e as mesmas 3 primeiras linhas do código do app
 * na pilha (sem os números de linha, que mudam de versão para versão).
 */
export function impressaoDigital(exception: string, stack: string | null | undefined): string {
  const linhas = (stack ?? '')
    .split('\n')
    .map((l) => l.trim())
    .filter((l) => l.startsWith('at app.corridacerta'))
    .slice(0, 3)
    .map((l) => l.replace(/:\d+\)/, ')'));
  return createHash('sha1').update([exception, ...linhas].join('|')).digest('hex').slice(0, 16);
}

function lerPrint(base64: string | null | undefined): { data: Buffer; mime: string } | null {
  if (!base64) return null;
  const data = Buffer.from(base64, 'base64');
  if (!data.length) return null;
  if (data.length > REGRAS_ERROS.printMaximoBytes) throw new AppError(413, 'screenshot_too_big', 'Print grande demais');
  const jpeg = data[0] === 0xff && data[1] === 0xd8;
  const png = data[0] === 0x89 && data[1] === 0x50;
  if (!jpeg && !png) throw new AppError(415, 'screenshot_type', 'O print precisa ser JPEG ou PNG');
  return { data, mime: jpeg ? 'image/jpeg' : 'image/png' };
}

const cortar = (s: string | null | undefined, n: number) => (s ? fatiar(s, n) : null);

/** Corta sem partir um emoji ao meio (meio emoji vira JSON que o Postgres recusa). */
const fatiar = (s: string, n: number) => {
  if (s.length <= n) return s;
  const c = s.charCodeAt(n - 1);
  return s.slice(0, c >= 0xd800 && c <= 0xdbff ? n - 1 : n);
};

/**
 * Contexto do erro limitado antes de virar JSON (cortar o texto do JSON pela
 * metade daria JSON inválido): até 40 chaves, valor de até 500 letras. Se
 * ainda passar de 8000, guarda só { truncated: true }.
 */
export function limitarContexto(ctx: Record<string, unknown> | null | undefined): string | null {
  if (!ctx) return null;
  const out: Record<string, string | number | boolean | null> = {};
  for (const [k, v] of Object.entries(ctx).slice(0, 40)) {
    let valor: string | number | boolean | null;
    if (v === null || typeof v === 'boolean' || (typeof v === 'number' && Number.isFinite(v))) valor = v;
    else if (typeof v === 'string') valor = fatiar(v, 500);
    else {
      try {
        valor = fatiar(String(JSON.stringify(v)), 500);
      } catch {
        valor = '?';
      }
    }
    out[fatiar(k, 100)] = valor;
  }
  const json = JSON.stringify(out);
  return json.length <= 8000 ? json : JSON.stringify({ truncated: true });
}

export async function guardarRelatorio(db: Queryable, userId: string | null, r: RelatorioEntrada, agora: Date): Promise<{ id: number }> {
  const print = lerPrint(r.screenshot);
  const quando = r.happenedAt && !Number.isNaN(Date.parse(r.happenedAt)) ? new Date(r.happenedAt) : null;
  const { rows } = await db.query<{ id: number }>(
    `insert into error_reports (user_id, received_at, happened_at, fingerprint, kind, exception, message, stack, screen, app_version, android, device, context, screenshot, screenshot_mime)
     values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15) returning id`,
    [
      userId, agora, quando, impressaoDigital(r.exception, r.stack), r.kind,
      cortar(r.exception, 300), cortar(r.message, 2000), cortar(r.stack, REGRAS_ERROS.pilhaMaxima),
      cortar(r.screen, 120), cortar(r.appVersion, 40), cortar(r.android, 40), cortar(r.device, 120),
      limitarContexto(r.context), print?.data ?? null, print?.mime ?? null,
    ],
  );
  return { id: Number(rows[0]!.id) };
}

export type SituacaoErro = 'abertos' | 'resolvidos' | 'todos';

/** Um erro por linha (agrupado), do mais recente para o mais antigo. */
export async function listarErros(db: Queryable, situacao: SituacaoErro, busca: string | null) {
  // uma ocorrência nova depois de resolvido reabre o erro (voltou a acontecer)
  const filtro = situacao === 'abertos' ? 'bool_or(resolved_at is null)' : situacao === 'resolvidos' ? 'not bool_or(resolved_at is null)' : 'true';
  const { rows } = await db.query(
    `select fingerprint, max(id) as ultimo_id, min(received_at) as primeira, max(received_at) as ultima, count(*)::int as ocorrencias,
            count(distinct user_id)::int as pessoas, bool_or(kind = 'crash') as crash, max(exception) as exception, max(message) as message,
            max(screen) as screen, max(app_version) as versao, not bool_or(resolved_at is null) as resolvido, bool_or(screenshot is not null) as tem_print
       from error_reports
      where ($1::text is null or exception ilike $1 or message ilike $1 or screen ilike $1)
      group by fingerprint having ${filtro}
      order by max(received_at) desc limit 200`,
    [busca ? `%${busca}%` : null],
  );
  return rows.map((r: Record<string, unknown>) => ({ ...r, ultimo_id: Number(r.ultimo_id) }));
}

export async function lerErro(db: Queryable, id: number) {
  const { rows } = await db.query(
    `select e.id, e.user_id, u.email, e.received_at, e.happened_at, e.fingerprint, e.kind, e.exception, e.message, e.stack, e.screen,
            e.app_version, e.android, e.device, e.context, e.screenshot is not null as tem_print, e.resolved_at, e.resolved_by
       from error_reports e left join users u on u.id = e.user_id where e.id = $1`,
    [id],
  );
  if (!rows[0]) throw new AppError(404, 'not_found', 'Erro não encontrado');
  const outras = await db.query(
    `select id, received_at, app_version, device, screen, screenshot is not null as tem_print from error_reports
      where fingerprint = $1 order by received_at desc limit 50`,
    [rows[0].fingerprint],
  );
  return { ...rows[0], id: Number(rows[0].id), ocorrencias: outras.rows.map((o: Record<string, unknown>) => ({ ...o, id: Number(o.id) })) };
}

export async function lerPrintDoErro(db: Queryable, id: number) {
  const { rows } = await db.query<{ screenshot: Uint8Array | null; screenshot_mime: string | null }>(
    'select screenshot, screenshot_mime from error_reports where id = $1',
    [id],
  );
  if (!rows[0]?.screenshot) throw new AppError(404, 'not_found', 'Sem print');
  return { data: Buffer.from(rows[0].screenshot), mime: rows[0].screenshot_mime ?? 'image/jpeg' };
}

/** Resolve (ou reabre) todas as ocorrências do mesmo erro. */
export async function marcarResolvido(db: Queryable, fingerprint: string, resolvido: boolean, quem: string, agora: Date): Promise<number> {
  const { rows } = await db.query(
    resolvido
      ? 'update error_reports set resolved_at = $2, resolved_by = $3 where fingerprint = $1 and resolved_at is null returning id'
      : 'update error_reports set resolved_at = null, resolved_by = null where fingerprint = $1 returning id',
    resolvido ? [fingerprint, agora, quem] : [fingerprint],
  );
  return rows.length;
}

export async function apagarErro(db: Queryable, fingerprint: string): Promise<number> {
  const { rows } = await db.query('delete from error_reports where fingerprint = $1 returning id', [fingerprint]);
  return rows.length;
}

/** Limpa o que passou de 90 dias (roda junto com o job de expirar). */
export async function limparErrosAntigos(db: Queryable, agora: Date): Promise<number> {
  const corte = new Date(agora.getTime() - REGRAS_ERROS.diasGuardados * 86_400_000);
  const { rows } = await db.query('delete from error_reports where received_at < $1 returning id', [corte]);
  return rows.length;
}
