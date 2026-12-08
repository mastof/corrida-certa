// Gera as imagens da ficha da Play: ícone 512, destaque 1024x500 e prints 1080x1920.
// Uso: node gerar.cjs <pasta do video (playwright)> <pasta dos prints t1..t5> <pasta das fontes> <pasta de saída>
const { createRequire } = require('module');
const path = require('path');
const fs = require('fs');
const [, , pastaVideo, pastaPrints, pastaFontes, saida] = process.argv;
const { chromium } = createRequire(path.join(pastaVideo, 'package.json'))('playwright');

const TIPOS = { '.ttf': 'font/ttf', '.png': 'image/png' };
// a página é montada em memória (sem acesso a file://): fontes e prints vão embutidos
const url = (p) => `data:${TIPOS[path.extname(p)]};base64,${fs.readFileSync(p).toString('base64')}`;
const fontes = `
@font-face{font-family:Archivo;src:url('${url(path.join(pastaFontes, 'archivo.ttf'))}');font-weight:100 900;font-stretch:62% 125%}
@font-face{font-family:Public Sans;src:url('${url(path.join(pastaFontes, 'public_sans.ttf'))}');font-weight:100 900}
*{margin:0;padding:0;box-sizing:border-box}
html,body{background:#101113}`;

// três traços da faixa (mesma forma do ícone do app, viewport 108)
const tracos = (cor) => `
  <rect x="48" y="30" width="12" height="14" rx="2" fill="${cor}"/>
  <rect x="48" y="49" width="12" height="14" rx="2" fill="${cor}"/>
  <rect x="48" y="68" width="12" height="12" rx="2" fill="${cor}"/>`;

const icone = `<!doctype html><html><head><style>${fontes}</style></head><body>
<svg width="512" height="512" viewBox="0 0 108 108" xmlns="http://www.w3.org/2000/svg">
  <rect width="108" height="108" fill="#16171A"/>
  <g transform="translate(54 55) scale(1.35) translate(-54 -55)">${tracos('#E5AE14')}</g>
</svg></body></html>`;

const destaque = `<!doctype html><html><head><style>${fontes}
.d{width:1024px;height:500px;position:relative;overflow:hidden;background:#101113;color:#f0efe9}
.marca{position:absolute;left:72px;top:0;bottom:0;display:flex;flex-direction:column;justify-content:center;gap:18px;width:560px}
.sobre{display:flex;align-items:center;gap:14px;font:700 20px 'Public Sans';letter-spacing:.12em;text-transform:uppercase;color:#f0c02e}
.sobre::before{content:"";width:44px;height:8px;border-radius:8px;background:#f0c02e}
h1{font:800 84px/0.95 Archivo;letter-spacing:-.035em;font-stretch:90%}
h1 span{color:#f0c02e}
p{font:500 26px/1.35 'Public Sans';color:#b9b8b2;max-width:470px}
.cel{position:absolute;right:56px;top:46px;width:300px;border-radius:34px;border:3px solid #2b2d31;overflow:hidden;box-shadow:0 30px 60px rgba(0,0,0,.5)}
.cel img{display:block;width:100%}
.ic{position:absolute;right:390px;bottom:-40px;opacity:.07}
</style></head><body><div class="d">

<div class="marca"><div class="sobre">Motorista e entregador</div><h1>Corrida<br>Certa<span>.</span></h1>
<p>Quanto sobra de verdade em cada corrida, depois do combustível e do desgaste do carro.</p></div>
<div class="cel"><img src="${url(path.join(pastaPrints, 't3-corridas.png'))}"></div>
</div></body></html>`;

const PRINTS = [
  ['t1-mapa.png', 'Combustível', 'O posto mais barato perto de você', 'Preços da ANP, conferidos pelos motoristas.'],
  ['t2-posto.png', 'Posto', 'Saiba se compensa desviar', 'A conta já usa o custo por km do seu carro.'],
  ['t3-corridas.png', 'Corridas', 'Quanto sobrou de cada corrida', 'Já sem o combustível e o desgaste do veículo.'],
  ['t4-ganhos.png', 'Ganhos', 'Lucro do dia e a sua meta', 'Veja quanto falta para fechar o dia.'],
  ['t5-veiculo.png', 'Seu veículo', 'O custo real do carro por km', 'Linha por linha, e com lembrete da manutenção.'],
];
const print = ([arquivo, sobre, titulo, sub]) => `<!doctype html><html><head><style>${fontes}
.p{width:1080px;height:1920px;position:relative;overflow:hidden;background:#101113;color:#f0efe9}
.t{position:absolute;left:84px;right:84px;top:96px}
.sobre{display:flex;align-items:center;gap:16px;font:700 30px 'Public Sans';letter-spacing:.12em;text-transform:uppercase;color:#f0c02e}
.sobre::before{content:"";width:56px;height:10px;border-radius:10px;background:#f0c02e}
h1{margin-top:26px;font:800 82px/1.0 Archivo;letter-spacing:-.03em;font-stretch:88%}
h1 span{color:#f0c02e}
.sub{margin-top:22px;font:500 38px/1.3 'Public Sans';color:#b9b8b2}
.cel{position:absolute;left:120px;right:120px;top:520px;border-radius:56px;border:4px solid #2b2d31;overflow:hidden}
.cel img{display:block;width:100%}
</style></head><body><div class="p">
<div class="t"><div class="sobre">${sobre}</div><h1>${titulo}<span>.</span></h1><div class="sub">${sub}</div></div>
<div class="cel"><img src="${url(path.join(pastaPrints, arquivo))}"></div>
</div></body></html>`;

(async () => {
  fs.mkdirSync(saida, { recursive: true });
  const nav = await chromium.launch({ channel: 'msedge' });
  const tirar = async (html, w, h, nome) => {
    const pg = await nav.newPage({ viewport: { width: w, height: h }, deviceScaleFactor: 1 });
    await pg.setContent(html, { waitUntil: 'load' });
    await pg.evaluate(() => document.fonts.ready);
    await pg.waitForTimeout(150);
    await pg.screenshot({ path: path.join(saida, nome), clip: { x: 0, y: 0, width: w, height: h } });
    await pg.close();
    console.log(nome);
  };
  await tirar(icone, 512, 512, 'icone-512.png');
  await tirar(destaque, 1024, 500, 'destaque-1024x500.png');
  for (let i = 0; i < PRINTS.length; i++) await tirar(print(PRINTS[i]), 1080, 1920, `print-${i + 1}.png`);
  await nav.close();
})();
