import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import type { FastifyInstance, FastifyReply, FastifyRequest } from 'fastify';
import { z } from 'zod';
import type { Db } from '../db';
import { linkOtpauth, novoSegredo } from '../domain/totp';
import {
  adminDaSessao, anotarConta, ativar2fa, bloquearConta, criarAdmin, darProCortesia, definirAdminAtivo, entrarAdmin, excluirConta,
  lerConta, lerRegistro, listarAdmins, listarContas, listarDenuncias, moderarAvaliacao, registrarAcao, REGRAS_ADMIN, resumoDoPainel,
  sairAdmin, trocarSenhaAdmin, zerar2fa, type Admin,
} from '../services/admin';
import type { Correio } from '../services/correio';
import { apagarErro, lerErro, lerPrintDoErro, listarErros, marcarResolvido } from '../services/erros';
import { AppError } from '../services/errors';
import { Limitador, minutosDeEspera } from '../services/limite';
import { pedirCodigo } from '../services/recuperar';

export interface OpcoesAdmin {
  db: Db;
  /** Caminho secreto, ex.: /painel-3f9c1a7b2e. Sem ele, o painel não existe (tudo 404). */
  caminho: string;
  /** Só aceita o painel destes IPs (vazio = qualquer um). */
  ips: string[];
  /** Cookie só por HTTPS (produção). */
  cookieSeguro: boolean;
  appSecret: string;
  correio: Correio;
  clock: () => Date;
  /** Em produção, sem e-mail configurado, "mandar código" responde indisponível (o código não vai para o log). */
  producao?: boolean;
  /** Só servidor de teste (ADMIN_SEM_2FA=1): entra sem configurar a verificação em duas etapas. Quem já ligou continua pedindo o código. */
  semDoisFatores?: boolean;
}

/** Caminho válido: barra + 10 a 64 letras, números ou hífen. */
export function caminhoPainelValido(c: string | undefined): string | null {
  const limpo = String(c ?? '').trim().replace(/\/+$/, '');
  return /^\/[a-z0-9][a-z0-9-]{9,63}$/i.test(limpo) ? limpo : null;
}

const COOKIE = 'cc_admin';
const PASTA = fileURLToPath(new URL('../admin/painel/', import.meta.url));
const ARQUIVOS: Record<string, string> = { 'painel.js': 'text/javascript; charset=utf-8', 'painel.css': 'text/css; charset=utf-8', 'tokens.css': 'text/css; charset=utf-8' };

function lerCookie(req: FastifyRequest, nome: string): string | undefined {
  for (const parte of String(req.headers.cookie ?? '').split(';')) {
    const [k, ...v] = parte.trim().split('=');
    if (k !== nome) continue;
    try {
      return decodeURIComponent(v.join('='));
    } catch {
      return undefined; // cookie malformado: como se não houvesse
    }
  }
  return undefined;
}

export function registrarPainel(app: FastifyInstance, o: OpcoesAdmin) {
  const { db, caminho, clock } = o;
  const agoraMs = () => clock().getTime();
  const porEmail = new Limitador(5, 15 * 60_000, agoraMs);
  const porIp = new Limitador(20, 15 * 60_000, agoraMs);
  const cookie = (valor: string, maxAge: number) =>
    `${COOKIE}=${valor}; Path=${caminho}; HttpOnly; SameSite=Strict; Max-Age=${maxAge}${o.cookieSeguro ? '; Secure' : ''}`;

  const cabecalhos = (reply: FastifyReply) =>
    reply
      .header('cache-control', 'no-store')
      .header('x-robots-tag', 'noindex, nofollow')
      .header('x-frame-options', 'DENY')
      .header('x-content-type-options', 'nosniff')
      .header('referrer-policy', 'no-referrer')
      .header('content-security-policy', "default-src 'self'; img-src 'self' data:; style-src 'self'; script-src 'self'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'");

  const ipLiberado = (req: FastifyRequest) => !o.ips.length || o.ips.includes(req.ip);

  app.register(async (painel) => {
    painel.addHook('onRequest', async (req, reply) => {
      // IP fora da lista: a mesma resposta de uma rota que não existe (sem os cabeçalhos do painel)
      if (!ipLiberado(req)) return reply.status(404).send({ message: `Route ${req.method}:${req.url} not found`, error: 'Not Found', statusCode: 404 });
      cabecalhos(reply);
    });

    // páginas estáticas do painel (fora da pasta pública)
    const html = () => readFileSync(`${PASTA}index.html`, 'utf8');
    // sempre com barra no fim, para os arquivos relativos (painel.js) acharem o caminho
    painel.get('/', async (req, reply) => (req.url.split('?')[0]!.endsWith('/') ? reply.type('text/html; charset=utf-8').send(html()) : reply.redirect(`${caminho}/`)));
    painel.get('/:arquivo', async (req, reply) => {
      const { arquivo } = z.object({ arquivo: z.string() }).parse(req.params);
      const tipo = Object.hasOwn(ARQUIVOS, arquivo) ? ARQUIVOS[arquivo] : undefined;
      if (!tipo) return reply.status(404).send({ error: 'not_found' });
      return reply.type(tipo).send(readFileSync(`${PASTA}${arquivo}`, 'utf8'));
    });

    // ---------- API ----------
    const sessao = async (req: FastifyRequest): Promise<Admin> => {
      const a = await adminDaSessao(db, lerCookie(req, COOKIE), clock());
      if (!a) throw new AppError(401, 'login', 'Entre de novo', { login: true });
      return a;
    };
    /** Admin pronto: senha trocada e 2FA configurado. */
    const pronto = async (req: FastifyRequest): Promise<Admin> => {
      const a = await sessao(req);
      if (a.must_change_password) throw new AppError(403, 'change_password', 'Troque a senha provisória', { trocarSenha: true });
      if (!a.tem_2fa && !o.semDoisFatores) throw new AppError(403, 'setup_2fa', 'Configure a verificação em duas etapas', { configurar2fa: true });
      return a;
    };
    const log = (a: Admin, acao: string, userId: string | null, detalhes: string | null, req: FastifyRequest) =>
      registrarAcao(db, { id: a.id, name: a.name }, acao, userId, detalhes, req.ip, clock());

    painel.register(async (api) => {
      // Quem muda algo precisa mandar este cabeçalho: um site de fora não consegue (CORS), e o cookie é SameSite=Strict.
      api.addHook('onRequest', async (req) => {
        if (req.method !== 'GET' && req.headers['x-painel'] !== '1') throw new AppError(403, 'csrf', 'Requisição recusada');
      });

      api.post('/login', async (req, reply) => {
        const b = z.object({ email: z.string().max(300), senha: z.string().max(400), codigo: z.string().max(20).nullish() }).parse(req.body);
        const chave = b.email.trim().toLowerCase();
        const espera = Math.max(porEmail.esperaMs(chave), porIp.esperaMs(req.ip));
        if (espera > 0) throw new AppError(429, 'too_many_attempts', `Muitas tentativas. Espere ${minutosDeEspera(espera)} min.`);
        try {
          const { token } = await entrarAdmin(db, b.email, b.senha, b.codigo ?? null, req.ip, clock());
          porEmail.limpar(chave);
          reply.header('set-cookie', cookie(token, REGRAS_ADMIN.horasSessao * 3600));
          return { ok: true };
        } catch (e) {
          // pedir o código não conta como erro; código errado conta
          if (e instanceof AppError && e.status === 401 && e.code !== 'code_required') { porEmail.registrar(chave); porIp.registrar(req.ip); }
          throw e;
        }
      });

      api.post('/sair', async (req, reply) => {
        await sairAdmin(db, lerCookie(req, COOKIE));
        reply.header('set-cookie', cookie('', 0));
        return { ok: true };
      });

      api.get('/eu', async (req) => {
        const a = await sessao(req);
        return { admin: { id: a.id, nome: a.name, email: a.email, trocarSenha: a.must_change_password, tem2fa: a.tem_2fa, exige2fa: !o.semDoisFatores } };
      });

      api.post('/senha', async (req) => {
        const a = await sessao(req);
        const b = z.object({ atual: z.string().max(400), nova: z.string().max(400) }).parse(req.body);
        await trocarSenhaAdmin(db, a.id, b.atual, b.nova, lerCookie(req, COOKIE)!);
        await log(a, 'trocou_senha', null, null, req);
        return { ok: true };
      });

      api.get('/2fa/novo', async (req) => {
        const a = await sessao(req);
        if (a.tem_2fa) throw new AppError(409, 'already', 'A verificação em duas etapas já está ligada');
        const segredo = novoSegredo();
        return { segredo, link: linkOtpauth(segredo, a.email) };
      });
      api.post('/2fa', async (req) => {
        const a = await sessao(req);
        if (a.tem_2fa) throw new AppError(409, 'already', 'A verificação em duas etapas já está ligada');
        const b = z.object({ segredo: z.string().regex(/^[A-Z2-7]{32}$/), codigo: z.string().max(20) }).parse(req.body);
        await ativar2fa(db, a.id, b.segredo, b.codigo, clock());
        await log(a, 'ligou_2fa', null, null, req);
        return { ok: true };
      });

      api.get('/painel', async (req) => {
        await pronto(req);
        return resumoDoPainel(db, clock());
      });

      // contas
      api.get('/contas', async (req) => {
        await pronto(req);
        const q = z.object({ busca: z.string().max(200).optional(), filtro: z.enum(['todas', 'pro', 'bloqueadas', 'ativas', 'anonimas']).default('todas') }).parse(req.query);
        return { contas: await listarContas(db, q.busca?.trim() || null, q.filtro, clock()) };
      });
      const idConta = z.object({ id: z.uuid() });
      api.get('/contas/:id', async (req) => {
        await pronto(req);
        return { conta: await lerConta(db, idConta.parse(req.params).id, clock()) };
      });
      api.post('/contas/:id/pro', async (req) => {
        const a = await pronto(req);
        const { id } = idConta.parse(req.params);
        const { dias } = z.object({ dias: z.number().int().min(0).max(3660) }).parse(req.body);
        await darProCortesia(db, id, dias, clock());
        await log(a, dias ? 'deu_pro' : 'tirou_pro', id, dias ? `${dias} dias de cortesia` : null, req);
        return { conta: await lerConta(db, id, clock()) };
      });
      api.post('/contas/:id/bloqueio', async (req) => {
        const a = await pronto(req);
        const { id } = idConta.parse(req.params);
        const { bloquear } = z.object({ bloquear: z.boolean() }).parse(req.body);
        await bloquearConta(db, id, bloquear);
        await log(a, bloquear ? 'bloqueou' : 'desbloqueou', id, null, req);
        return { conta: await lerConta(db, id, clock()) };
      });
      api.post('/contas/:id/nota', async (req) => {
        const a = await pronto(req);
        const { id } = idConta.parse(req.params);
        const { nota } = z.object({ nota: z.string().max(2000).nullable() }).parse(req.body);
        await anotarConta(db, id, nota);
        await log(a, 'anotou', id, null, req);
        return { conta: await lerConta(db, id, clock()) };
      });
      api.post('/contas/:id/redefinir', async (req) => {
        const a = await pronto(req);
        const { id } = idConta.parse(req.params);
        const c = await lerConta(db, id, clock());
        if (!c.email) throw new AppError(422, 'no_email', 'Conta sem e-mail');
        // sem webhook de e-mail o código iria para o log do servidor
        if (o.producao && !o.correio.configurado) throw new AppError(503, 'mail_unavailable', 'O envio de e-mail não está configurado (MAIL_WEBHOOK_URL).');
        await pedirCodigo(db, o.correio, o.appSecret, String(c.email), clock());
        await log(a, 'mandou_codigo_senha', id, null, req);
        return { ok: true };
      });
      api.post('/contas/:id/excluir', async (req) => {
        const a = await pronto(req);
        const { id } = idConta.parse(req.params);
        const { confirmacao } = z.object({ confirmacao: z.string().max(300) }).parse(req.body);
        const quem = await excluirConta(db, id, confirmacao);
        await log(a, 'excluiu_conta', id, quem, req);
        return { ok: true };
      });

      // erros do app
      api.get('/erros', async (req) => {
        await pronto(req);
        const q = z.object({ situacao: z.enum(['abertos', 'resolvidos', 'todos']).default('abertos'), busca: z.string().max(200).optional() }).parse(req.query);
        return { erros: await listarErros(db, q.situacao, q.busca?.trim() || null) };
      });
      const idErro = z.object({ id: z.coerce.number().int().positive().max(2147483647) });
      api.get('/erros/:id', async (req) => {
        await pronto(req);
        return { erro: await lerErro(db, idErro.parse(req.params).id) };
      });
      api.get('/erros/:id/print', async (req, reply) => {
        const a = await pronto(req);
        const { id } = idErro.parse(req.params);
        const p = await lerPrintDoErro(db, id);
        await log(a, 'viu_print_erro', null, `erro #${id}`, req);
        return reply.type(p.mime).header('content-disposition', 'inline').send(p.data);
      });
      const fp = z.object({ fp: z.string().regex(/^[a-f0-9]{16}$/) });
      api.post('/erros/grupo/:fp/resolver', async (req) => {
        const a = await pronto(req);
        const { fp: f } = fp.parse(req.params);
        const { resolvido } = z.object({ resolvido: z.boolean() }).parse(req.body);
        const n = await marcarResolvido(db, f, resolvido, a.name, clock());
        await log(a, resolvido ? 'resolveu_erro' : 'reabriu_erro', null, `${f} (${n})`, req);
        return { ok: true, n };
      });
      api.post('/erros/grupo/:fp/apagar', async (req) => {
        const a = await pronto(req);
        const { fp: f } = fp.parse(req.params);
        const n = await apagarErro(db, f);
        await log(a, 'apagou_erro', null, `${f} (${n})`, req);
        return { ok: true, n };
      });

      // moderação
      api.get('/denuncias', async (req) => {
        await pronto(req);
        const q = z.object({ ocultas: z.enum(['0', '1']).default('0') }).parse(req.query);
        return { denuncias: await listarDenuncias(db, q.ocultas === '1') };
      });
      api.post('/avaliacoes/:id', async (req) => {
        const a = await pronto(req);
        const { id } = idErro.parse(req.params);
        const { ocultar } = z.object({ ocultar: z.boolean() }).parse(req.body);
        await moderarAvaliacao(db, id, ocultar);
        await log(a, ocultar ? 'ocultou_avaliacao' : 'manteve_avaliacao', null, `avaliação #${id}`, req);
        return { ok: true };
      });

      // administradores e registro
      api.get('/admins', async (req) => {
        await pronto(req);
        return { admins: await listarAdmins(db) };
      });
      api.post('/admins', async (req) => {
        const a = await pronto(req);
        const b = z.object({ email: z.string().max(300), nome: z.string().max(80) }).parse(req.body);
        const r = await criarAdmin(db, b.email, b.nome, clock());
        await log(a, r.novo ? 'criou_admin' : 'senha_provisoria_admin', null, b.email, req);
        return { senha: r.senha, novo: r.novo };
      });
      api.post('/admins/:id', async (req) => {
        const a = await pronto(req);
        const { id } = idErro.parse(req.params);
        const b = z.object({ ativo: z.boolean().optional(), zerar2fa: z.boolean().optional() }).parse(req.body);
        if (b.ativo !== undefined) { await definirAdminAtivo(db, id, b.ativo, a.id); await log(a, b.ativo ? 'ativou_admin' : 'desativou_admin', null, `admin #${id}`, req); }
        if (b.zerar2fa) { await zerar2fa(db, id); await log(a, 'zerou_2fa_admin', null, `admin #${id}`, req); }
        return { admins: await listarAdmins(db) };
      });
      api.get('/registro', async (req) => {
        await pronto(req);
        return { registro: await lerRegistro(db, 300) };
      });
    }, { prefix: '/api' });
  }, { prefix: caminho });
}
