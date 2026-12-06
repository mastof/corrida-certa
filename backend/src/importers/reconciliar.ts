import { readFileSync } from 'node:fs';
import type { Db } from '../db';
import { distanceM, type LatLng } from '../domain/geo';
import { matchScore, normalize, tokens } from './matching';
import { fundirPostos } from './osm';

/*
 * Liga os postos que só o OpenStreetMap conhece (têm lugar no mapa, não têm
 * preço) aos postos da ANP que ainda não têm lugar (têm preço, não têm
 * coordenada). No Brasil o OSM quase nunca traz CNPJ nem CEP, então a ligação
 * é pela cidade (sede mais próxima, do IBGE) + bandeira + nome e rua.
 */

export interface Municipio {
  uf: string;
  nome: string;
  lat: number;
  lng: number;
}

/** Sedes dos 5.570 municípios (IBGE, via kelvins/municipios-brasileiros, MIT). */
export function carregarMunicipios(): Municipio[] {
  const arq = JSON.parse(readFileSync(new URL('../data/municipios.json', import.meta.url), 'utf8')) as { municipios: [string, string, number, number][] };
  return arq.municipios.map(([uf, nome, lat, lng]) => ({ uf, nome, lat, lng }));
}

export const chaveCidade = (uf: string | null | undefined, municipio: string | null | undefined) => `${normalize(uf)}|${normalize(municipio)}`;

/**
 * As cidades cujas sedes estão mais perto do ponto. O posto fica numa delas
 * quase sempre (a sede mais próxima pode ser a do vizinho na divisa, por isso
 * olhamos 3).
 */
export function cidadesProximas(loc: LatLng, municipios: Municipio[], n = 3, maxKm = 60): Municipio[] {
  // filtro grosso por caixa (1 grau ~ 111 km) antes da distância de verdade
  const graus = maxKm / 100;
  return municipios
    .filter((m) => Math.abs(m.lat - loc.lat) <= graus && Math.abs(m.lng - loc.lng) <= graus * 1.2)
    .map((m) => ({ m, d: distanceM(loc, m) }))
    .filter((x) => x.d <= maxKm * 1000)
    .sort((a, b) => a.d - b.d)
    .slice(0, n)
    .map((x) => x.m);
}

/**
 * Bandeira em forma única: "Petrobras Distribuidora", "BR", "Vibra" → BR.
 * null = sem bandeira ou desconhecida ("AUTO POSTO X" não é bandeira: não pode
 * impedir a ligação com um posto de bandeira conhecida).
 */
export function bandeira(s: string | null | undefined): string | null {
  const t = normalize(s);
  if (!t || /\bBRANCA\b/.test(t)) return null;
  if (/PETROBRAS|\bVIBRA\b|^BR\b|\bBR MANIA\b/.test(t)) return 'BR';
  if (/IPIRANGA/.test(t)) return 'IPIRANGA';
  if (/SHELL|RAIZEN/.test(t)) return 'SHELL';
  if (/\bALE\b|ALESAT/.test(t)) return 'ALE';
  if (/\bTOTAL\b|TOTALENERGIES/.test(t)) return 'TOTAL';
  if (/\bSABBA\b/.test(t)) return 'SABBA';
  if (/\bCHARRUA\b/.test(t)) return 'CHARRUA';
  if (/\bATEM\b/.test(t)) return 'ATEM';
  if (/\bRODOIL\b/.test(t)) return 'RODOIL';
  if (/\bTEXACO\b/.test(t)) return 'TEXACO';
  if (/\bMEGA\b/.test(t)) return 'MEGA';
  return null;
}

/** Bandeiras conhecidas: palavra de bandeira no nome ("Posto Shell") não conta como nome próprio. */
const BANDEIRAS = new Set(["BR", "IPIRANGA", "SHELL", "ALE", "TOTAL", "SABBA", "CHARRUA", "ATEM", "RODOIL", "TEXACO", "MEGA"]);

export interface PostoOsm { id: number; name: string; brand: string | null; address: string | null; lat: number; lng: number }
export interface PostoAnp { id: number; name: string; brand: string | null; address: string | null; uf: string; municipality: string }

export interface Ligacao { osm: number; anp: number; pontos: number; como: 'nome_rua' | 'bandeira' }

/**
 * Propõe as ligações. Regras, da mais forte para a mais fraca:
 *  1. nome e/ou rua parecidos (mesma pontuação do casamento com o Google:
 *     número + nome + rua), com vantagem clara sobre o 2º colocado; bandeiras
 *     diferentes (as duas conhecidas) nunca ligam;
 *  2. bandeira única: na cidade só há UM posto da ANP sem lugar daquela
 *     bandeira e só UM posto do OSM daquela bandeira cuja sede mais próxima é
 *     a dessa cidade.
 * Cada posto da ANP liga com no máximo um do OSM (o de maior pontuação).
 */
export function proporLigacoes(osm: PostoOsm[], anp: PostoAnp[], municipios: Municipio[]): Ligacao[] {
  const porCidade = new Map<string, PostoAnp[]>();
  for (const a of anp) {
    const k = chaveCidade(a.uf, a.municipality);
    (porCidade.get(k) ?? porCidade.set(k, []).get(k)!).push(a);
  }
  const propostas: Ligacao[] = [];
  const cidadeDoOsm = new Map<number, string>();
  const restantes: PostoOsm[] = [];

  for (const o of osm) {
    const cidades = cidadesProximas(o, municipios);
    if (!cidades.length) continue;
    cidadeDoOsm.set(o.id, chaveCidade(cidades[0]!.uf, cidades[0]!.nome));
    const bo = bandeira(o.brand) ?? bandeira(o.name);
    const candidatos = cidades.flatMap((c) => porCidade.get(chaveCidade(c.uf, c.nome)) ?? []).filter((a) => {
      const ba = bandeira(a.brand);
      return !(bo && ba && bo !== ba);
    });
    if (!candidatos.length) continue;
    const lugar = { name: o.name, address: o.address ?? '' };
    const pontuados = candidatos
      .map((a) => ({ a, p: matchScore(lugar, a) + (bo && bandeira(a.brand) === bo ? 0.5 : 0) }))
      .sort((x, y) => y.p - x.p);
    const [melhor, segundo] = pontuados;
    // nome genérico ("Posto", "Posto Ipiranga") não basta: precisa de palavra própria em comum ou da rua
    const temPalavraPropria = [...tokens(o.name)].some((t) => !BANDEIRAS.has(bandeira(t) ?? "") && tokens(melhor!.a.name).has(t));
    // pela rua: o número bate (vale 2) e ainda tem rua ou nome parecido
    const ruaOuNome = (o.address && melhor!.p >= 2.5) || (temPalavraPropria && melhor!.p >= 1.5);
    if (melhor && ruaOuNome && (!segundo || melhor.p - segundo.p >= 0.75)) {
      propostas.push({ osm: o.id, anp: melhor.a.id, pontos: melhor.p, como: 'nome_rua' });
    } else {
      restantes.push(o);
    }
  }

  // regra 2: bandeira única, um para um, dentro da cidade da sede mais próxima
  const osmPorCidadeBandeira = new Map<string, PostoOsm[]>();
  for (const o of restantes) {
    const b = bandeira(o.brand) ?? bandeira(o.name);
    const c = cidadeDoOsm.get(o.id);
    if (!b || !c) continue;
    const k = `${c}#${b}`;
    (osmPorCidadeBandeira.get(k) ?? osmPorCidadeBandeira.set(k, []).get(k)!).push(o);
  }
  for (const [k, lista] of osmPorCidadeBandeira) {
    if (lista.length !== 1) continue;
    const [cidade, b] = k.split('#');
    const daAnp = (porCidade.get(cidade!) ?? []).filter((a) => bandeira(a.brand) === b);
    if (daAnp.length === 1) propostas.push({ osm: lista[0]!.id, anp: daAnp[0]!.id, pontos: 1, como: 'bandeira' });
  }

  // um posto da ANP só pode receber um do OSM: fica o de maior pontuação
  propostas.sort((x, y) => y.pontos - x.pontos);
  const usadosAnp = new Set<number>();
  const usadosOsm = new Set<number>();
  return propostas.filter((p) => {
    if (usadosAnp.has(p.anp) || usadosOsm.has(p.osm)) return false;
    usadosAnp.add(p.anp);
    usadosOsm.add(p.osm);
    return true;
  });
}

/** Lê o banco, liga o que der e grava cidade/UF nos postos do OSM que ficaram sem par. */
export async function reconciliarPorCidade(db: Db, opts: { municipios?: Municipio[]; log?: (m: string) => void } = {}) {
  const municipios = opts.municipios ?? carregarMunicipios();
  const osm = (await db.query<PostoOsm>(
    'select id, name, brand, address, lat, lng from stations where cnpj is null and osm_id is not null and lat is not null',
  )).rows;
  const anp = (await db.query<PostoAnp>(
    'select id, name, brand, address, uf, municipality from stations where cnpj is not null and lat is null and uf is not null and municipality is not null',
  )).rows;
  opts.log?.(`OSM sem par: ${osm.length} · ANP sem lugar: ${anp.length}`);
  const ligacoes = proporLigacoes(osm, anp, municipios);
  const porComo = { nome_rua: 0, bandeira: 0 };
  await db.transaction(async (tx) => {
    for (const l of ligacoes) {
      await fundirPostos(tx, l.osm, l.anp);
      porComo[l.como]++;
    }
    // quem ficou só no OSM ganha cidade e UF (da sede mais próxima), para aparecer certo no app
    const ligados = new Set(ligacoes.map((l) => l.osm));
    for (const o of osm) {
      if (ligados.has(o.id)) continue;
      const c = cidadesProximas(o, municipios, 1)[0];
      if (c) await tx.query('update stations set uf = coalesce(uf, $2), municipality = coalesce(municipality, $3) where id = $1', [o.id, c.uf, c.nome.toUpperCase()]);
    }
  });
  return { osmSemPar: osm.length, anpSemLugar: anp.length, ligados: ligacoes.length, ...porComo };
}
