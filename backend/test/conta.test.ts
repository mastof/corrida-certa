import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { buildServer } from '../src/api/server';
import type { Db } from '../src/db';
import { conferirSenha, hashSenha, normalizarEmail } from '../src/domain/conta';
import { NOW, createTestDb } from './helpers';

const SECRET = 'segredo-de-teste-com-mais-de-32-caracteres';

describe('senha e e-mail (puro)', () => {
  it('hash com sal: confere a certa, recusa a errada, dois hashes diferentes', async () => {
    const a = await hashSenha('motorista123');
    const b = await hashSenha('motorista123');
    expect(a).not.toBe(b);
    expect(await conferirSenha('motorista123', a)).toBe(true);
    expect(await conferirSenha('motorista124', a)).toBe(false);
    expect(await conferirSenha('x', 'lixo')).toBe(false);
  });
  it('e-mail normalizado', () => {
    expect(normalizarEmail('  Ana@Exemplo.COM ')).toBe('ana@exemplo.com');
    expect(normalizarEmail('ana@exemplo')).toBeNull();
    expect(normalizarEmail('ana exemplo.com')).toBeNull();
  });
});

describe('conta, veículo e corridas pela API', () => {
  let db: Db;
  let app: ReturnType<typeof buildServer>;
  const call = async (method: 'GET' | 'POST' | 'PUT' | 'DELETE', url: string, token?: string, payload?: unknown) => {
    const res = await app.inject({ method, url, payload: payload as never, headers: token ? { authorization: `Bearer ${token}` } : {} });
    return { status: res.statusCode, body: res.body ? res.json() : null };
  };

  beforeAll(async () => {
    db = await createTestDb();
    app = buildServer({ db, appSecret: SECRET, clock: () => NOW });
  });
  afterAll(async () => {
    await app.close();
    await db.close();
  });

  it('anônimo vira conta e mantém os pontos; entrar devolve o mesmo usuário', async () => {
    const anon = await call('POST', '/v1/users');
    await db.query('update users set reputation = 40 where id = $1', [anon.body.user.id]);
    const r = await call('POST', '/v1/auth/register', anon.body.token, { email: 'Ana@Exemplo.com', password: 'motorista123' });
    expect(r.status).toBe(201);
    expect(r.body.user).toMatchObject({ id: anon.body.user.id, reputation: 40 });
    expect(r.body.email).toBe('ana@exemplo.com');
    const l = await call('POST', '/v1/auth/login', undefined, { email: 'ana@exemplo.com', password: 'motorista123' });
    expect(l.status).toBe(200);
    expect(l.body.user.id).toBe(anon.body.user.id);
    expect((await call('GET', '/v1/me', l.body.token)).body.email).toBe('ana@exemplo.com');
  });

  it('erros claros: e-mail repetido, senha curta, senha errada', async () => {
    expect((await call('POST', '/v1/auth/register', undefined, { email: 'ana@exemplo.com', password: 'outrasenha1' })).body.error).toBe('email_taken');
    expect((await call('POST', '/v1/auth/register', undefined, { email: 'bia@exemplo.com', password: '123' })).body.error).toBe('weak_password');
    expect((await call('POST', '/v1/auth/register', undefined, { email: 'bia', password: '12345678' })).body.error).toBe('invalid_email');
    const errada = await call('POST', '/v1/auth/login', undefined, { email: 'ana@exemplo.com', password: 'errada000' });
    expect(errada).toMatchObject({ status: 401, body: { error: 'invalid_credentials' } });
    // e-mail que não existe dá a mesma resposta (não revela quem tem conta)
    expect((await call('POST', '/v1/auth/login', undefined, { email: 'ninguem@exemplo.com', password: 'qualquer1' })).body.error).toBe('invalid_credentials');
  });

  it('veículo volta ao entrar em outro celular', async () => {
    const l = await call('POST', '/v1/auth/login', undefined, { email: 'ana@exemplo.com', password: 'motorista123' });
    const v = { tipo: 'Carro', consumoKmL: 11.5, plataformas: ['Uber', '99'] };
    expect((await call('PUT', '/v1/me/vehicle', l.body.token, { vehicle: v })).status).toBe(200);
    expect((await call('GET', '/v1/me/vehicle', l.body.token)).body).toMatchObject({ vehicle: v });
  });

  it('corridas: grava, reenviar não duplica, lista no período, apaga; outro usuário não mexe', async () => {
    const ana = (await call('POST', '/v1/auth/login', undefined, { email: 'ana@exemplo.com', password: 'motorista123' })).body.token;
    const id = '0b5f3b0e-2a5d-4c1e-9a7b-3f1d2c4e5a6b';
    const corrida = { startedAt: '2026-12-05T16:40:00-03:00', platform: 'Uber', amount: 24.9, distanceKm: 8.4, pickupKm: 1.2, minutes: 22, origin: 'manual' };
    expect((await call('PUT', `/v1/rides/${id}`, ana, corrida)).body.ride).toMatchObject({ id, amount: 24.9, distanceKm: 8.4, pickupKm: 1.2 });
    await call('PUT', `/v1/rides/${id}`, ana, { ...corrida, amount: 25.9 });
    const lista = await call('GET', '/v1/rides?from=2026-12-05T00:00:00-03:00&to=2026-12-06T00:00:00-03:00', ana);
    expect(lista.body.rides).toHaveLength(1);
    expect(lista.body.rides[0].amount).toBe(25.9);

    const outro = (await call('POST', '/v1/users')).body.token;
    expect((await call('PUT', `/v1/rides/${id}`, outro, corrida)).status).toBe(404);
    expect((await call('DELETE', `/v1/rides/${id}`, outro)).status).toBe(404);

    expect((await call('DELETE', `/v1/rides/${id}`, ana)).status).toBe(204);
    expect((await call('GET', '/v1/rides?from=2026-12-05T00:00:00-03:00&to=2026-12-06T00:00:00-03:00', ana)).body.rides).toHaveLength(0);
  });
});
