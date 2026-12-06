import { describe, expect, it } from 'vitest';
import { distanceM, offsetM } from '../src/domain/geo';
import { resolvePrices, type Observation } from '../src/domain/prices';
import { RULES, checkPrice, evaluate, initialState, levelFor, reputationDeltas, weightFor } from '../src/domain/rules';
import { cepFromAddress, houseNumbers, pickMatch } from '../src/importers/matching';
import { NOW, hoursLater } from './helpers';

describe('regras de validação', () => {
  it('peso do voto cresce com a reputação', () => {
    expect(weightFor(-5)).toBe(0.5);
    expect(weightFor(0)).toBe(1);
    expect(weightFor(60)).toBe(1.5);
    expect(weightFor(500)).toBe(2);
    expect(levelFor(500)).toBe('confiavel');
  });

  it('confirma, rejeita ou mantém pendente pelo score', () => {
    expect(evaluate(3, 3)).toBe('confirmed');
    expect(evaluate(2.5, 3)).toBe('pending');
    expect(evaluate(-2, 3)).toBe('rejected');
  });

  it('preço fora da faixa é recusado; muito longe da referência é suspeito', () => {
    expect(checkPrice('GASOLINA', 500)).toEqual({ ok: false, reason: 'out_of_bounds' });
    expect(checkPrice('GASOLINA', 6290, 6290)).toEqual({ ok: true, suspicious: false });
    expect(checkPrice('GASOLINA', 6290, null)).toEqual({ ok: true, suspicious: false });
    expect(checkPrice('ETANOL', 2500, 4290)).toEqual({ ok: true, suspicious: true });
  });

  it('suspeito exige mais confirmações e nunca é automático', () => {
    expect(initialState(0, false)).toEqual({ score: 1, requiredScore: RULES.confirmScore, autoConfirm: false });
    expect(initialState(500, false).autoConfirm).toBe(true);
    expect(initialState(500, true)).toEqual({ score: 2, requiredScore: RULES.suspiciousConfirmScore, autoConfirm: false });
  });

  it('reputação: autor e quem votou com a maioria ganham', () => {
    const d = reputationDeltas('rejected', 'autor', [
      { userId: 'a', vote: -1 },
      { userId: 'b', vote: 1 },
    ]);
    expect(d.get('autor')).toBe(RULES.reputation.rejected);
    expect(d.get('a')).toBe(RULES.reputation.voteAgreed);
    expect(d.get('b')).toBe(RULES.reputation.voteDisagreed);
  });
});

describe('resolução de preço', () => {
  const obs = (source: Observation['source'], priceMilli: number, at: Date): Observation => ({
    stationId: 1,
    fuel: 'GASOLINA',
    source,
    priceMilli,
    observedAt: at,
  });

  it('vence a observação válida mais recente', () => {
    const r = resolvePrices([obs('anp', 6290, hoursLater(-96)), obs('google', 6199, hoursLater(-26))], NOW);
    expect(r.get(1)?.GASOLINA).toMatchObject({ priceMilli: 6199, source: 'google' });
  });

  it('descarta observações velhas demais para a fonte', () => {
    const r = resolvePrices([obs('user', 5990, hoursLater(-24 * 8)), obs('anp', 6290, hoursLater(-24 * 10))], NOW);
    expect(r.get(1)?.GASOLINA).toMatchObject({ source: 'anp' });
  });

  it('empate de horário: comunidade > Google > ANP', () => {
    const at = hoursLater(-5);
    const r = resolvePrices([obs('anp', 1, at), obs('user', 3, at), obs('google', 2, at)], NOW);
    expect(r.get(1)?.GASOLINA?.source).toBe('user');
  });
});

describe('geo', () => {
  it('distância e deslocamento são coerentes', () => {
    const p = { lat: -23.5646, lng: -46.6527 };
    expect(distanceM(p, offsetM(p, 300, 0))).toBeCloseTo(300, -1);
    expect(distanceM(p, offsetM(p, 0, 400))).toBeCloseTo(400, -1);
  });
});

describe('casamento Google x ANP', () => {
  it('extrai CEP e números do endereço', () => {
    const a = 'Av. Paulista, 1000 - Bela Vista, São Paulo - SP, 01310-100, Brasil';
    expect(cepFromAddress(a)).toBe('01310100');
    expect([...houseNumbers(a)]).toEqual(['1000']);
  });

  it('desempata pelo número e recusa quando é ambíguo', () => {
    const cands = [
      { id: 2, name: 'POSTO CONSOLACAO COMBUSTIVEIS LTDA', address: 'RUA DA CONSOLACAO,  500' },
      { id: 3, name: 'COMERCIO DE COMBUSTIVEIS AUGUSTA LTDA', address: 'RUA AUGUSTA,  200' },
    ];
    expect(pickMatch({ name: 'Shell Consolação', address: 'R. da Consolação, 500 - SP, 01301-000' }, cands)?.id).toBe(2);
    expect(pickMatch({ name: 'Posto X', address: 'Rua Y, 999 - SP, 01301-000' }, cands)).toBeNull();
  });
});
