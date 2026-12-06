// node render.mjs previa 1.2 9.5 ...   → quadros PNG em previa/
// node render.mjs video                → corrida-certa.mp4 (1080x1920, 30 fps, com a narração)
import { chromium } from 'playwright';
import { spawn, execFileSync } from 'node:child_process';
import { mkdirSync, writeFileSync } from 'node:fs';
import { pathToFileURL } from 'node:url';
import { resolve } from 'node:path';

const [modo = 'previa', ...tempos] = process.argv.slice(2);
const FPS = Number(process.env.FPS || 60);
const navegador = await chromium.launch();
const pagina = await navegador.newPage({ viewport: { width: 1080, height: 1920 }, deviceScaleFactor: 1 });
await pagina.goto(pathToFileURL(resolve('index.html')).href);
await pagina.evaluate(() => document.fonts.ready);
await pagina.waitForFunction(() => [...document.images].every((i) => i.complete));
const total = await pagina.evaluate(() => window.DURACAO_TOTAL);
const vozes = await pagina.evaluate(() => window.TEMPOS_VOZ);
console.log(`duração: ${total.toFixed(2)} s`);

if (modo === 'previa') {
  mkdirSync('previa', { recursive: true });
  for (const t of tempos.map(Number)) {
    await pagina.evaluate((x) => window.quadro(x), t);
    await pagina.screenshot({ path: `previa/q-${t.toFixed(2)}.png` });
    console.log(`previa/q-${t.toFixed(2)}.png`);
  }
} else {
  const quadros = Math.ceil(total * FPS);
  const ff = spawn('ffmpeg', ['-y', '-v', 'error', '-f', 'image2pipe', '-framerate', String(FPS), '-c:v', 'mjpeg', '-i', '-',
    '-c:v', 'libx264', '-preset', 'medium', '-crf', '18', '-pix_fmt', 'yuv420p', 'video-sem-som.mp4'], { stdio: ['pipe', 'inherit', 'inherit'] });
  for (let f = 0; f < quadros; f++) {
    await pagina.evaluate((x) => window.quadro(x), f / FPS);
    const jpg = await pagina.screenshot({ type: 'jpeg', quality: 92 });
    if (!ff.stdin.write(jpg)) await new Promise((r) => ff.stdin.once('drain', r));
    if (f % 150 === 0) console.log(`quadro ${f}/${quadros}`);
  }
  ff.stdin.end();
  await new Promise((r) => ff.on('close', r));

  // narração: cada fala no seu tempo, numa trilha só
  const entradas = vozes.flatMap((v) => ['-i', `audio/${v.id}.mp3`]);
  const filtros = vozes.map((v, i) => `[${i}]adelay=${Math.round(v.em * 1000)}|${Math.round(v.em * 1000)}[a${i}]`).join(';');
  const mix = `${filtros};${vozes.map((_, i) => `[a${i}]`).join('')}amix=inputs=${vozes.length}:normalize=0,loudnorm=I=-16:TP=-1.5:LRA=11,apad[voz]`;
  execFileSync('ffmpeg', ['-y', '-v', 'error', ...entradas, '-filter_complex', mix, '-map', '[voz]', '-t', String(total), '-ar', '48000', 'narracao.wav']);
  execFileSync('ffmpeg', ['-y', '-v', 'error', '-i', 'video-sem-som.mp4', '-i', 'narracao.wav', '-c:v', 'copy', '-c:a', 'aac', '-b:a', '192k', '-shortest', '-movflags', '+faststart', 'corrida-certa.mp4']);
  writeFileSync('tempos.json', JSON.stringify({ total, vozes }, null, 2));
  console.log('pronto: corrida-certa.mp4');
}
await navegador.close();
