import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import type { Db } from '../src/db';
import { offsetM } from '../src/domain/geo';
import { createOverpassClient, importOsmAreas, parseOverpass, resumoOsm, type OsmPosto, type OverpassClient } from '../src/importers/osm';
import { runWeekly } from '../src/jobs/weekly';
import { CONSOLACAO, NOVO_GOOGLE, NOW, PAULISTA, createTestDb, fakePlacesClient, fixture } from './helpers';

const postosOsm: OsmPosto[] = [
  {
    // casa com a ANP 11111111000111 pelo CEP + número
    id: 'node/1',
    ...offsetM(PAULISTA, 5, 5),
    tags: { amenity: 'fuel', brand: 'Ipiranga', 'addr:street': 'Avenida Paulista', 'addr:housenumber': '1000', 'addr:postcode': '01310-100' },
  },
  {
    id: 'way/2',
    ...CONSOLACAO,
    tags: { amenity: 'fuel', name: 'Shell Consolação', 'addr:street': 'Rua da Consolação', 'addr:housenumber': '500', 'addr:postcode': '01301000' },
  },
  {
    // sem CEP: vira posto novo do OSM, e depois o Google o encontra por proximidade
    id: 'node/3',
    ...offsetM(NOVO_GOOGLE, 10, 0),
    tags: { amenity: 'fuel', name: 'Posto Independente' },
  },
  {
    // CNPJ na tag: casa direto com a ANP 33333333000133
    id: 'node/4',
    ...offsetM(PAULISTA, -900, 300),
    tags: { amenity: 'fuel', brand: 'Ale', 'ref:vatin': '33.333.333/0001-33' },
  },
];

const clienteFalso = (lista: OsmPosto[] = postosOsm): OverpassClient & { chamadas: number } => {
  const c = { chamadas: 0, async postos() { c.chamadas++; return lista; } };
  return c;
};

describe('OSM: leitura do Overpass', () => {
  it('lê node e way (centro) e ignora elemento sem coordenada', () => {
    const r = parseOverpass({
      elements: [
        { type: 'node', id: 1, lat: -23.5, lon: -46.6, tags: { amenity: 'fuel' } },
        { type: 'way', id: 2, center: { lat: -23.6, lon: -46.7 } },
        { type: 'relation', id: 3 },
      ],
    });
    expect(r).toEqual([
      { id: 'node/1', lat: -23.5, lng: -46.6, tags: { amenity: 'fuel' } },
      { id: 'way/2', lat: -23.6, lng: -46.7, tags: {} },
    ]);
  });

  it('extrai nome, CEP e CNPJ das tags', () => {
    expect(resumoOsm(postosOsm[0]!)).toMatchObject({ nome: 'Ipiranga', marca: 'Ipiranga', cep: '01310100', endereco: 'Avenida Paulista, 1000', cnpj: null });
    expect(resumoOsm(postosOsm[3]!).cnpj).toBe('33333333000133');
  });

  it('monta a consulta do Overpass com raio e centro', async () => {
    let corpo = '';
    const fetchFalso = (async (_url: string, init: RequestInit) => {
      corpo = decodeURIComponent(String(init.body));
      return new Response(JSON.stringify({ elements: [] }), { status: 200 });
    }) as unknown as typeof fetch;
    await createOverpassClient(fetchFalso).postos(PAULISTA, 3000);
    expect(corpo).toContain('nwr["amenity"="fuel"](around:3000,-23.5646,-46.6527)');
  });
});

describe('OSM: limite do Overpass', () => {
  it('repete com espera quando o servidor pede (429) e desiste depois', async () => {
    const esperas: number[] = [];
    let chamadas = 0;
    const respostas = [
      new Response('cheio', { status: 429, headers: { 'Retry-After': '2' } }),
      new Response('ocupado', { status: 504 }),
      new Response(JSON.stringify({ elements: [{ type: 'node', id: 9, lat: 1, lon: 2 }] }), { status: 200 }),
    ];
    const fetchFalso = (async () => respostas[chamadas++]!) as unknown as typeof fetch;
    const r = await createOverpassClient(fetchFalso, 'x', { dormir: async (ms) => void esperas.push(ms) }).postos(PAULISTA, 100);
    expect(r).toHaveLength(1);
    expect(esperas).toEqual([2000, 15000]);

    chamadas = 0;
    const sempre429 = (async () => new Response('cheio', { status: 429 })) as unknown as typeof fetch;
    await expect(createOverpassClient(sempre429, 'x', { tentativas: 2, dormir: async () => {} }).postos(PAULISTA, 100)).rejects.toThrow('429');
  });

  it('erro do OSM não derruba o job semanal', async () => {
    const db = await createTestDb();
    await db.query('insert into areas (name, lat, lng, radius_m) values ($1, $2, $3, $4)', ['Paulista', PAULISTA.lat, PAULISTA.lng, 2000]);
    const quebrado: OverpassClient = { postos: async () => { throw new Error('Overpass HTTP 429'); } };
    const r = await runWeekly(db, { now: NOW, registrySource: fixture('anp-cadastro.csv'), priceSources: [fixture('anp-precos.csv')], osm: quebrado, googleMaxRequests: 0 });
    expect(r.osm).toMatchObject({ erro: expect.stringContaining('429') });
    expect(r.expired).toBe(0);
    const { rows } = await db.query(`select job, error from import_runs where job = 'osm'`);
    expect(rows[0]!.error).toContain('429');
    await db.close();
  });
});

describe('OSM: importação no banco', () => {
  let db: Db;
  beforeEach(async () => {
    db = await createTestDb();
    await db.query('insert into areas (name, lat, lng, radius_m) values ($1, $2, $3, $4)', ['Paulista', PAULISTA.lat, PAULISTA.lng, 2000]);
  });
  afterEach(async () => {
    await db.close();
  });

  it('dá localização aos postos da ANP, cria os que faltam e o Google não duplica', async () => {
    const r = await runWeekly(db, {
      now: NOW,
      registrySource: fixture('anp-cadastro.csv'),
      priceSources: [fixture('anp-precos.csv')],
      osm: clienteFalso(),
      osmPausaMs: 0,
      places: fakePlacesClient(),
      googleMaxRequests: 10,
    });
    expect(r.osm).toMatchObject({ areas: 1, postos: 4, cep: 2, cnpj: 1, criado: 1 });
    // g-paulista e g-consolacao casam por CEP; g-novo casa com o posto do OSM por proximidade
    expect(r.google).toMatchObject({ matched: 3, created: 0 });

    const { rows } = await db.query(
      'select cnpj, osm_id, google_place_id, location_source, source from stations where lat is not null order by id',
    );
    expect(rows).toEqual([
      { cnpj: '11111111000111', osm_id: 'node/1', google_place_id: 'g-paulista', location_source: 'google', source: 'anp' },
      { cnpj: '22222222000122', osm_id: 'way/2', google_place_id: 'g-consolacao', location_source: 'google', source: 'anp' },
      { cnpj: '33333333000133', osm_id: 'node/4', google_place_id: null, location_source: 'osm', source: 'anp' },
      { cnpj: null, osm_id: 'node/3', google_place_id: 'g-novo', location_source: 'google', source: 'osm' },
    ]);
  });

  it('sem CEP, casa por rua + número só na cidade dos vizinhos', async () => {
    await runWeekly(db, { now: NOW, registrySource: fixture('anp-cadastro.csv'), priceSources: [fixture('anp-precos.csv')], osm: clienteFalso(), osmPausaMs: 0, googleMaxRequests: 0 });
    // mesmo endereço em Campinas (não pode casar) e em São Paulo (cidade dos vizinhos já localizados)
    await db.query(
      `insert into stations (cnpj, name, address, uf, municipality, source) values
         ('77777777000177', 'POSTO CAMPINAS LTDA', 'RUA FREI CANECA, 120', 'SP', 'CAMPINAS', 'anp'),
         ('66666666000166', 'AUTO POSTO FREI CANECA LTDA', 'RUA FREI CANECA, 120', 'SP', 'SAO PAULO', 'anp')`,
    );
    const semCep: OsmPosto = { id: 'node/5', ...offsetM(PAULISTA, 300, -200), tags: { amenity: 'fuel', brand: 'Shell', 'addr:street': 'Rua Frei Caneca', 'addr:housenumber': '120' } };
    const r = await importOsmAreas(db, clienteFalso([semCep]), { now: NOW, pausaMs: 0 });
    expect(r).toMatchObject({ rua: 1, criado: 0 });
    const { rows } = await db.query(`select cnpj from stations where osm_id = 'node/5'`);
    expect(rows).toEqual([{ cnpj: '66666666000166' }]);

    // número diferente: não casa, vira posto só do OSM
    const outro: OsmPosto = { id: 'node/6', ...offsetM(PAULISTA, 320, -200), tags: { amenity: 'fuel', 'addr:street': 'Rua Frei Caneca', 'addr:housenumber': '999' } };
    expect(await importOsmAreas(db, clienteFalso([outro]), { now: NOW, pausaMs: 0 })).toMatchObject({ criado: 1 });
  });

  it('posto que só o OSM conhecia é fundido ao da ANP quando o par aparece', async () => {
    const opts = { now: NOW, registrySource: fixture('anp-cadastro.csv'), priceSources: [fixture('anp-precos.csv')], googleMaxRequests: 0 };
    await runWeekly(db, opts);
    // simula o bug antigo: posto da ANP sem CEP, então o OSM cria um posto separado
    await db.query(`update stations set cep = null where cnpj = '11111111000111'`);
    const r1 = await importOsmAreas(db, clienteFalso([postosOsm[0]!]), { now: NOW, pausaMs: 0 });
    expect(r1).toMatchObject({ criado: 1 });
    const { rows: [soOsm] } = await db.query<{ id: number }>(`select id from stations where osm_id = 'node/1'`);
    await db.query(
      `insert into price_observations (station_id, fuel, price_milli, source, observed_at) values ($1, 'ETANOL', 4199, 'user', $2)`,
      [soOsm!.id, NOW],
    );

    // CEP corrigido: na próxima rodada os dois viram um só, levando o preço junto
    await db.query(`update stations set cep = '01310100' where cnpj = '11111111000111'`);
    const r2 = await importOsmAreas(db, clienteFalso([postosOsm[0]!]), { now: NOW, pausaMs: 0 });
    expect(r2).toMatchObject({ reconciliado: 1, criado: 0 });
    const { rows } = await db.query(`select id, cnpj, osm_id, location_source from stations where osm_id = 'node/1'`);
    expect(rows).toEqual([{ id: expect.any(Number), cnpj: '11111111000111', osm_id: 'node/1', location_source: 'osm' }]);
    const { rows: precos } = await db.query(`select fuel, source from price_observations where station_id = $1 order by fuel, source`, [rows[0]!.id]);
    expect(precos).toContainEqual({ fuel: 'ETANOL', source: 'user' });
    expect((await db.query('select 1 from stations where id = $1', [soOsm!.id])).rows).toHaveLength(0);
  });

  it('rodar de novo só religa, e não passa por cima de localização da comunidade', async () => {
    await runWeekly(db, { now: NOW, registrySource: fixture('anp-cadastro.csv'), priceSources: [fixture('anp-precos.csv')], osm: clienteFalso(), osmPausaMs: 0, googleMaxRequests: 0 });
    await db.query(`update stations set lat = 1, lng = 1, location_source = 'community' where osm_id = 'node/4'`);
    const r2 = await importOsmAreas(db, clienteFalso(), { now: NOW, pausaMs: 0 });
    expect(r2).toMatchObject({ postos: 4, ligado: 4, criado: 0 });
    const { rows } = await db.query(`select lat, location_source from stations where osm_id = 'node/4'`);
    expect(rows[0]).toEqual({ lat: 1, location_source: 'community' });
  });
});
