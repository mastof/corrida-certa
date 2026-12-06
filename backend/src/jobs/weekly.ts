import type { Db } from '../db';
import { ANP_URLS, importAnpPrices, importAnpRegistry } from '../importers/anp';
import { importGoogleAreas, type PlacesClient } from '../importers/google';
import { importOsmAreas, type OverpassClient } from '../importers/osm';
import { expireContributions } from '../services/contributions';
import { aplicarInatividade } from '../services/inatividade';

export interface WeeklyOptions {
  now: Date;
  registrySource?: string;
  priceSources?: readonly string[];
  places?: PlacesClient;
  /** OpenStreetMap (grátis): localização dos postos nas áreas cadastradas. */
  osm?: OverpassClient;
  osmPausaMs?: number;
  googleMaxRequests: number;
  log?: (msg: string) => void;
}

/** Registra início/fim/erro de cada etapa em `import_runs`. */
async function tracked<T>(db: Db, job: string, now: Date, fn: () => Promise<T>): Promise<T> {
  const { rows } = await db.query<{ id: number }>('insert into import_runs (job, started_at) values ($1, $2) returning id', [job, now]);
  const id = rows[0]!.id;
  try {
    const stats = await fn();
    await db.query('update import_runs set finished_at = $2, stats = $3 where id = $1', [id, new Date(), JSON.stringify(stats)]);
    return stats;
  } catch (err) {
    await db.query('update import_runs set finished_at = $2, error = $3 where id = $1', [id, new Date(), String(err)]);
    throw err;
  }
}

/** Atualização semanal: cadastro ANP -> preços ANP -> OSM -> Google Places -> expira pendências -> pontos por inatividade. */
export async function runWeekly(db: Db, o: WeeklyOptions) {
  const log = o.log ?? (() => {});
  const result: Record<string, unknown> = {};

  result.anpRegistry = await tracked(db, 'anp_registry', o.now, () =>
    db.transaction((tx) => importAnpRegistry(tx, o.registrySource ?? ANP_URLS.registry, o.now)),
  );
  log(`ANP cadastro: ${JSON.stringify(result.anpRegistry)}`);

  result.anpPrices = await tracked(db, 'anp_prices', o.now, () =>
    db.transaction((tx) => importAnpPrices(tx, o.priceSources ?? ANP_URLS.prices, o.now)),
  );
  log(`ANP preços: ${JSON.stringify(result.anpPrices)}`);

  // Fontes externas opcionais: uma falha fica registrada em import_runs e o job segue.
  if (o.osm) {
    try {
      result.osm = await tracked(db, 'osm', o.now, () => importOsmAreas(db, o.osm!, { now: o.now, pausaMs: o.osmPausaMs }));
      log(`OpenStreetMap: ${JSON.stringify(result.osm)}`);
    } catch (err) {
      result.osm = { erro: String(err) };
      log(`OpenStreetMap: FALHOU (${String(err).slice(0, 160)}); seguindo`);
    }
  }

  if (o.places) {
    try {
      result.google = await tracked(db, 'google_places', o.now, () =>
        importGoogleAreas(db, o.places!, { maxRequests: o.googleMaxRequests, now: o.now }),
      );
      log(`Google Places: ${JSON.stringify(result.google)}`);
    } catch (err) {
      result.google = { erro: String(err) };
      log(`Google Places: FALHOU (${String(err).slice(0, 160)}); seguindo`);
    }
  } else {
    log('Google Places: pulado (sem GOOGLE_MAPS_API_KEY)');
  }

  result.expired = await expireContributions(db, o.now);
  log(`Contribuições expiradas: ${result.expired}`);

  result.inatividade = await tracked(db, 'inatividade', o.now, () => aplicarInatividade(db, o.now));
  log(`Inatividade: ${JSON.stringify(result.inatividade)}`);
  return result;
}
