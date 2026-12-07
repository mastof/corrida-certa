import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { caminhoPainelValido } from '../src/api/admin';
import { buildServer } from '../src/api/server';
import type { Db } from '../src/db';
import { base32, codigoEm, conferirCodigo, deBase32 } from '../src/domain/totp';
import { criarAdmin } from '../src/services/admin';
import { CorreioNaMemoria } from '../src/services/correio';
import { impressaoDigital } from '../src/services/erros';
import { NOW, createTestDb } from './helpers';

const SECRET = 'segredo-de-teste-com-mais-de-32-caracteres';
const CAMINHO = '/painel-teste12345';
// 1x1 JPEG mínimo (cabeçalho FF D8)
const JPEG = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0, 16, 0x4a, 0x46, 0x49, 0x46, 0, 1, 0xff, 0xd9]).toString('base64');

describe('TOTP (RFC 6238)', () => {
  it('bate com o vetor de teste da RFC (SHA-1, segredo "12345678901234567890")', () => {
    const segredo = base32(Buffer.from('12345678901234567890'));
    expect(deBase32(segredo).toString()).toBe('12345678901234567890');
    expect(codigoEm(segredo, new Date(59_000))).toBe('287082');
    expect(codigoEm(segredo, new Date(1_111_111_109_000))).toBe('081804');
  });
  it('aceita 30 s de folga e recusa código velho', () => {
    const s = base32(Buffer.from('segredo-qualquer-123'));
    const agora = new Date('2026-12-06T12:00:00Z');
    expect(conferirCodigo(s, codigoEm(s, new Date(agora.getTime() - 30_000)), agora)).toBe(true);
    expect(conferirCodigo(s, codigoEm(s, new Date(agora.getTime() - 120_000)), agora)).toBe(false);
    expect(conferirCodigo(s, 'abc', agora)).toBe(false);
  });
  it('caminho do painel precisa ser longo e simples', () => {
    expect(caminhoPainelValido('/painel-3f9c1a7b2e')).toBe('/painel-3f9c1a7b2e');
    expect(caminhoPainelValido('/admin')).toBeNull();
    expect(caminhoPainelValido(undefined)).toBeNull();
    expect(caminhoPainelValido('/painel-abc/../x')).toBeNull();
  });
  it('mesmo erro em versões diferentes tem a mesma impressão digital', () => {
    const a = impressaoDigital('java.lang.IllegalStateException', 'x\n\tat app.corridacerta.ui.A.b(A.kt:10)\n\tat android.os.Handler(Handler.java:1)');
    const b = impressaoDigital('java.lang.IllegalStateException', 'x\n\tat app.corridacerta.ui.A.b(A.kt:42)');
    const c = impressaoDigital('java.lang.IllegalStateException', 'x\n\tat app.corridacerta.ui.C.d(C.kt:42)');
    expect(a).toBe(b);
    expect(a).not.toBe(c);
  });
});

describe('painel de administração e relatórios de erro', () => {
  let db: Db;
  let app: ReturnType<typeof buildServer>;
  let agora = NOW;
  let cookie = '';
  let token = '';
  let userId = '';

  const painel = (method: 'GET' | 'POST', url: string, payload?: unknown, extra: Record<string, string> = {}) =>
    app.inject({ method, url: `${CAMINHO}/api${url}`, payload: payload as object, headers: { cookie, 'x-painel': '1', ...extra } });

  beforeAll(async () => {
    db = await createTestDb();
    app = buildServer({ db, appSecret: SECRET, clock: () => agora, correio: new CorreioNaMemoria(), admin: { caminho: CAMINHO, ips: [], cookieSeguro: false } });
    const r = await app.inject({ method: 'POST', url: '/v1/auth/register', payload: { email: 'ana@exemplo.test', password: 'senha-da-ana' } });
    token = r.json().token;
    userId = r.json().user.id;
  });
  afterAll(async () => {
    await app.close();
    await db.close();
  });

  it('sem caminho configurado, o painel não existe', async () => {
    const outro = buildServer({ db, appSecret: SECRET, clock: () => agora });
    expect((await outro.inject({ method: 'GET', url: `${CAMINHO}/` })).statusCode).toBe(404);
    await outro.close();
  });

  it('o app manda erro com print, com ou sem conta', async () => {
    const corpo = { kind: 'crash', exception: 'java.lang.IllegalStateException', message: 'quebrou', stack: 'x\n\tat app.corridacerta.ui.Tela.f(Tela.kt:3)', screen: 'Ganhos', appVersion: '0.1.0', screenshot: JPEG };
    const com = await app.inject({ method: 'POST', url: '/v1/errors', headers: { authorization: `Bearer ${token}` }, payload: corpo });
    expect(com.statusCode).toBe(201);
    const sem = await app.inject({ method: 'POST', url: '/v1/errors', payload: { ...corpo, screenshot: null } });
    expect(sem.statusCode).toBe(201);
    const ruim = await app.inject({ method: 'POST', url: '/v1/errors', payload: { ...corpo, screenshot: Buffer.from('não é imagem').toString('base64') } });
    expect(ruim.statusCode).toBe(415);
  });

  it('página do painel tem cabeçalhos de segurança e redireciona sem barra', async () => {
    const r = await app.inject({ method: 'GET', url: `${CAMINHO}/` });
    expect(r.statusCode).toBe(200);
    expect(r.headers['x-frame-options']).toBe('DENY');
    expect(String(r.headers['content-security-policy'])).toContain("default-src 'self'");
    expect((await app.inject({ method: 'GET', url: CAMINHO })).statusCode).toBe(302);
  });

  it('login: senha provisória, troca obrigatória, 2FA obrigatório', async () => {
    const { senha } = await criarAdmin(db, 'dono@exemplo.test', 'Dono', agora);
    // sem o cabeçalho X-Painel, recusa (CSRF)
    expect((await app.inject({ method: 'POST', url: `${CAMINHO}/api/login`, payload: { email: 'dono@exemplo.test', senha } })).statusCode).toBe(403);
    expect((await painel('POST', '/login', { email: 'dono@exemplo.test', senha: 'errada-errada' })).statusCode).toBe(401);
    const ok = await painel('POST', '/login', { email: 'dono@exemplo.test', senha });
    expect(ok.statusCode).toBe(200);
    cookie = String(ok.headers['set-cookie']).split(';')[0]!;
    expect(String(ok.headers['set-cookie'])).toContain('HttpOnly');
    // ainda não pode ver nada
    const bloqueado = await painel('GET', '/painel');
    expect(bloqueado.statusCode).toBe(403);
    expect(bloqueado.json().trocarSenha).toBe(true);
    expect((await painel('POST', '/senha', { atual: senha, nova: 'curta' })).statusCode).toBe(422);
    expect((await painel('POST', '/senha', { atual: senha, nova: 'uma-senha-bem-longa' })).statusCode).toBe(200);
    expect((await painel('GET', '/painel')).json().configurar2fa).toBe(true);
    const { segredo } = (await painel('GET', '/2fa/novo')).json();
    expect((await painel('POST', '/2fa', { segredo, codigo: '000000' })).statusCode).toBe(422);
    expect((await painel('POST', '/2fa', { segredo, codigo: codigoEm(segredo, agora) })).statusCode).toBe(200);
    expect((await painel('GET', '/painel')).statusCode).toBe(200);
    // sair e entrar de novo: agora pede o código
    await painel('POST', '/sair');
    const semCodigo = await painel('POST', '/login', { email: 'dono@exemplo.test', senha: 'uma-senha-bem-longa' });
    expect(semCodigo.statusCode).toBe(401);
    expect(semCodigo.json().pedirCodigo).toBe(true);
    // o código usado para ligar o 2FA não serve de novo: só o dos próximos 30 s
    const repetido = await painel('POST', '/login', { email: 'dono@exemplo.test', senha: 'uma-senha-bem-longa', codigo: codigoEm(segredo, agora) });
    expect(repetido.statusCode).toBe(401);
    agora = new Date(agora.getTime() + 30_000);
    const comCodigo = await painel('POST', '/login', { email: 'dono@exemplo.test', senha: 'uma-senha-bem-longa', codigo: codigoEm(segredo, agora) });
    expect(comCodigo.statusCode).toBe(200);
    cookie = String(comCodigo.headers['set-cookie']).split(';')[0]!;
    // o mesmo código de novo (replay), mesmo dentro dos 30 s: recusa
    const replay = await painel('POST', '/login', { email: 'dono@exemplo.test', senha: 'uma-senha-bem-longa', codigo: codigoEm(segredo, agora) });
    expect(replay.statusCode).toBe(401);
    expect(replay.json().error).toBe('invalid_code');
  });

  it('painel conta contas e erros abertos', async () => {
    const t = (await painel('GET', '/painel')).json().totais;
    expect(t.contas).toBe(1);
    expect(t.errosAbertos).toBe(1); // as duas ocorrências são o mesmo erro
    expect(t.crashes24).toBe(2);
  });

  it('erros: agrupa, mostra o print, resolve e reabre quando volta', async () => {
    const lista = (await painel('GET', '/erros')).json().erros;
    expect(lista).toHaveLength(1);
    expect(lista[0].ocorrencias).toBe(2);
    expect(lista[0].pessoas).toBe(1);
    const detalhe = (await painel('GET', `/erros/${lista[0].ultimo_id - 1}`)).json().erro;
    expect(detalhe.email).toBe('ana@exemplo.test');
    const print = await painel('GET', `/erros/${detalhe.id}/print`);
    expect(print.headers['content-type']).toBe('image/jpeg');
    await painel('POST', `/erros/grupo/${lista[0].fingerprint}/resolver`, { resolvido: true });
    expect((await painel('GET', '/erros')).json().erros).toHaveLength(0);
    // aconteceu de novo: volta para "abertos"
    await app.inject({ method: 'POST', url: '/v1/errors', payload: { kind: 'crash', exception: 'java.lang.IllegalStateException', stack: 'x\n\tat app.corridacerta.ui.Tela.f(Tela.kt:9)' } });
    expect((await painel('GET', '/erros')).json().erros).toHaveLength(1);
  });

  it('contas: Pro por cortesia aparece no app, bloquear derruba o token', async () => {
    const lista = (await painel('GET', '/contas?busca=ana')).json().contas;
    expect(lista).toHaveLength(1);
    await painel('POST', `/contas/${userId}/pro`, { dias: 30 });
    const me = (await app.inject({ method: 'GET', url: '/v1/me', headers: { authorization: `Bearer ${token}` } })).json();
    expect(me.pro.active).toBe(true);
    expect(me.pro.source).toBe('cortesia');
    await painel('POST', `/contas/${userId}/bloqueio`, { bloquear: true });
    expect((await app.inject({ method: 'GET', url: '/v1/me', headers: { authorization: `Bearer ${token}` } })).statusCode).toBe(401);
    const conta = (await painel('GET', `/contas/${userId}`)).json().conta;
    expect(conta.banned).toBe(true);
    expect(conta.registro.map((r: { action: string }) => r.action)).toEqual(['bloqueou', 'deu_pro']);
  });

  it('excluir exige digitar o e-mail e apaga os dados pessoais', async () => {
    expect((await painel('POST', `/contas/${userId}/excluir`, { confirmacao: 'outro@x.test' })).statusCode).toBe(422);
    expect((await painel('POST', `/contas/${userId}/excluir`, { confirmacao: 'ana@exemplo.test' })).statusCode).toBe(200);
    const { rows } = await db.query('select email, password_hash, banned from users where id = $1', [userId]);
    expect(rows[0]).toEqual({ email: null, password_hash: null, banned: true });
  });

  it('registro guarda o login que falhou', async () => {
    const reg = (await painel('GET', '/registro')).json().registro;
    expect(reg.some((r: { action: string }) => r.action === 'login_falhou')).toBe(true);
  });

  it('IP fora da lista não vê o painel', async () => {
    const fechado = buildServer({ db, appSecret: SECRET, clock: () => agora, admin: { caminho: CAMINHO, ips: ['10.9.9.9'], cookieSeguro: false } });
    expect((await fechado.inject({ method: 'GET', url: `${CAMINHO}/` })).statusCode).toBe(404);
    await fechado.close();
    agora = new Date(agora.getTime());
  });
});

describe('painel sem 2FA (ADMIN_SEM_2FA, só servidor de teste)', () => {
  it('entra só com senha quando a opção está ligada; sem ela, continua exigindo', async () => {
    const db = await createTestDb();
    const agora = new Date('2026-12-06T12:00:00Z');
    const { senha } = await criarAdmin(db, 'teste@exemplo.test', 'Teste', agora);
    const entrar = async (semDoisFatores: boolean) => {
      const app = buildServer({ db, appSecret: SECRET, clock: () => agora, admin: { caminho: CAMINHO, ips: [], cookieSeguro: false, semDoisFatores } });
      const h = (cookie: string) => ({ cookie, 'x-painel': '1' });
      const login = await app.inject({ method: 'POST', url: `${CAMINHO}/api/login`, headers: { 'x-painel': '1' }, payload: { email: 'teste@exemplo.test', senha: atual } });
      const cookie = String(login.headers['set-cookie']).split(';')[0]!;
      return { app, h: h(cookie) };
    };
    let atual = senha;
    // troca a provisória (a troca vale com ou sem 2FA)
    {
      const { app, h } = await entrar(true);
      expect((await app.inject({ method: 'POST', url: `${CAMINHO}/api/senha`, headers: h, payload: { atual, nova: 'uma-senha-de-teste-longa' } })).statusCode).toBe(200);
      atual = 'uma-senha-de-teste-longa';
      await app.close();
    }
    {
      const { app, h } = await entrar(true);
      expect((await app.inject({ method: 'GET', url: `${CAMINHO}/api/painel`, headers: h })).statusCode).toBe(200);
      expect((await app.inject({ method: 'GET', url: `${CAMINHO}/api/eu`, headers: h })).json().admin.exige2fa).toBe(false);
      await app.close();
    }
    {
      const { app, h } = await entrar(false);
      const r = await app.inject({ method: 'GET', url: `${CAMINHO}/api/painel`, headers: h });
      expect(r.statusCode).toBe(403);
      expect(r.json().configurar2fa).toBe(true);
      await app.close();
    }
    await db.close();
  });
});
