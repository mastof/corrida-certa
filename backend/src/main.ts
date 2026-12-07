import { randomBytes } from 'node:crypto';
import { caminhoPainelValido } from './api/admin';
import { buildServer } from './api/server';
import { faltandoLegal } from './legal/legal';
import { loadConfig, loadDotEnv } from './config';
import { connect, migrate } from './db';
import { CorreioWebhook } from './services/correio';
import { criarVerificadorPlay } from './services/assinatura';
import { agendarTarefas } from './jobs/tarefas';

loadDotEnv();
const config = loadConfig();
const db = await connect(config.databaseUrl);
await migrate(db);

const caminhoPainel = caminhoPainelValido(config.adminPath);
if (!caminhoPainel) {
  console.warn(`Painel de administração DESLIGADO: defina ADMIN_PATH no .env (ex.: ADMIN_PATH=/painel-${randomBytes(5).toString('hex')}).`);
}

const play = config.playServiceAccount ? criarVerificadorPlay(config.playServiceAccount, config.playPackage) : undefined;
const app = buildServer({
  db,
  appSecret: config.appSecret,
  logger: true,
  correio: config.mailWebhookUrl ? new CorreioWebhook(config.mailWebhookUrl, config.mailWebhookToken) : undefined,
  producao: process.env.NODE_ENV === 'production',
  trustProxy: config.trustProxy,
  play,
  legal: config.legal,
  admin: caminhoPainel ? { caminho: caminhoPainel, ips: config.adminIps, cookieSeguro: config.cookieSecure, semDoisFatores: config.adminSemDoisFatores } : undefined,
});
const faltaLegal = faltandoLegal(config.legal);
if (faltaLegal.length) console.warn(`Termos e privacidade com campos em branco: defina ${faltaLegal.join(', ')} no .env antes de publicar o app.`);
if (!config.playServiceAccount) console.warn('Assinatura Pro DESLIGADA: defina GOOGLE_PLAY_SERVICE_ACCOUNT (JSON da conta de serviço com acesso ao Play Console).');
if (caminhoPainel) console.log(`Painel de administração em http://localhost:${config.port}${caminhoPainel}`);
await app.listen({ port: config.port, host: config.host });

// expirar pendências e limpar erros velhos (de hora em hora) e reverificar assinaturas (1x por dia)
const pararTarefas = agendarTarefas({ db, play, log: (m) => app.log.info(m) });

for (const signal of ['SIGINT', 'SIGTERM'] as const) {
  process.on(signal, async () => {
    pararTarefas();
    await app.close();
    await db.close();
    process.exit(0);
  });
}
