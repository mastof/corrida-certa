export interface Config {
  databaseUrl: string;
  appSecret: string;
  port: number;
  host: string;
  googleApiKey?: string;
  googleMaxRequestsPerRun: number;
  /** POST { to, subject, text } para mandar e-mail (recuperar senha). */
  mailWebhookUrl?: string;
  mailWebhookToken?: string;
  /** Caminho secreto do painel (ex.: /painel-3f9c1a7b2e). Sem ele, o painel fica desligado. */
  adminPath?: string;
  /** ADMIN_SEM_2FA=1: o painel não exige a verificação em duas etapas (só para servidor de teste). */
  adminSemDoisFatores: boolean;
  /** IPs que podem abrir o painel (vazio = todos). */
  adminIps: string[];
  /** Atrás de proxy (Caddy/nginx): endereços do proxy (lista) ou número de saltos. Nunca "confia em todos". */
  trustProxy: ProxyConfiavel;
  /** JSON da conta de serviço do Google Cloud com acesso ao Play Console (conferir assinaturas). */
  playServiceAccount?: string;
  playPackage: string;
  /** Cookie do painel só por HTTPS. */
  cookieSecure: boolean;
  /** Quem responde pelos dados (termos e privacidade): LEGAL_RESPONSAVEL, LEGAL_DOCUMENTO, LEGAL_EMAIL. */
  legal: { responsavel?: string; documento?: string; email?: string };
}

/** false, número de proxies na frente, ou os endereços/redes (CIDR) do proxy. */
export type ProxyConfiavel = false | number | string[];

/**
 * TRUST_PROXY: vazio/0 = sem proxy; "127.0.0.1" ou "127.0.0.1,10.0.0.0/8" =
 * só aceita X-Forwarded-For vindo desses endereços (o certo); "1", "2"... =
 * quantos proxies há na frente. "true" é recusado: com ele qualquer um escolhe
 * o próprio IP pelo X-Forwarded-For e fura os limites e o ADMIN_IPS.
 */
export function lerTrustProxy(v: string | undefined): ProxyConfiavel {
  const t = String(v ?? '').trim();
  if (!t || t === '0' || /^false$/i.test(t)) return false;
  if (/^true$/i.test(t) || t === '*') {
    throw new Error('TRUST_PROXY=true confiaria em qualquer X-Forwarded-For. Use o endereço do proxy (ex.: TRUST_PROXY=127.0.0.1) ou o número de proxies (ex.: 1).');
  }
  if (/^\d+$/.test(t)) return Number(t);
  return t.split(',').map((s) => s.trim()).filter(Boolean);
}

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const appSecret = env.APP_SECRET ?? '';
  if (appSecret.length < 32) {
    throw new Error('APP_SECRET precisa ter pelo menos 32 caracteres (veja .env.example).');
  }
  return {
    databaseUrl: env.DATABASE_URL || 'pglite:./.data/pglite',
    appSecret,
    port: Number(env.PORT || 3000),
    host: env.HOST || '0.0.0.0',
    googleApiKey: env.GOOGLE_MAPS_API_KEY || undefined,
    googleMaxRequestsPerRun: Number(env.GOOGLE_MAX_REQUESTS_PER_RUN || 200),
    mailWebhookUrl: env.MAIL_WEBHOOK_URL || undefined,
    mailWebhookToken: env.MAIL_WEBHOOK_TOKEN || undefined,
    adminPath: env.ADMIN_PATH || undefined,
    adminSemDoisFatores: env.ADMIN_SEM_2FA === '1',
    adminIps: String(env.ADMIN_IPS || '').split(',').map((s) => s.trim()).filter(Boolean),
    trustProxy: lerTrustProxy(env.TRUST_PROXY),
    playServiceAccount: env.GOOGLE_PLAY_SERVICE_ACCOUNT || undefined,
    playPackage: env.GOOGLE_PLAY_PACKAGE || 'app.corridacerta',
    cookieSecure: env.COOKIE_SECURE === '1' || env.NODE_ENV === 'production',
    legal: {
      responsavel: env.LEGAL_RESPONSAVEL?.trim() || undefined,
      documento: env.LEGAL_DOCUMENTO?.trim() || undefined,
      email: env.LEGAL_EMAIL?.trim() || undefined,
    },
  };
}

/** Carrega `.env` se existir (Node 21+). */
export function loadDotEnv(): void {
  try {
    process.loadEnvFile();
  } catch {
    // sem .env: segue com as variáveis do ambiente
  }
}
