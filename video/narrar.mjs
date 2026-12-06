// Gera a narração de cada cena com a voz neural da Microsoft (a mesma da leitura em voz alta do Edge).
import { MsEdgeTTS, OUTPUT_FORMAT } from 'msedge-tts';
import { readFileSync, mkdirSync, renameSync, existsSync, rmSync } from 'node:fs';
import { execFileSync } from 'node:child_process';

const roteiro = JSON.parse(readFileSync('roteiro.json', 'utf8'));
mkdirSync('audio', { recursive: true });
const tts = new MsEdgeTTS();
await tts.setMetadata(roteiro.voz, OUTPUT_FORMAT.AUDIO_24KHZ_96KBITRATE_MONO_MP3);

const duracoes = {};
for (const c of roteiro.cenas) {
  const pasta = `audio/${c.id}`;
  if (existsSync(pasta)) rmSync(pasta, { recursive: true });
  mkdirSync(pasta, { recursive: true });
  const { audioFilePath } = await tts.toFile(pasta, c.fala, { rate: '+4%' });
  renameSync(audioFilePath, `audio/${c.id}.mp3`);
  rmSync(pasta, { recursive: true, force: true });
  const s = execFileSync('ffprobe', ['-v', 'error', '-show_entries', 'format=duration', '-of', 'csv=p=0', `audio/${c.id}.mp3`]).toString().trim();
  duracoes[c.id] = Number(s);
  console.log(c.id, duracoes[c.id].toFixed(2), 's');
}
tts.close();
console.log(JSON.stringify(duracoes));
