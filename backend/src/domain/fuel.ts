export const FUELS = ['GASOLINA', 'GASOLINA_ADITIVADA', 'ETANOL', 'DIESEL', 'DIESEL_S10', 'GNV'] as const;
export type Fuel = (typeof FUELS)[number];

export const isFuel = (v: unknown): v is Fuel => FUELS.includes(v as Fuel);

/** Valores da coluna "Produto" dos CSVs de preços da ANP (conferidos em dez/2026). */
export const ANP_PRODUCT_TO_FUEL: Readonly<Record<string, Fuel>> = {
  GASOLINA: 'GASOLINA',
  'GASOLINA ADITIVADA': 'GASOLINA_ADITIVADA',
  ETANOL: 'ETANOL',
  DIESEL: 'DIESEL',
  'DIESEL S10': 'DIESEL_S10',
  GNV: 'GNV',
};

/**
 * Enum FuelType do Google Places (New) -> combustível brasileiro.
 * ATENÇÃO: o Google não documenta o mapeamento para o Brasil. Confira com
 * respostas reais de postos brasileiros antes de confiar (ver README).
 */
export const GOOGLE_FUEL_TO_FUEL: Readonly<Partial<Record<string, Fuel>>> = {
  REGULAR_UNLEADED: 'GASOLINA',
  PREMIUM: 'GASOLINA_ADITIVADA',
  E100: 'ETANOL',
  DIESEL: 'DIESEL',
  DIESEL_PLUS: 'DIESEL_S10',
  METHANE: 'GNV',
};

/** Limites absolutos de preço (R$ por litro ou m³, em milésimos). Fora disso é recusado. */
export const PRICE_BOUNDS_MILLI: Readonly<Record<Fuel, readonly [number, number]>> = {
  GASOLINA: [3000, 15000],
  GASOLINA_ADITIVADA: [3000, 15000],
  ETANOL: [2000, 12000],
  DIESEL: [3000, 15000],
  DIESEL_S10: [3000, 15000],
  GNV: [2000, 12000],
};
