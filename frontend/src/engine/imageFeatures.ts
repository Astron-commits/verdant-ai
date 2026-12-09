// Análisis visual local (port de ImageFeatureExtractor.java): color (HSV), luz y nitidez.
// No reconoce especies ni enfermedades (de eso se encargan los modelos de vision.ts): mide color, luz y nitidez.
import type { ImageFeatures, ImageIndicator } from '../types';

export const ANALYSIS_SIZE = 256;
export const SHARPNESS_SIZE = 512;
const MIN_VEGETATION_PCT = 5;
const YELLOW_INDICATOR_PCT = 20;
const LESION_INDICATOR_PCT = 5;
const SPOT_INDICATOR_COUNT = 6;
const WHITISH_INDICATOR_PCT = 4;
const BLUR_THRESHOLD = 25;
const OTHER = 0, GREEN = 1, YELLOW = 2, BROWN = 3, DARK = 4, WHITISH = 5;

/** Imagen RGBA (como ImageData) */
export interface Pixels { data: Uint8ClampedArray | Uint8Array; width: number; height: number }

function hsb(r: number, g: number, b: number): [number, number, number] {
  const max = Math.max(r, g, b), min = Math.min(r, g, b);
  const v = max / 255;
  const s = max === 0 ? 0 : (max - min) / max;
  let h = 0;
  if (max !== min) {
    const d = max - min;
    if (max === r) h = ((g - b) / d) % 6;
    else if (max === g) h = (b - r) / d + 2;
    else h = (r - g) / d + 4;
    h *= 60;
    if (h < 0) h += 360;
  }
  return [h, s, v];
}

export function classify(hue: number, s: number, v: number): number {
  if (v < 0.12) return DARK;
  if (s < 0.12 && v > 0.8) return WHITISH;
  if (hue >= 60 && hue <= 185 && s >= 0.18 && v >= 0.12) return GREEN;
  if (hue >= 40 && hue < 60 && s >= 0.35 && v >= 0.4) return YELLOW;
  if (hue >= 8 && hue < 40 && s >= 0.3 && v <= 0.65) return BROWN;
  return v < 0.2 ? DARK : OTHER;
}

function yellowConnectedToGreen(cls: Uint8Array, w: number, h: number, minComponent: number): number {
  const n = cls.length;
  const seen = new Uint8Array(n);
  const queue = new Int32Array(n);
  let total = 0;
  for (let i = 0; i < n; i++) {
    if (seen[i] || (cls[i] !== GREEN && cls[i] !== YELLOW)) continue;
    let head = 0, tail = 0, g = 0, y = 0;
    queue[tail++] = i; seen[i] = 1;
    while (head < tail) {
      const p = queue[head++];
      if (cls[p] === GREEN) g++; else y++;
      const x = p % w, yy = (p / w) | 0;
      const nb = [x > 0 ? p - 1 : -1, x < w - 1 ? p + 1 : -1, yy > 0 ? p - w : -1, yy < h - 1 ? p + w : -1];
      for (const q of nb) {
        if (q >= 0 && !seen[q] && (cls[q] === GREEN || cls[q] === YELLOW)) { seen[q] = 1; queue[tail++] = q; }
      }
    }
    if (g + y >= minComponent && g >= 0.3 * (g + y)) total += y;
  }
  return total;
}

function countSpots(mask: Uint8Array, w: number, h: number, minSize: number, maxSize: number): number {
  const seen = new Uint8Array(mask.length);
  const queue = new Int32Array(mask.length);
  let spots = 0;
  for (let i = 0; i < mask.length; i++) {
    if (!mask[i] || seen[i]) continue;
    let head = 0, tail = 0, size = 0;
    queue[tail++] = i; seen[i] = 1;
    while (head < tail) {
      const p = queue[head++]; size++;
      const x = p % w, y = (p / w) | 0;
      const nb = [x > 0 ? p - 1 : -1, x < w - 1 ? p + 1 : -1, y > 0 ? p - w : -1, y < h - 1 ? p + w : -1];
      for (const q of nb) if (q >= 0 && mask[q] && !seen[q]) { seen[q] = 1; queue[tail++] = q; }
    }
    if (size >= minSize && size <= maxSize) spots++;
  }
  return spots;
}

export function sharpness(img: Pixels): number {
  const { width: w, height: h, data } = img;
  if (w < 3 || h < 3) return 0;
  const g = new Float64Array(w * h);
  for (let i = 0; i < w * h; i++) g[i] = 0.299 * data[i * 4] + 0.587 * data[i * 4 + 1] + 0.114 * data[i * 4 + 2];
  let sum = 0, sum2 = 0, n = 0;
  for (let y = 1; y < h - 1; y++) {
    for (let x = 1; x < w - 1; x++) {
      const i = y * w + x;
      const lap = g[i - 1] + g[i + 1] + g[i - w] + g[i + w] - 4 * g[i];
      sum += lap; sum2 += lap * lap; n++;
    }
  }
  const mean = sum / n;
  return sum2 / n - mean * mean;
}

const round1 = (d: number) => Math.round(d * 10) / 10;
const fmt = (d: number) => (Number.isInteger(d) ? String(d) : String(d).replace('.', ','));

export function computeFeatures(slot: number, role: string, width: number, height: number, small: Pixels,
  forSharpness: Pixels): ImageFeatures {
  const sharp = sharpness(forSharpness);
  const { width: w, height: h, data } = small;
  const n = w * h;
  const cls = new Uint8Array(n);
  let brightnessSum = 0;
  for (let i = 0; i < n; i++) {
    const [hu, s, v] = hsb(data[i * 4], data[i * 4 + 1], data[i * 4 + 2]);
    brightnessSum += v;
    cls[i] = classify(hu, s, v);
  }
  let green = 0;
  for (let i = 0; i < n; i++) if (cls[i] === GREEN) green++;
  const yellow = yellowConnectedToGreen(cls, w, h, Math.max(20, (n / 200) | 0));
  const veg = green + yellow;
  // Integral de vegetación para medir el entorno de cada píxel.
  const W = w + 1;
  const integral = new Int32Array(W * (h + 1));
  for (let y = 0; y < h; y++) {
    let row = 0;
    for (let x = 0; x < w; x++) {
      const c = cls[y * w + x];
      row += c === GREEN || c === YELLOW ? 1 : 0;
      integral[(y + 1) * W + x + 1] = integral[y * W + x + 1] + row;
    }
  }
  const box = (x0: number, y0: number, x1: number, y1: number) =>
    integral[(y1 + 1) * W + x1 + 1] - integral[y0 * W + x1 + 1] - integral[(y1 + 1) * W + x0] + integral[y0 * W + x0];
  const lesion = new Uint8Array(n);
  let lesionCount = 0, whitishCount = 0;
  const r = 3;
  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const c = cls[y * w + x];
      if (c !== BROWN && c !== WHITISH) continue;
      const x0 = Math.max(0, x - r), y0 = Math.max(0, y - r), x1 = Math.min(w - 1, x + r), y1 = Math.min(h - 1, y + r);
      const area = (x1 - x0 + 1) * (y1 - y0 + 1);
      if (box(x0, y0, x1, y1) < area * 0.45) continue;
      if (c === WHITISH) whitishCount++;
      else { lesion[y * w + x] = 1; lesionCount++; }
    }
  }
  const spots = countSpots(lesion, w, h, Math.max(3, (n / 4000) | 0), (n / 50) | 0);
  const tissue = Math.max(1, veg + lesionCount + whitishCount);
  const vegetationPct = round1((100 * veg) / n);
  const yellowPct = veg === 0 ? 0 : round1((100 * yellow) / veg);
  const lesionPct = round1((100 * lesionCount) / tissue);
  const whitishPct = round1((100 * whitishCount) / tissue);
  const brightness = round1((100 * brightnessSum) / n);

  const quality: string[] = [];
  if (brightness < 18) quality.push('La imagen está muy oscura.');
  else if (brightness > 92) quality.push('La imagen está sobreexpuesta (demasiada luz).');
  if (sharp < BLUR_THRESHOLD) quality.push('La imagen parece desenfocada o movida.');
  if (vegetationPct < MIN_VEGETATION_PCT) quality.push('Apenas se distinguen tonos de vegetación en la imagen.');
  const usable = brightness >= 18 && vegetationPct >= MIN_VEGETATION_PCT;

  const indicators: ImageIndicator[] = [];
  if (usable && vegetationPct >= 8) {
    if (yellowPct >= YELLOW_INDICATOR_PCT) {
      indicators.push({ code: 'AMARILLEO', label: 'Tonos amarillos en el tejido vegetal',
        detail: `Aproximadamente el ${fmt(yellowPct)} % de la vegetación visible tiene tonos amarillos.`,
        relatedSymptoms: ['amarillo_general', 'clorosis_jovenes', 'clorosis_viejas', 'mosaico', 'hojas_amarillas_blandas'] });
    }
    if (lesionPct >= LESION_INDICATOR_PCT || spots >= SPOT_INDICATOR_COUNT) {
      indicators.push({ code: 'ZONAS_OSCURAS', label: 'Zonas marrones u oscuras sobre las hojas',
        detail: `Cerca del ${fmt(lesionPct)} % del tejido vegetal es marrón u oscuro`
          + (spots > 0 ? ` y se cuentan unas ${spots} manchas aisladas.` : '.'),
        relatedSymptoms: ['manchas_concentricas', 'manchas_negras', 'manchas_marrones', 'manchas_pequenas_halo',
          'ennegrecido_acuoso', 'puntas_secas'] });
    }
    if (whitishPct >= WHITISH_INDICATOR_PCT) {
      indicators.push({ code: 'ZONAS_BLANQUECINAS', label: 'Zonas blanquecinas sobre el tejido verde',
        detail: `Cerca del ${fmt(whitishPct)} % del tejido vegetal es blanquecino.`,
        relatedSymptoms: ['polvo_blanco', 'quemadura', 'algodon', 'plateado', 'insectos_blancos'] });
    }
  }
  return { slot, role, width, height, vegetationPct, yellowPct, lesionPct, whitishPct, spotCount: spots, brightness,
    sharpness: round1(sharp), qualityIssues: quality, indicators, usable };
}

// ------------------------------------------------------------------ navegador

export const ROLES = ['Fotografía general de la planta', 'Hojas, flores o frutos de cerca', 'Otro ángulo de la planta'];
const MIN_DIMENSION = 200;
const MAX_DIMENSION = 1280;

export interface PreparedPhoto { slot: number; features: ImageFeatures; jpegDataUrl: string; canvas: HTMLCanvasElement }

function draw(src: CanvasImageSource, sw: number, sh: number, max: number): HTMLCanvasElement {
  const f = Math.min(1, max / Math.max(sw, sh));
  const c = document.createElement('canvas');
  c.width = Math.max(1, Math.round(sw * f)); c.height = Math.max(1, Math.round(sh * f));
  const ctx = c.getContext('2d')!;
  ctx.fillStyle = '#ffffff'; ctx.fillRect(0, 0, c.width, c.height);
  ctx.imageSmoothingQuality = 'high';
  ctx.drawImage(src, 0, 0, c.width, c.height);
  return c;
}
const pixels = (c: HTMLCanvasElement): Pixels => c.getContext('2d')!.getImageData(0, 0, c.width, c.height);

/** Decodifica, valida y analiza una foto en el navegador. La foto nunca sale del dispositivo. */
export async function preparePhoto(file: File, slot: number): Promise<PreparedPhoto> {
  const label = `Fotografía ${slot} (${ROLES[slot - 1].toLowerCase()})`;
  let bmp: ImageBitmap;
  try {
    bmp = await createImageBitmap(file, { imageOrientation: 'from-image' });
  } catch {
    throw new Error(`${label}: no se pudo leer la imagen; puede estar dañada o en un formato no admitido.`);
  }
  if (bmp.width < MIN_DIMENSION || bmp.height < MIN_DIMENSION) {
    throw new Error(`${label}: la imagen es demasiado pequeña (mínimo ${MIN_DIMENSION} px por lado).`);
  }
  const main = draw(bmp, bmp.width, bmp.height, MAX_DIMENSION);
  bmp.close();
  const features = computeFeatures(slot, ROLES[slot - 1], main.width, main.height,
    pixels(draw(main, main.width, main.height, ANALYSIS_SIZE)), pixels(draw(main, main.width, main.height, SHARPNESS_SIZE)));
  return { slot, features, jpegDataUrl: main.toDataURL('image/jpeg', 0.85), canvas: main };
}
