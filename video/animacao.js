// ---------- animação: tudo é função do tempo t (dá para pular para qualquer quadro) ----------
// Cenas encadeadas: a próxima começa antes da anterior terminar, o celular é "o mesmo" entre as telas
// (gira e troca a tela), e o fundo de faixas de estrada corre o tempo todo.
const ENTRADA = 0.5;   // quanto antes do seu início a cena já aparece (por baixo da anterior)
const SAIDA = 0.35;    // últimos instantes da cena: palavras e legenda saem

// fundo contínuo: faixas da estrada passando
const estrada = h('<div class="estrada"><i></i><i></i><i></i></div>');
palco.prepend(estrada);

const anterior = (i) => cenas[i - 1];
const proxima = (i) => cenas[i + 1];

function animarPalavras(el, lt, dur, temSaida) {
  const ps = el.querySelectorAll('.palavra');
  ps.forEach((p, k) => {
    const entra = easeOut(prog(lt, 0.02 + k * 0.07, 0.38));
    const sai = temSaida ? Math.pow(prog(lt, dur - SAIDA + k * 0.03, 0.28), 2) : 0;
    p.style.transform = `translateY(${(1 - entra) * 110 - sai * 120}%) rotate(${(1 - entra) * 6}deg)`;
    p.style.opacity = entra * (1 - sai);
  });
}
function animarLegenda(el, lt, dur) {
  const lg = el.querySelector('.legenda');
  if (!lg) return;
  const x = easeOut(prog(lt, 0.08, 0.25)) * (1 - prog(lt, dur - 0.18, 0.18));
  lg.style.opacity = x;
  lg.style.transform = `translateY(${(1 - x) * 24}px) scale(${0.96 + 0.04 * x})`;
}
// balanço do celular: nunca fica parado
const balanco = (t, fase = 0) => `rotateY(${Math.sin(t * 0.9 + fase) * 5}deg) rotateX(${Math.cos(t * 0.7 + fase) * 3}deg) translateY(${Math.sin(t * 1.3 + fase) * 10}px)`;

const POS_UNICO = { left: 220, top: 470 };

function quadro(t) {
  // estrada: corre mais rápido nas trocas de cena (sensação de movimento)
  const perto = Math.min(...cenas.map((c) => Math.abs(t - c.ini)));
  const impulso = 1 + 2.2 * Math.exp(-perto * 6);
  estrada.querySelectorAll('i').forEach((f, k) => {
    const vel = 420 + k * 140;
    f.style.backgroundPositionY = `${(t * vel + (t > 0 ? Math.sin(t) * 0 : 0)) % 340 + (impulso - 1) * 40}px`;
  });

  cenas.forEach((c, i) => {
    const lt = t - c.ini;
    const ant = anterior(i);
    const prox = proxima(i);
    const entraCedo = c.tipo === 'cartao' && ant && ant.tipo === 'cartao' ? 0.32 : (c.tipo !== 'cartao' && ant && ant.tipo === 'cartao') || c.tipo === 'final' ? ENTRADA : 0;
    const saiTarde = c.tipo === 'cartao' && prox && prox.tipo !== 'cartao' ? 0.5 : 0;
    const visivel = lt >= -entraCedo && lt < c.dur + saiTarde;
    c.el.style.visibility = visivel ? 'visible' : 'hidden';
    c.el.style.zIndex = String(c.tipo === 'cartao' ? (saiTarde ? 30 : 10 + i) : 5 + i);
    if (!visivel) return;

    if (c.tipo === 'cartao') {
      // entra com um corte diagonal de faixa quando vem de outro cartão
      if (ant && ant.tipo === 'cartao') {
        const x = expoInOut(prog(lt, -0.32, 0.42));
        const y = lerp(130, -30, x);
        c.el.style.clipPath = `polygon(0 ${y}%, 100% ${y - 25}%, 100% 130%, 0 130%)`;
      } else c.el.style.clipPath = 'none';
      const sobe = saiTarde ? expoInOut(prog(lt, c.dur, 0.5)) : 0;
      c.el.style.transform = `scale(${1 + 0.05 * clamp(lt / c.dur)}) translateY(${-sobe * 1920}px) rotate(${-sobe * 4}deg)`;
      const faixa = c.el.querySelector('.marca-faixa');
      faixa.style.width = `${140 * easeOut(prog(lt, 0, 0.4)) + 60 * Math.sin(lt * 3) ** 2}px`;
      animarPalavras(c.el, lt, c.dur, !saiTarde && prox && prox.tipo === 'cartao');
      animarLegenda(c.el, lt, c.dur);
      return;
    }

    if (c.tipo === 'final') {
      c.el.style.opacity = easeOut(prog(lt, -ENTRADA, 0.35));
      c.el.querySelectorAll('.logo i').forEach((b, k) => { const x = backOut(prog(lt, -0.1 + k * 0.1, 0.5)); b.style.transform = `translateY(${(1 - x) * 300}px) scaleY(${0.4 + 0.6 * x})`; b.style.opacity = clamp(x * 2); });
      const n = easeOut(prog(lt, 0.3, 0.5));
      c.el.querySelector('.nome').style.cssText = `opacity:${n};transform:translateY(${(1 - n) * 80}px) scale(${0.9 + 0.1 * n})`;
      const s = easeOut(prog(lt, 0.6, 0.45));
      c.el.querySelector('.slogan').style.cssText = `opacity:${s};transform:translateY(${(1 - s) * 40}px)`;
      const l = easeOut(prog(lt, 0.9, 0.45));
      c.el.querySelector('.loja').style.cssText = `opacity:${l};transform:scale(${0.85 + 0.15 * l})`;
      c.el.querySelector('.logo').style.transform = `translateY(${Math.sin(lt * 1.6) * 8}px)`;
      return;
    }

    const temSaida = !!prox;
    animarPalavras(c.el, lt, c.dur, temSaida);
    animarLegenda(c.el, lt, c.dur);
    const sobre = c.el.querySelector('.sobre');
    sobre.style.opacity = ant && ant.tipo !== 'cartao' ? 1 : easeOut(prog(lt, 0, 0.3));

    if (c.tipo === 'trio') {
      // os três celulares abrem em leque a partir do celular que já estava na tela
      const fim = { esq: { x: 40, y: 640, r: -10, s: 0.78 }, meio: { x: 220, y: 560, r: 0, s: 0.9 }, dir: { x: 400, y: 640, r: 10, s: 0.78 } };
      const cai = prox ? Math.pow(prog(lt, c.dur - 0.45, 0.45), 2) : 0;
      c.el.querySelectorAll('.celular').forEach((cel) => {
        const p = fim[cel.dataset.pos];
        const k = cel.dataset.pos === 'meio' ? 0 : cel.dataset.pos === 'esq' ? 1 : 2;
        const x = cel.dataset.pos === 'meio' ? easeOut(prog(lt, 0, 0.55)) : backOut(prog(lt, 0.12 + (k - 1) * 0.1, 0.6));
        const left = lerp(POS_UNICO.left, p.x, x);
        const top = lerp(POS_UNICO.top, p.y, x);
        const s = lerp(1, p.s, x);
        const flutua = k === 0 ? Math.sin(lt * 2.2) * 14 : Math.sin(lt * 1.7 + k) * 6;
        cel.style.left = `${left}px`;
        cel.style.top = `${top}px`;
        cel.style.transformOrigin = '50% 100%';
        cel.style.transform = `translateY(${flutua + cai * (1500 + k * 200)}px) rotate(${p.r * x + cai * (k === 1 ? -20 : k === 2 ? 20 : 0)}deg) scale(${s})`;
        cel.style.opacity = cel.dataset.pos === 'meio' ? 1 : clamp(x * 3);
      });
      return;
    }

    // um celular só: no primeiro app ele sobe enquanto o cartão sai; entre telas do app ele gira e troca de tela
    const cel = c.el.querySelector('.celular');
    cel.style.left = `${POS_UNICO.left}px`;
    cel.style.top = `${POS_UNICO.top}px`;
    let tr = '';
    if (!ant || ant.tipo === 'cartao') {
      const e = easeOut(prog(lt, -ENTRADA, 0.95));
      tr += `translateY(${(1 - e) * 1300}px) rotate(${(1 - e) * 8}deg) `;
    } else {
      // segunda metade do giro: entra de lado
      const g = easeOut(prog(lt, 0, 0.26));
      tr += `translateX(${(1 - g) * 140}px) rotateY(${(1 - g) * -88}deg) `;
    }
    if (prox && prox.tipo === 'celular') {
      // primeira metade do giro: sai de lado
      const g = Math.pow(prog(lt, c.dur - 0.24, 0.24), 2);
      tr += `translateX(${-g * 140}px) rotateY(${g * 88}deg) `;
    }
    if (prox && prox.tipo === 'trio') cel.style.opacity = lt < c.dur ? 1 : 0;
    tr += balanco(t, i) + ` scale(${0.97 + 0.03 * clamp(lt / c.dur)})`;
    cel.style.transform = tr;

    const img = cel.querySelector('.tela > img');
    if (img) {
      // leve zoom e deslize dentro da tela (a tela real "vive")
      const z = clamp(lt / c.dur);
      img.style.transformOrigin = '50% 20%';
      img.style.transform = `scale(${1 + 0.035 * z})`;
    }
    if (c.tela === 'veiculo' && img) {
      let m = cel.querySelector('.marca-texto');
      if (!m) { m = h('<i class="marca-texto"></i>'); cel.querySelector('.tela').append(m); }
      const x = easeOut(prog(lt, 1.1, 0.45));
      const pulso = 1 + Math.max(0, Math.sin((lt - 1.6) * 5)) * 0.04 * (lt > 1.6 && lt < 3 ? 1 : 0);
      m.style.cssText = `left:16px;top:176px;width:${Math.round(340 * x)}px;height:92px;opacity:${x};transform:scale(${pulso})`;
    }

    if (c.tela === 'sinal') {
      // oferta chega → aviso desce → três sinais → toque em Aceitar → "Corrida registrada"
      const aviso = cel.querySelector('[data-papel=aviso]');
      const reg = cel.querySelector('[data-papel=registrada]');
      const sinais = cel.querySelector('.sinais');
      const oferta = cel.querySelector('.oferta');
      const toque = cel.querySelector('.toque');
      const o = easeOut(prog(lt, 0.15, 0.4));
      oferta.style.opacity = o;
      oferta.style.transform = `translateY(${(1 - o) * 60}px)`;
      const a = backOut(prog(lt, 0.7, 0.5));
      const troca = prog(lt, 5.4, 0.3);
      aviso.style.transform = `translateY(${(1 - a) * -260}px) scale(${1 + Math.max(0, Math.sin((lt - 1.2) * 7)) * 0.02 * (lt > 1.2 && lt < 1.65 ? 1 : 0)})`;
      aviso.style.opacity = clamp(a) * (1 - troca);
      reg.style.transform = `translateY(${(1 - easeOut(troca)) * -50}px)`;
      reg.style.opacity = troca;
      sinais.querySelectorAll('div').forEach((d, k) => { const x = backOut(prog(lt, 1.7 + k * 0.35, 0.45)); d.style.opacity = clamp(x) * (1 - prog(lt, 4.5, 0.3)); d.style.transform = `translateX(${(1 - x) * 120}px)`; });
      const tq = prog(lt, 4.9, 0.5);
      toque.style.opacity = tq > 0 && tq < 1 ? 1 - tq : 0;
      toque.style.transform = `scale(${1 + tq * 9})`;
      oferta.querySelector('.botao').style.transform = `scale(${1 - 0.05 * Math.sin(Math.PI * prog(lt, 4.9, 0.25))})`;
    }
  });
}
