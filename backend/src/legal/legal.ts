import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import type { FastifyInstance } from 'fastify';

/*
 * Termos de uso, política de privacidade e "apagar sua conta" (LGPD; a Google
 * Play exige a política e uma página na web para pedir a exclusão da conta).
 * O texto mora em src/legal/*.html; quem responde pelos dados (nome, CPF/CNPJ,
 * e-mail) vem do .env, para o mesmo texto servir em qualquer servidor.
 */

const PASTA = fileURLToPath(new URL('./', import.meta.url));

/** Data desta versão dos textos (mude junto quando mudar algo importante). */
export const VIGENCIA_LEGAL = '06/12/2026';

export interface DadosLegais {
  /** Nome ou razão social de quem responde pelos dados. */
  responsavel?: string;
  /** Opcional: "CNPJ 00.000.000/0001-00". Pessoa física pode deixar vazio (o CPF ficaria público na página). */
  documento?: string;
  /** E-mail de contato e do encarregado (LGPD art. 41). */
  email?: string;
}

const PAGINAS = {
  '/termos': { arquivo: 'termos.html', titulo: 'Termos de uso' },
  '/privacidade': { arquivo: 'privacidade.html', titulo: 'Política de privacidade' },
  '/conta/apagar': { arquivo: 'apagar-conta.html', titulo: 'Apagar sua conta' },
} as const;

/** O que falta preencher no .env (vazio = pronto para publicar). */
export function faltandoLegal(d: DadosLegais): string[] {
  return [
    !d.responsavel && 'LEGAL_RESPONSAVEL',
    !d.email && 'LEGAL_EMAIL',
  ].filter((x): x is string => !!x);
}

function escapar(t: string): string {
  return t.replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[c]!);
}

/** Troca {{campo}} pelos dados (escapados); o que faltar aparece marcado, nunca em branco. */
export function preencher(html: string, d: DadosLegais): string {
  const valores: Record<string, string | undefined> = {
    responsavel: d.responsavel,
    documento: d.documento,
    // opcionais: vazio some do texto em vez de virar "[preencher]"
    documento_virgula: d.documento ? `, ${d.documento}` : '',
    documento_parenteses: d.documento ? ` (${d.documento})` : '',
    email: d.email,
    vigencia: VIGENCIA_LEGAL,
  };
  const texto = (campo: string) => escapar(valores[campo] ?? `[preencher ${campo}]`);
  // dentro de atributo (href="mailto:{{email}}") vai só texto: a marca <mark> quebraria a tag
  const nosAtributos = html.replace(/="[^"]*"/g, (atributo) => atributo.replace(/\{\{(\w+)\}\}/g, (_, campo: string) => texto(campo)));
  return nosAtributos.replace(/\{\{(\w+)\}\}/g, (_, campo: string) =>
    valores[campo] ? texto(campo) : valores[campo] === '' ? '' : `<mark>[preencher ${campo}]</mark>`);
}

const ESTILO = `
:root{--fundo:#f1efea;--superficie:#faf9f6;--tinta:#16171a;--tinta2:#45474b;--linha:rgba(22,23,26,.14);--acao:#e5ae14;--acao-tinta:#7a5900;--info:#2a5ca8}
@media (prefers-color-scheme:dark){:root{--fundo:#101113;--superficie:#18191c;--tinta:#f0efe9;--tinta2:#b9b8b2;--linha:rgba(240,239,233,.16);--acao-tinta:#f0c02e;--info:#8fb4f0}}
*{box-sizing:border-box}
body{margin:0;background:var(--fundo);color:var(--tinta);font:17px/1.6 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
main{max-width:46rem;margin:0 auto;padding:2rem 1.25rem 4rem}
.sobrelinha{display:flex;align-items:center;gap:.75rem;margin:0;color:var(--acao-tinta);font-weight:700;letter-spacing:.08em;text-transform:uppercase;font-size:.85rem}
.sobrelinha::before{content:"";width:2rem;height:.3rem;border-radius:1rem;background:var(--acao)}
h1{font-size:2.4rem;line-height:1.1;margin:.5rem 0 1rem;letter-spacing:-.03em}
.ponto{color:var(--acao-tinta)}
h2{font-size:1.25rem;margin:2.25rem 0 .5rem}
.resumo{font-size:1.1rem;color:var(--tinta2)}
a{color:var(--info)}
ul,ol{padding-left:1.25rem}li{margin:.35rem 0}
table{width:100%;border-collapse:collapse;margin:1rem 0;font-size:.95rem;background:var(--superficie)}
th,td{text-align:left;vertical-align:top;padding:.6rem .7rem;border:1px solid var(--linha)}
th{font-size:.8rem;text-transform:uppercase;letter-spacing:.06em;color:var(--tinta2)}
mark{background:#ffd54d;color:#16171a;padding:0 .2rem}
.rodape{margin-top:2.5rem;color:var(--tinta2)}
@media (max-width:40rem){table,thead,tbody,tr,th,td{display:block}thead{display:none}td{border-width:0 1px}tr{border-top:1px solid var(--linha);margin-bottom:.75rem}td:last-child{border-bottom:1px solid var(--linha);color:var(--tinta2);font-size:.85rem}}
`;

export function paginaLegal(caminho: keyof typeof PAGINAS, d: DadosLegais): string {
  const p = PAGINAS[caminho];
  const corpo = preencher(readFileSync(`${PASTA}${p.arquivo}`, 'utf8'), d);
  return `<!doctype html>
<html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>${p.titulo} · Corrida Certa</title><style>${ESTILO}</style></head>
<body><main>${corpo}</main></body></html>`;
}

/** GET /termos, /privacidade e /conta/apagar (HTML simples, sem script). */
export function registrarPaginasLegais(app: FastifyInstance, d: DadosLegais): void {
  for (const caminho of Object.keys(PAGINAS) as (keyof typeof PAGINAS)[]) {
    app.get(caminho, async (_req, reply) =>
      reply
        .type('text/html; charset=utf-8')
        .header('Content-Security-Policy', "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'")
        .header('X-Content-Type-Options', 'nosniff')
        .header('Referrer-Policy', 'no-referrer')
        .header('Cache-Control', 'public, max-age=3600')
        .send(paginaLegal(caminho, d)),
    );
  }
}
