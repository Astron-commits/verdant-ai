// Prepara los datos de los modelos de visión de VERDANT AI.
// 1) Calcula con el codificador de texto de MobileCLIP-S0 los vectores de cada clase (especies y tipos de foto),
//    para que la página solo tenga que descargar el codificador de imágenes.
// 2) Reduce las etiquetas del modelo Pl@ntNet (PlantCLEF 2024) a lo necesario y marca qué especies de la base local cubre.
// Uso: npm install && node prepare.mjs <carpeta con mobileclip_s0> <carpeta con plantclef> <salida frontend/public/models>
import { env, AutoTokenizer, CLIPTextModelWithProjection } from '@huggingface/transformers';
import fs from 'node:fs';
import path from 'node:path';

const [clipDir, clefDir, outDir] = process.argv.slice(2);
const cfg = JSON.parse(fs.readFileSync(new URL('./classes.json', import.meta.url), 'utf8'));
env.allowRemoteModels = false;
env.localModelPath = path.dirname(path.resolve(clipDir));
const name = path.basename(clipDir);
const tok = await AutoTokenizer.from_pretrained(name);
const text = await CLIPTextModelWithProjection.from_pretrained(name, { dtype: 'fp32' });

async function embed(prompts) {
  const { text_embeds } = await text(tok(prompts, { padding: 'max_length', max_length: 77, truncation: true }));
  const rows = text_embeds.normalize(2, -1).tolist();
  const dim = rows[0].length;
  const mean = new Float32Array(dim);
  for (const r of rows) r.forEach((v, i) => { mean[i] += v / rows.length; });
  const norm = Math.hypot(...mean);
  return Float32Array.from(mean, (v) => v / norm);
}
const b64 = (f32) => Buffer.from(f32.buffer).toString('base64');
const fill = (names) => names.flatMap((n) => cfg.templates.map((t) => t.replace('{}', n)));

const clef = JSON.parse(fs.readFileSync(path.join(clefDir, 'labels.json'), 'utf8'));
const clefNames = clef.map((x) => x.species);
const binomial = (s) => s.replace(/\s+/g, ' ').replace('× ', '×').split(' ').slice(0, 2).join(' ').replace('×', '× ');

const species = [];
for (const [sci, names] of Object.entries(cfg.kb)) {
  const genusOnly = sci.endsWith('spp.');
  const g = sci.split(' ')[0];
  const covered = clefNames.some((n) => genusOnly ? n.startsWith(g + ' ') : binomial(n) === sci);
  species.push({ key: sci, kb: sci, es: null, inClef: covered, emb: b64(await embed(fill(names))) });
}
for (const [en, es] of Object.entries(cfg.other)) species.push({ key: en, kb: null, es, inClef: false, emb: b64(await embed(fill([en]))) });
const organs = [];
for (const [code, prompts] of Object.entries(cfg.organs)) organs.push({ code, emb: b64(await embed(prompts)) });

fs.mkdirSync(outDir, { recursive: true });
fs.writeFileSync(path.join(outDir, 'clip-classes.json'), JSON.stringify({ model: 'Xenova/mobileclip_s0', dim: 512, scale: 100, species, organs }));
fs.writeFileSync(path.join(outDir, 'plantclef-labels.json'),
  JSON.stringify({ model: 'PlantNet/mobilenetv4-conv-s-plantclef2024', species: clefNames, genus: clef.map((x) => x.genus), family: clef.map((x) => x.family) }));
console.log('KB cubiertas por Pl@ntNet:', species.filter((s) => s.kb && s.inClef).map((s) => s.kb).join(', '));
