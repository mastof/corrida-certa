import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { buildServer } from '../src/api/server';
import type { Db } from '../src/db';
import { faltandoLegal, preencher } from '../src/legal/legal';
import { NOW, createTestDb } from './helpers';

const SECRET = 'segredo-de-teste-com-mais-de-32-caracteres';

describe('textos legais (puro)', () => {
  it('preenche os campos escapando HTML e marca o que falta', () => {
    const html = preencher('{{responsavel}} · {{documento}} · {{email}} · {{vigencia}}', { responsavel: 'Ana <Silva>', email: 'a@b.com' });
    expect(html).toContain('Ana &lt;Silva&gt;');
    expect(html).toContain('<mark>[preencher documento]</mark>');
    expect(html).toContain('a@b.com');
    expect(html).not.toContain('{{');
  });
  it('em atributo vai só texto, sem quebrar a tag', () => {
    expect(preencher('<a href="mailto:{{email}}">{{email}}</a>', {})).toBe('<a href="mailto:[preencher email]"><mark>[preencher email]</mark></a>');
    expect(preencher('<a href="mailto:{{email}}">x</a>', { email: 'a"b@c.d' })).toBe('<a href="mailto:a&quot;b@c.d">x</a>');
  });
  it('lista o que falta no .env (documento é opcional)', () => {
    expect(faltandoLegal({})).toEqual(['LEGAL_RESPONSAVEL', 'LEGAL_EMAIL']);
    expect(faltandoLegal({ responsavel: 'X', email: 'x@y.z' })).toEqual([]);
  });
  it('documento vazio some do texto, sem "[preencher]"', () => {
    expect(preencher('é {{responsavel}}{{documento_virgula}}. ({{documento_parenteses}})', { responsavel: 'Ana' })).toBe('é Ana. ()');
    expect(preencher('é {{responsavel}}{{documento_virgula}}.', { responsavel: 'Ana', documento: 'CNPJ 1' })).toBe('é Ana, CNPJ 1.');
  });
});

describe('páginas e apagar a conta pela API', () => {
  let db: Db;
  let app: ReturnType<typeof buildServer>;
  const call = async (method: 'GET' | 'POST' | 'PUT' | 'DELETE', url: string, token?: string, payload?: unknown) => {
    const res = await app.inject({ method, url, payload: payload as never, headers: token ? { authorization: `Bearer ${token}` } : {} });
    return { status: res.statusCode, headers: res.headers, text: res.body, body: res.body && res.headers['content-type']?.toString().includes('json') ? res.json() : null };
  };

  beforeAll(async () => {
    db = await createTestDb();
    app = buildServer({ db, appSecret: SECRET, clock: () => NOW, legal: { responsavel: 'Fulano de Tal', documento: 'CPF 123.456.789-00', email: 'privacidade@exemplo.com' } });
  });
  afterAll(async () => {
    await app.close();
    await db.close();
  });

  it('serve termos, privacidade e apagar conta, sem script e com os dados do responsável', async () => {
    for (const url of ['/termos', '/privacidade', '/conta/apagar']) {
      const r = await call('GET', url);
      expect(r.status).toBe(200);
      expect(r.headers['content-type']).toContain('text/html');
      expect(String(r.headers['content-security-policy'])).toContain("default-src 'none'");
      expect(r.text).not.toContain('<script');
      expect(r.text).not.toContain('{{');
      expect(r.text).not.toContain('[preencher');
      expect(r.text).toContain('privacidade@exemplo.com');
    }
    expect((await call('GET', '/privacidade')).text).toContain('Fulano de Tal');
  });

  it('conta com e-mail: senha errada não apaga (403, não 401) e a certa apaga tudo', async () => {
    const r = await call('POST', '/v1/auth/register', undefined, { email: 'bia@exemplo.com', password: 'motorista123' });
    const token = r.body.token as string;
    const id = r.body.user.id as string;
    await call('POST', '/v1/rides', token, {
      id: '7f1b5c2e-9a3d-4e8f-b6a1-0c2d3e4f5a6b', startedAt: NOW.toISOString(), platform: 'uber', amount: 25, distanceKm: 4.2, pickupKm: 0.5, minutes: 9, origin: 'manual',
    });

    expect((await call('DELETE', '/v1/me', token, {})).status).toBe(422);
    const errada = await call('DELETE', '/v1/me', token, { password: 'outra-senha' });
    expect(errada.status).toBe(403);
    expect(errada.body.error).toBe('wrong_password');
    expect((await call('GET', '/v1/me', token)).status).toBe(200);

    expect((await call('DELETE', '/v1/me', token, { password: 'motorista123' })).status).toBe(200);
    const { rows } = await db.query<{ email: string | null; banned: boolean }>('select email, banned from users where id = $1', [id]);
    expect(rows[0]).toMatchObject({ email: null, banned: true });
    expect((await db.query('select 1 from rides where user_id = $1', [id])).rows).toHaveLength(0);
    // o token antigo não vale mais e o e-mail fica livre para uma conta nova
    expect((await call('GET', '/v1/me', token)).status).toBe(401);
    expect((await call('POST', '/v1/auth/login', undefined, { email: 'bia@exemplo.com', password: 'motorista123' })).status).toBe(401);
    expect((await call('POST', '/v1/auth/register', undefined, { email: 'bia@exemplo.com', password: 'motorista456' })).status).toBe(201);
  });

  it('conta anônima apaga sem senha', async () => {
    const anon = await call('POST', '/v1/users');
    expect((await call('DELETE', '/v1/me', anon.body.token, {})).status).toBe(200);
    expect((await call('GET', '/v1/me', anon.body.token)).status).toBe(401);
  });
});
