/**
 * Casa um posto do Google com um posto do cadastro da ANP.
 * A ANP não tem coordenadas, então o vínculo usa CEP + número + nome.
 */

const STOPWORDS = new Set([
  'AUTO', 'POSTO', 'POSTOS', 'LTDA', 'ME', 'EPP', 'EIRELI', 'SA', 'S', 'A', 'DE', 'DA', 'DO', 'DAS', 'DOS', 'E',
  'COMERCIO', 'COM', 'COMBUSTIVEIS', 'COMBUSTIVEL', 'DERIVADOS', 'PETROLEO', 'SERVICOS', 'SERV', 'CIA',
  'RUA', 'R', 'AV', 'AVENIDA', 'ROD', 'RODOVIA', 'ESTRADA', 'EST', 'KM', 'SN', 'BRASIL',
]);

export function normalize(s: string | null | undefined): string {
  return (s ?? '')
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toUpperCase()
    .replace(/[^A-Z0-9]+/g, ' ')
    .trim();
}

export function tokens(s: string | null | undefined): Set<string> {
  return new Set(normalize(s).split(' ').filter((t) => t.length > 1 && !STOPWORDS.has(t) && !/^\d+$/.test(t)));
}

function jaccard(a: Set<string>, b: Set<string>): number {
  if (a.size === 0 || b.size === 0) return 0;
  let inter = 0;
  for (const t of a) if (b.has(t)) inter++;
  return inter / (a.size + b.size - inter);
}

/** CEP no endereço formatado do Google ("..., 01310-100, Brasil"). */
export function cepFromAddress(address: string | null | undefined): string | null {
  const m = /\b(\d{5})-?(\d{3})\b/.exec(address ?? '');
  return m ? `${m[1]}${m[2]}` : null;
}

/** Números "de casa" (1 a 5 dígitos) do endereço, ignorando o CEP. */
export function houseNumbers(address: string | null | undefined): Set<string> {
  const noCep = (address ?? '').replace(/\b\d{5}-?\d{3}\b/g, ' ');
  return new Set((noCep.match(/\b\d{1,5}\b/g) ?? []).map((n) => String(Number(n))));
}

export interface MatchCandidate {
  id: number;
  name: string;
  address: string | null;
}

export function matchScore(place: { name: string; address: string }, c: MatchCandidate): number {
  const nums = houseNumbers(place.address);
  const numberMatch = [...houseNumbers(c.address)].some((n) => nums.has(n)) ? 2 : 0;
  const nameSim = jaccard(tokens(place.name), tokens(c.name));
  const streetSim = jaccard(tokens(place.address), tokens(c.address));
  return numberMatch + 2 * nameSim + streetSim;
}

/**
 * Escolhe o melhor candidato (todos já com o mesmo CEP do lugar do Google).
 * Exige pontuação mínima e vantagem clara sobre o segundo colocado.
 */
export function pickMatch(place: { name: string; address: string }, candidates: MatchCandidate[]): MatchCandidate | null {
  if (candidates.length === 0) return null;
  const scored = candidates
    .map((c) => ({ c, score: matchScore(place, c) }))
    .sort((a, b) => b.score - a.score);
  const [best, second] = scored;
  if (!best) return null;
  if (candidates.length === 1) return best.score >= 1 ? best.c : null;
  if (best.score < 2) return null;
  if (second && best.score - second.score < 1) return null;
  return best.c;
}
