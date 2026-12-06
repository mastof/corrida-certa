/**
 * Envio de e-mail. O projeto não escolhe provedor: em produção, aponte
 * MAIL_WEBHOOK_URL para qualquer serviço que receba `{ to, subject, text }`
 * por POST (um provedor de e-mail, uma automação, um relay próprio). Sem
 * isso, em desenvolvimento o código aparece no log do servidor.
 */
export interface Correio {
  readonly configurado: boolean;
  enviar(para: string, assunto: string, texto: string): Promise<void>;
}

export class CorreioWebhook implements Correio {
  readonly configurado = true;
  constructor(private readonly url: string, private readonly token?: string) {}

  async enviar(para: string, assunto: string, texto: string): Promise<void> {
    const res = await fetch(this.url, {
      method: 'POST',
      headers: { 'content-type': 'application/json', ...(this.token ? { authorization: `Bearer ${this.token}` } : {}) },
      body: JSON.stringify({ to: para, subject: assunto, text: texto }),
      signal: AbortSignal.timeout(10_000),
    });
    if (!res.ok) throw new Error(`webhook de e-mail respondeu ${res.status}`);
  }
}

/** Desenvolvimento: escreve no log. Nunca usar em produção (o código vazaria no log). */
export class CorreioNoLog implements Correio {
  readonly configurado = false;
  constructor(private readonly log: (msg: string) => void = (m) => console.warn(m)) {}

  async enviar(para: string, assunto: string, texto: string): Promise<void> {
    this.log(`[e-mail de desenvolvimento] para ${para} · ${assunto}\n${texto}`);
  }
}

/** Para testes: guarda o que foi enviado. */
export class CorreioNaMemoria implements Correio {
  readonly configurado = true;
  readonly enviados: { para: string; assunto: string; texto: string }[] = [];
  async enviar(para: string, assunto: string, texto: string): Promise<void> {
    this.enviados.push({ para, assunto, texto });
  }
}
