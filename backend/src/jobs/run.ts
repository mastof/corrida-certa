import { loadConfig, loadDotEnv } from '../config';
import { connect, migrate } from '../db';
import { createPlacesClient } from '../importers/google';
import { createOverpassClient, importOsmAreas, importOsmBrasil } from '../importers/osm';
import { reconciliarPorCidade } from '../importers/reconciliar';
import { createNominatim, geocodificarPostos } from '../importers/geocodificar';
import { aplicarInatividade } from '../services/inatividade';
import { criarAdmin } from '../services/admin';
import { runWeekly } from './weekly';
import { recusaPglite, tarefaDeHora } from './tarefas';

/**
 * Uso:
 *   pnpm migrate
 *   pnpm job:weekly            (agende 1x por semana, ex.: segunda 05:00)
 *   pnpm job:osm               (só a localização dos postos pelo OpenStreetMap, nas áreas cadastradas)
 *   pnpm job:osm-brasil [UF...] (localização de todos os postos do Brasil, por estado; rode 1x por mês)
 *   pnpm job:ligar-postos      (liga posto do OSM sem preço ao da ANP sem lugar, por cidade + bandeira + nome/rua)
 *   pnpm job:enderecos [limite] (lugar pelo endereço, Nominatim, 1 por segundo, para os postos da ANP com preço e sem lugar)
 *   pnpm job:expire            (com Postgres, de hora em hora; o servidor também já faz isso sozinho)
 *   pnpm job:inatividade       (só a perda de pontos de quem está parado; já roda no weekly)
 *   pnpm area:add "Centro SP" -23.5505 -46.6333 3000
 *   pnpm criar-admin email@exemplo.com "Nome"   (de novo = senha provisória nova)
 *
 * Com PGlite (DATABASE_URL=pglite:...), só UM processo pode abrir a pasta do
 * banco: com o servidor no ar, um job abriria a mesma pasta e poderia
 * corromper o banco. Por isso o job recusa; pare o servidor e rode com FORCAR=1.
 */
async function main() {
  loadDotEnv();
  const [cmd, ...args] = process.argv.slice(2);
  const config = loadConfig();
  const recusa = recusaPglite(config.databaseUrl);
  if (recusa) {
    console.error(recusa);
    process.exitCode = 2;
    return;
  }
  const db = await connect(config.databaseUrl);
  try {
    const applied = await migrate(db);
    if (applied.length) console.log(`Migrações aplicadas: ${applied.join(', ')}`);
    const now = new Date();

    switch (cmd) {
      case 'migrate':
        break;
      case 'weekly':
        await runWeekly(db, {
          now,
          osm: createOverpassClient(),
          places: config.googleApiKey ? createPlacesClient(config.googleApiKey) : undefined,
          googleMaxRequests: config.googleMaxRequestsPerRun,
          log: console.log,
        });
        break;
      case 'osm':
        console.log(`OpenStreetMap: ${JSON.stringify(await importOsmAreas(db, createOverpassClient(), { now }))}`);
        break;
      case 'osm-brasil': {
        // pnpm job:osm-brasil            (as 27 UFs)
        // pnpm job:osm-brasil SP RJ MG   (só essas)
        const r = await importOsmBrasil(db, createOverpassClient(), { now, ufs: args.map((a) => a.toUpperCase()), log: console.log });
        console.log(`OpenStreetMap Brasil: ${JSON.stringify(r)}`);
        console.log(`Ligação por cidade e bandeira: ${JSON.stringify(await reconciliarPorCidade(db, { log: console.log }))}`);
        break;
      }
      case 'enderecos': {
        // pnpm job:enderecos [limite]   (lugar pelo endereço dos postos da ANP com preço; ~1 posto por segundo)
        const limite = args[0] ? Number(args[0]) : undefined;
        console.log(`Endereços: ${JSON.stringify(await geocodificarPostos(db, createNominatim(), { now, limite, log: console.log }))}`);
        break;
      }
      case 'ligar-postos':
        console.log(`Ligação por cidade e bandeira: ${JSON.stringify(await reconciliarPorCidade(db, { log: console.log }))}`);
        break;
      case 'expire':
        console.log(JSON.stringify(await tarefaDeHora(db, now)));
        break;
      case 'criar-admin': {
        const [email, ...nome] = args;
        if (!email || !nome.length) throw new Error('Uso: pnpm criar-admin email@exemplo.com "Nome"');
        const r = await criarAdmin(db, email, nome.join(' '), now);
        console.log(`${r.novo ? 'Administrador criado' : 'Senha provisória nova'} para ${email}.`);
        console.log(`Senha provisória (troque no primeiro acesso): ${r.senha}`);
        console.log('No primeiro acesso o painel pede a senha nova e o código do aplicativo de autenticação.');
        break;
      }
      case 'inatividade':
        console.log(`Inatividade: ${JSON.stringify(await aplicarInatividade(db, now))}`);
        break;
      case 'add-area': {
        const [name, lat, lng, radius] = args;
        if (!name || !lat || !lng || !radius) throw new Error('uso: area:add "<nome>" <lat> <lng> <raio_m>');
        await db.query('insert into areas (name, lat, lng, radius_m) values ($1, $2, $3, $4)', [
          name,
          Number(lat),
          Number(lng),
          Number(radius),
        ]);
        console.log(`Área "${name}" adicionada.`);
        break;
      }
      default:
        throw new Error(`Comando desconhecido: ${cmd ?? '(vazio)'}. Use migrate | weekly | osm | expire | inatividade | add-area`);
    }
  } finally {
    await db.close();
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
