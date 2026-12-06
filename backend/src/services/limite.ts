/**
 * Limite de tentativas em memória (janela deslizante). Serve para uma
 * instância só do servidor; com várias, troque por uma tabela ou Redis.
 */
export class Limitador {
  private marcas = new Map<string, number[]>();
  private registros = 0;

  constructor(private readonly maximo: number, private readonly janelaMs: number, private readonly agora: () => number = Date.now) {}

  private vivas(chave: string): number[] {
    const corte = this.agora() - this.janelaMs;
    const lista = (this.marcas.get(chave) ?? []).filter((t) => t > corte);
    if (lista.length) this.marcas.set(chave, lista);
    else this.marcas.delete(chave);
    return lista;
  }

  /** Já passou do limite? Devolve em quantos ms libera (0 = pode tentar). */
  esperaMs(chave: string): number {
    const lista = this.vivas(chave);
    if (lista.length < this.maximo) return 0;
    return Math.max(0, lista[0]! + this.janelaMs - this.agora());
  }

  registrar(chave: string): void {
    // de vez em quando joga fora as chaves velhas (e-mails e IPs que não voltaram)
    if (++this.registros % 1000 === 0) for (const k of [...this.marcas.keys()]) this.vivas(k);
    const lista = this.vivas(chave);
    lista.push(this.agora());
    this.marcas.set(chave, lista);
  }

  limpar(chave: string): void {
    this.marcas.delete(chave);
  }
}

/** Cota de bytes por chave numa janela deslizante (ex.: espaço dos relatórios de erro por IP por dia). */
export class CotaDeBytes {
  private usos = new Map<string, { t: number; bytes: number }[]>();
  private registros = 0;

  constructor(private readonly maximo: number, private readonly janelaMs: number, private readonly agora: () => number = Date.now) {}

  private vivos(chave: string) {
    const corte = this.agora() - this.janelaMs;
    const lista = (this.usos.get(chave) ?? []).filter((u) => u.t > corte);
    if (lista.length) this.usos.set(chave, lista);
    else this.usos.delete(chave);
    return lista;
  }

  /** Cabe mais `bytes`? */
  cabe(chave: string, bytes: number): boolean {
    return this.vivos(chave).reduce((s, u) => s + u.bytes, 0) + bytes <= this.maximo;
  }

  registrar(chave: string, bytes: number): void {
    if (++this.registros % 1000 === 0) for (const k of [...this.usos.keys()]) this.vivos(k);
    const lista = this.vivos(chave);
    lista.push({ t: this.agora(), bytes });
    this.usos.set(chave, lista);
  }
}

/** "Espere 12 minutos": arredonda para cima, nunca "0 minutos". */
export function minutosDeEspera(ms: number): number {
  return Math.max(1, Math.ceil(ms / 60_000));
}
