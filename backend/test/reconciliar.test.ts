import { describe, expect, it } from 'vitest';
import { bandeira, carregarMunicipios, cidadesProximas, proporLigacoes, type Municipio, type PostoAnp, type PostoOsm } from '../src/importers/reconciliar';

const SP: Municipio = { uf: 'SP', nome: 'São Paulo', lat: -23.5329, lng: -46.6395 };
const OSASCO: Municipio = { uf: 'SP', nome: 'Osasco', lat: -23.5324, lng: -46.7916 };
const ITU: Municipio = { uf: 'SP', nome: 'Itu', lat: -23.2544, lng: -47.2927 };
const CIDADES = [SP, OSASCO, ITU];

const osm = (id: number, o: Partial<PostoOsm>): PostoOsm => ({ id, name: 'Posto', brand: null, address: null, lat: -23.55, lng: -46.64, ...o });
const anp = (id: number, o: Partial<PostoAnp>): PostoAnp => ({ id, name: 'AUTO POSTO X LTDA', brand: null, address: null, uf: 'SP', municipality: 'SAO PAULO', ...o });

describe('ligação OSM ↔ ANP por cidade e bandeira', () => {
  it('bandeira tem forma única', () => {
    expect(bandeira('PETROBRAS DISTRIBUIDORA S.A.')).toBe('BR');
    expect(bandeira('Vibra Energia')).toBe('BR');
    expect(bandeira('Raízen')).toBe('SHELL');
    expect(bandeira('Shell')).toBe('SHELL');
    expect(bandeira('BANDEIRA BRANCA')).toBeNull();
    expect(bandeira(null)).toBeNull();
    // desconhecida não vira "bandeira" pela primeira palavra
    expect(bandeira('AUTO POSTO X LTDA')).toBeNull();
    expect(bandeira('Rede Graal')).toBeNull();
  });

  it('a base do IBGE tem as sedes e acha a cidade mais próxima', () => {
    const m = carregarMunicipios();
    expect(m.length).toBeGreaterThan(5500);
    expect(cidadesProximas({ lat: -23.55, lng: -46.64 }, m, 1)[0]!.nome).toBe('São Paulo');
  });

  it('liga pela rua e número na cidade certa', () => {
    const r = proporLigacoes(
      [osm(1, { name: 'Posto Ipiranga', brand: 'Ipiranga', address: 'Rua Augusta, 1200' })],
      [anp(10, { name: 'AUTO POSTO AUGUSTA LTDA', brand: 'IPIRANGA', address: 'RUA AUGUSTA, 1200' }), anp(11, { brand: 'IPIRANGA', address: 'AV PAULISTA, 900' })],
      CIDADES,
    );
    expect(r).toEqual([expect.objectContaining({ osm: 1, anp: 10, como: 'nome_rua' })]);
  });

  it('liga pelo nome próprio quando não há rua', () => {
    const r = proporLigacoes([osm(1, { name: 'Posto Bandeirantes', brand: 'Shell' })], [anp(10, { name: 'AUTO POSTO BANDEIRANTES LTDA', brand: 'RAIZEN' }), anp(11, { name: 'POSTO MORUMBI', brand: 'RAIZEN' })], CIDADES);
    expect(r.map((l) => [l.osm, l.anp])).toEqual([[1, 10]]);
  });

  it('bandeiras diferentes nunca ligam', () => {
    const r = proporLigacoes([osm(1, { name: 'Posto Bandeirantes', brand: 'Shell', address: 'Rua Augusta, 1200' })], [anp(10, { name: 'AUTO POSTO BANDEIRANTES', brand: 'IPIRANGA', address: 'RUA AUGUSTA, 1200' })], CIDADES);
    expect(r).toEqual([]);
  });

  it('bandeira única na cidade liga um para um; com dois de cada lado, não arrisca', () => {
    const itu = { lat: -23.26, lng: -47.29 };
    const um = proporLigacoes([osm(1, { ...itu, name: 'Posto', brand: 'Ale' })], [anp(10, { municipality: 'ITU', brand: 'ALESAT' }), anp(11, { municipality: 'ITU', brand: 'IPIRANGA' })], CIDADES);
    expect(um).toEqual([expect.objectContaining({ osm: 1, anp: 10, como: 'bandeira' })]);
    const dois = proporLigacoes(
      [osm(1, { ...itu, brand: 'Ale' }), osm(2, { ...itu, lat: -23.27, brand: 'Ale' })],
      [anp(10, { municipality: 'ITU', brand: 'ALESAT' }), anp(11, { municipality: 'ITU', brand: 'ALESAT' })],
      CIDADES,
    );
    expect(dois).toEqual([]);
  });

  it('nome genérico ("Posto Ipiranga") sem rua não liga por nome', () => {
    const r = proporLigacoes([osm(1, { name: 'Posto Ipiranga', brand: 'Ipiranga' }), osm(2, { lat: -23.56, name: 'Posto Ipiranga', brand: 'Ipiranga' })], [anp(10, { name: 'POSTO IPIRANGA CENTRO', brand: 'IPIRANGA' })], CIDADES);
    expect(r).toEqual([]);
  });
});
