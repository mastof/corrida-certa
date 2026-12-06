/*
 * Planos do Corrida Certa Pro e a parte que a loja fica.
 *
 * Google Play: 15% de toda assinatura com renovação automática (desde 2022,
 * em qualquer faixa de receita). Apple App Store (se um dia houver iOS): 15%
 * no Small Business Program ou a partir do 2º ano de cada assinante; 30% no
 * 1º ano fora do programa. O preço que a pessoa paga é o da loja; o que chega
 * é o líquido, antes dos impostos da empresa (que dependem do regime fiscal).
 */

export const TAXA_LOJA = {
  play: 0.15,
  appleSmallBusiness: 0.15,
  appleSemPrograma: 0.3,
} as const;

export const PRODUTO_PRO = 'corrida_certa_pro';
export const OFERTA_TESTE = 'teste-7-dias';
export const DIAS_TESTE = 7;

export type Plano = 'mensal' | 'anual';

/** Preço de tabela em reais (o que a pessoa paga na Play Store). */
export const PLANOS: Record<Plano, { preco: number; meses: number }> = {
  mensal: { preco: 9.9, meses: 1 },
  anual: { preco: 79.9, meses: 12 },
};

const centavos = (v: number) => Math.round(v * 100) / 100;

/** O que chega depois da taxa da loja. */
export const liquido = (preco: number, taxa: number = TAXA_LOJA.play) => centavos(preco * (1 - taxa));

/** Receita líquida por mês de um assinante do plano (o anual dividido por 12). */
export const liquidoPorMes = (plano: Plano, taxa: number = TAXA_LOJA.play) => centavos(liquido(PLANOS[plano].preco, taxa) / PLANOS[plano].meses);

/** Desconto do anual sobre 12 meses do mensal, em %. */
export const descontoAnual = () => Math.round((1 - PLANOS.anual.preco / (PLANOS.mensal.preco * 12)) * 100);
