import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { buildServer } from '../src/api/server';
import { lerToken, signToken } from '../src/api/auth';
import type { Db } from '../src/db';
import { CorreioNaMemoria, CorreioNoLog } from '../src/services/correio';
import { Limitador, minutosDeEspera } from '../src/services/limite';
import { novoCodigo } from '../src/services/recuperar';
import { NOW, createTestDb } from './helpers';

const SECRET = 'segredo-de-teste-com-mais-de-32-caracteres';

describe('token com versão e limitador (puro)', () => {
  it('formato antigo vale como versão 0; versão nova assina junto', () => {
    expect(lerToken(signToken('u1', SECRET), SECRET)).toEqual({ userId: 'u1', versao: 0 });
    const t2 = signToken('u1', SECRET, 2);
    expect(t2.startsWith('u1.v2.')).toBe(true);
    expect(lerToken(t2, SECRET)).toEqual({ userId: 'u1', versao: 2 });
    // trocar a versão sem reassinar não passa
    expect(lerToken(t2.replace('.v2.', '.v3.'), SECRET)).toBeNull();
    expect(lerToken('lixo', SECRET)).toBeNull();
  });

  it('limitador libera depois da janela', () => {
    let t = 0;
    const l = new Limitador(2, 60_000, () => t);
    l.registrar('a'); l.registrar('a');
    expect(l.esperaMs('a')).toBe(60_000);
    t = 30_000;
    expect(l.esperaMs('a')).toBe(30_000);
    t = 60_001;
    expect(l.esperaMs('a')).toBe(0);
    expect(minutosDeEspera(1)).toBe(1);
    expect(minutosDeEspera(61_000)).toBe(2);
  });

  it('código sempre com 6 dígitos', () => {
    for (let i = 0; i < 50; i++) expect(novoCodigo()).toMatch(/^\d{6}$/);
  });
});

describe('recuperar senha pela API', () => {
  let db: Db;
  let app: ReturnType<typeof buildServer>;
  const correio = new CorreioNaMemoria();
  let agora = NOW;
  const call = async (method: 'GET' | 'POST', url: string, token?: string, payload?: unknown, ip = '10.0.0.1') => {
    const res = await app.inject({ method, url, payload: payload as never, remoteAddress: ip, headers: token ? { authorization: `Bearer ${token}` } : {} });
    return { status: res.statusCode, body: res.body ? res.json() : null };
  };
  const ultimoCodigo = () => /(\d{6})/.exec(correio.enviados.at(-1)!.texto)![1]!;

  beforeAll(async () => {
    db = await createTestDb();
    app = buildServer({ db, appSecret: SECRET, clock: () => agora, correio });
    await call('POST', '/v1/auth/register', undefined, { email: 'cris@exemplo.com', password: 'senhaantiga1' });
  });
  afterAll(async () => {
    await app.close();
    await db.close();
  });

  it('pede o código: e-mail chega para quem tem conta; sem conta, mesma resposta e nada enviado', async () => {
    const r = await call('POST', '/v1/auth/forgot', undefined, { email: 'Cris@Exemplo.com' });
    expect(r).toMatchObject({ status: 202, body: { ok: true } });
    expect(correio.enviados).toHaveLength(1);
    expect(correio.enviados[0]!.para).toBe('cris@exemplo.com');
    expect(correio.enviados[0]!.assunto).toContain(ultimoCodigo());
    const sem = await call('POST', '/v1/auth/forgot', undefined, { email: 'ninguem@exemplo.com' });
    expect(sem).toMatchObject({ status: 202, body: { ok: true } });
    expect(correio.enviados).toHaveLength(1);
  });

  it('código errado conta tentativa; certo troca a senha e derruba o token antigo', async () => {
    const antigo = (await call('POST', '/v1/auth/login', undefined, { email: 'cris@exemplo.com', password: 'senhaantiga1' })).body.token;
    expect((await call('GET', '/v1/me', antigo)).status).toBe(200);

    await call('POST', '/v1/auth/forgot', undefined, { email: 'cris@exemplo.com' });
    const codigo = ultimoCodigo();
    const errado = codigo === '000000' ? '111111' : '000000';
    expect((await call('POST', '/v1/auth/reset', undefined, { email: 'cris@exemplo.com', code: errado, password: 'senhanova123' })).body.error).toBe('invalid_code');
    expect((await call('POST', '/v1/auth/reset', undefined, { email: 'cris@exemplo.com', code: codigo, password: '123' })).body.error).toBe('weak_password');

    const ok = await call('POST', '/v1/auth/reset', undefined, { email: 'cris@exemplo.com', code: codigo, password: 'senhanova123' });
    expect(ok.status).toBe(200);
    expect(ok.body.email).toBe('cris@exemplo.com');
    expect(lerToken(ok.body.token, SECRET)!.versao).toBe(1);

    // o celular antigo sai; o novo token entra
    expect((await call('GET', '/v1/me', antigo)).status).toBe(401);
    expect((await call('GET', '/v1/me', ok.body.token)).status).toBe(200);
    // senha antiga não entra mais; a nova entra e o token já vem na versão nova
    expect((await call('POST', '/v1/auth/login', undefined, { email: 'cris@exemplo.com', password: 'senhaantiga1' })).status).toBe(401);
    const novo = await call('POST', '/v1/auth/login', undefined, { email: 'cris@exemplo.com', password: 'senhanova123' });
    expect((await call('GET', '/v1/me', novo.body.token)).status).toBe(200);
    // código já usado não serve de novo
    expect((await call('POST', '/v1/auth/reset', undefined, { email: 'cris@exemplo.com', code: codigo, password: 'outra12345' })).body.error).toBe('invalid_code');
  });

  it('código vence em 15 minutos e trava depois de 5 erros', async () => {
    agora = new Date(NOW.getTime() + 60 * 60_000);
    await call('POST', '/v1/auth/forgot', undefined, { email: 'cris@exemplo.com' }, '10.0.0.2');
    const codigo = ultimoCodigo();
    agora = new Date(agora.getTime() + 16 * 60_000);
    expect((await call('POST', '/v1/auth/reset', undefined, { email: 'cris@exemplo.com', code: codigo, password: 'senhanova999' }, '10.0.0.2')).body.error).toBe('invalid_code');

    await call('POST', '/v1/auth/forgot', undefined, { email: 'cris@exemplo.com' }, '10.0.0.2');
    const c2 = ultimoCodigo();
    const errado = c2 === '000000' ? '111111' : '000000';
    for (let i = 0; i < 5; i++) await call('POST', '/v1/auth/reset', undefined, { email: 'cris@exemplo.com', code: errado, password: 'senhanova999' }, '10.0.0.2');
    const travado = await call('POST', '/v1/auth/reset', undefined, { email: 'cris@exemplo.com', code: c2, password: 'senhanova999' }, '10.0.0.2');
    expect(travado).toMatchObject({ status: 429, body: { error: 'too_many_attempts' } });
  });

  it('pedir código demais e errar a senha demais dá 429 com o tempo de espera', async () => {
    agora = new Date(NOW.getTime() + 3 * 60 * 60_000);
    for (let i = 0; i < 3; i++) expect((await call('POST', '/v1/auth/forgot', undefined, { email: 'cris@exemplo.com' }, '10.0.0.3')).status).toBe(202);
    const quarto = await call('POST', '/v1/auth/forgot', undefined, { email: 'cris@exemplo.com' }, '10.0.0.3');
    expect(quarto).toMatchObject({ status: 429, body: { error: 'too_many_attempts', retryAfterMinutes: 15 } });

    for (let i = 0; i < 10; i++) await call('POST', '/v1/auth/login', undefined, { email: 'cris@exemplo.com', password: 'errada0000' }, '10.0.0.4');
    const bloqueado = await call('POST', '/v1/auth/login', undefined, { email: 'cris@exemplo.com', password: 'senhanova123' }, '10.0.0.4');
    expect(bloqueado.status).toBe(429);
    expect(bloqueado.body.message).toContain('15 minutos');
    agora = new Date(agora.getTime() + 16 * 60_000);
    expect((await call('POST', '/v1/auth/login', undefined, { email: 'cris@exemplo.com', password: 'senhanova123' }, '10.0.0.4')).status).toBe(200);
  });

  it('em produção, sem e-mail configurado, avisa que está fora do ar', async () => {
    const app2 = buildServer({ db, appSecret: SECRET, clock: () => NOW, correio: new CorreioNoLog(() => {}), producao: true });
    const res = await app2.inject({ method: 'POST', url: '/v1/auth/forgot', payload: { email: 'cris@exemplo.com' } });
    expect(res.statusCode).toBe(503);
    expect(res.json().error).toBe('mail_unavailable');
    await app2.close();
  });
});
