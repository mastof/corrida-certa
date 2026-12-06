import { mkdirSync, readFileSync, readdirSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import pg from 'pg';

/** Interface mínima comum a node-postgres e PGlite. */
export interface Queryable {
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  query<T = any>(sql: string, params?: unknown[]): Promise<{ rows: T[] }>;
  /** Executa SQL com vários comandos e sem parâmetros (migrações). */
  exec(sql: string): Promise<void>;
}

export interface Db extends Queryable {
  transaction<T>(fn: (tx: Queryable) => Promise<T>): Promise<T>;
  close(): Promise<void>;
}

type PgLike = Pick<pg.Pool | pg.PoolClient, 'query'>;
const pgQuery =
  (c: PgLike): Queryable['query'] =>
  async <T>(sql: string, params?: unknown[]) =>
    (await c.query(sql, params)) as unknown as { rows: T[] };

export function createPgDb(connectionString: string): Db {
  const pool = new pg.Pool({ connectionString });
  return {
    query: pgQuery(pool),
    exec: async (sql) => {
      await pool.query(sql);
    },
    async transaction(fn) {
      const client = await pool.connect();
      try {
        await client.query('begin');
        const result = await fn({
          query: pgQuery(client),
          exec: async (sql) => {
            await client.query(sql);
          },
        });
        await client.query('commit');
        return result;
      } catch (err) {
        await client.query('rollback');
        throw err;
      } finally {
        client.release();
      }
    },
    close: () => pool.end(),
  };
}

/**
 * Postgres embutido (WASM), sem Docker. `dataDir` undefined = só em memória.
 * Bom para desenvolvimento e testes; em produção use Postgres de verdade.
 */
export async function createPgliteDb(dataDir?: string): Promise<Db> {
  const { PGlite } = await import('@electric-sql/pglite');
  // O PGlite não cria as pastas-mãe (ex.: ".data/" de "./.data/pglite").
  if (dataDir) mkdirSync(dataDir, { recursive: true });
  const lite = new PGlite(dataDir);
  type LiteLike = Pick<InstanceType<typeof PGlite>, 'query' | 'exec'>;
  const wrap = (q: LiteLike): Queryable => ({
    query: (sql, params) => q.query(sql, params as unknown[]),
    exec: async (sql) => {
      await q.exec(sql);
    },
  });
  return {
    ...wrap(lite),
    transaction: (fn) => lite.transaction((tx) => fn(wrap(tx))),
    close: () => lite.close(),
  };
}

/** `postgres://...` usa node-postgres; `pglite:` / `pglite:./pasta` usa PGlite. */
export async function connect(databaseUrl: string): Promise<Db> {
  if (databaseUrl.startsWith('pglite:')) {
    const dir = databaseUrl.slice('pglite:'.length).replace(/^\/\//, '');
    return createPgliteDb(dir || undefined);
  }
  return createPgDb(databaseUrl);
}

const MIGRATIONS_DIR = fileURLToPath(new URL('../../migrations', import.meta.url));

export async function migrate(db: Db, dir = MIGRATIONS_DIR): Promise<string[]> {
  await db.exec(
    'create table if not exists schema_migrations (name text primary key, applied_at timestamptz not null default now())',
  );
  const done = new Set(
    (await db.query<{ name: string }>('select name from schema_migrations')).rows.map((r) => r.name),
  );
  const applied: string[] = [];
  for (const file of readdirSync(dir).filter((f) => f.endsWith('.sql')).sort()) {
    if (done.has(file)) continue;
    const sql = readFileSync(join(dir, file), 'utf8');
    await db.transaction(async (tx) => {
      await tx.exec(sql);
      await tx.query('insert into schema_migrations (name) values ($1)', [file]);
    });
    applied.push(file);
  }
  return applied;
}
