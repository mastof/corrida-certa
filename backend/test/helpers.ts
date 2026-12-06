import { fileURLToPath } from 'node:url';
import { createPgliteDb, migrate, type Db } from '../src/db';
import type { GooglePlace, PlacesClient } from '../src/importers/google';

export const fixture = (name: string) => fileURLToPath(new URL(`./fixtures/${name}`, import.meta.url));

export async function createTestDb(): Promise<Db> {
  const db = await createPgliteDb();
  await migrate(db);
  return db;
}

/** "Agora" fixo dos testes: sexta 05/12/2026 12:00 em Brasília. */
export const NOW = new Date('2026-12-05T12:00:00-03:00');
export const hoursLater = (h: number, from = NOW) => new Date(from.getTime() + h * 3_600_000);

export const PAULISTA = { lat: -23.5646, lng: -46.6527 };
export const CONSOLACAO = { lat: -23.5531, lng: -46.6602 };
export const NOVO_GOOGLE = { lat: -23.5600, lng: -46.6550 };

export const googlePlaces: GooglePlace[] = [
  {
    id: 'g-paulista',
    displayName: { text: 'Posto Ipiranga Paulista' },
    formattedAddress: 'Av. Paulista, 1000 - Bela Vista, São Paulo - SP, 01310-100, Brasil',
    location: { latitude: PAULISTA.lat, longitude: PAULISTA.lng },
    fuelOptions: {
      fuelPrices: [
        { type: 'REGULAR_UNLEADED', price: { currencyCode: 'BRL', units: '6', nanos: 199_000_000 }, updateTime: '2026-12-04T10:00:00Z' },
        { type: 'SP95', price: { currencyCode: 'BRL', units: '7', nanos: 0 }, updateTime: '2026-12-04T10:00:00Z' },
      ],
    },
  },
  {
    // Mesmo CEP de dois postos da ANP; o número 500 decide.
    id: 'g-consolacao',
    displayName: { text: 'Shell Consolação' },
    formattedAddress: 'R. da Consolação, 500 - Consolação, São Paulo - SP, 01301-000, Brasil',
    location: { latitude: CONSOLACAO.lat, longitude: CONSOLACAO.lng },
  },
  {
    id: 'g-novo',
    displayName: { text: 'Posto Independente' },
    formattedAddress: 'Rua Sem Cadastro, 77 - São Paulo - SP, 01999-999, Brasil',
    location: { latitude: NOVO_GOOGLE.lat, longitude: NOVO_GOOGLE.lng },
  },
];

export function fakePlacesClient(places: GooglePlace[] = googlePlaces): PlacesClient & { calls: number } {
  const client = {
    calls: 0,
    async searchNearby() {
      client.calls++;
      return places;
    },
  };
  return client;
}
