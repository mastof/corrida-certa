import type { Queryable } from '../db';
import { reverificarAssinaturas, type VerificadorPlay } from '../services/assinatura';
import { expireContributions } from '../services/contributions';
import { limparErrosAntigos } from '../services/erros';

/*
 * Tarefas que rodam dentro do servidor. Com PGlite só um processo abre o
 * banco, então `pnpm job:expire` não roda com a API no ar: a expiração das
 * pendências e a limpeza dos erros com mais de 90 dias rodam aqui, de hora em
 * hora. A reverificação das assinaturas da Play (reembolso, revogação) roda
 * uma vez por dia, só com a Play configurada.
 */

const HORA = 3_600_000;

/**
 * Jobs de linha de comando com PGlite: só um processo pode abrir a pasta do
 * banco, e com o servidor no ar o job abriria junto (pode corromper). Recusa,
 * explicando, a não ser com FORCAR=1 (servidor parado). null = pode rodar.
 */
export function recusaPglite(databaseUrl: string, env: NodeJS.ProcessEnv = process.env): string | null {
  if (!databaseUrl.startsWith('pglite:') || env.FORCAR === '1') return null;
  const pasta = databaseUrl.slice('pglite:'.length).replace(/^\/\//, '') || '(memória)';
  return [
    `O banco é PGlite (${pasta}): só um processo pode abrir essa pasta de cada vez.`,
    'Se o servidor (pnpm dev / pnpm start) estiver no ar, este job abriria o mesmo banco junto e poderia corrompê-lo.',
    'A expiração das pendências e a limpeza dos erros com mais de 90 dias já rodam dentro do servidor, de hora em hora.',
    'Para rodar mesmo assim: PARE o servidor e rode de novo com FORCAR=1 (PowerShell: $env:FORCAR=1; pnpm job:weekly).',
  ].join('\n');
}

/** Expira pendências e apaga erros com mais de 90 dias. */
export async function tarefaDeHora(db: Queryable, agora: Date) {
  return { expiradas: await expireContributions(db, agora), errosApagados: await limparErrosAntigos(db, agora) };
}

export function agendarTarefas(o: { db: Queryable; play?: VerificadorPlay; log: (m: string) => void; clock?: () => Date }): () => void {
  const clock = o.clock ?? (() => new Date());
  let rodando = false;
  const uma = (nome: string, fn: () => Promise<unknown>) => async () => {
    if (rodando) return; // uma de cada vez (o PGlite é um processo só)
    rodando = true;
    try {
      const r = await fn();
      o.log(`${nome}: ${JSON.stringify(r)}`);
    } catch (e) {
      o.log(`${nome} FALHOU: ${(e as Error).message}`);
    } finally {
      rodando = false;
    }
  };
  const hora = uma('Tarefa de hora (expirar e limpar erros)', () => tarefaDeHora(o.db, clock()));
  const play = o.play;
  const dia = play ? uma('Reverificação das assinaturas', () => reverificarAssinaturas(o.db, play, clock(), o.log)) : null;

  // timers "unref": não seguram o processo aberto
  const timers = [setTimeout(hora, 60_000), setInterval(hora, HORA)];
  if (dia) timers.push(setTimeout(dia, 10 * 60_000), setInterval(dia, 24 * HORA));
  for (const t of timers) t.unref();
  return () => {
    for (const t of timers) clearTimeout(t);
  };
}
