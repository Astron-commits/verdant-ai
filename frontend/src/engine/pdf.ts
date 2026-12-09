// Informe completo en PDF (A4, máximo dos páginas) generado en el navegador con jsPDF (licencia MIT).
// Mismo contenido y estructura que ReportPdfGenerator del backend Java; si no cabe, se compacta
// progresivamente (tipografía y número de elementos) hasta respetar el límite.
import { jsPDF } from 'jspdf';
import type { CompleteReport } from '../types';
import { PROBLEM_TYPES, parseType } from './kb';

export const MAX_PAGES = 2;
type RGB = [number, number, number];
const FOREST: RGB = [0x23, 0x4d, 0x36];
const LEAF: RGB = [0x5f, 0x8d, 0x4e];
const LIGHT: RGB = [0xdc, 0xe8, 0xd5];
const EARTH: RGB = [0x8b, 0x6f, 0x47];
const BEIGE: RGB = [0xf5, 0xf1, 0xe8];
const PAPER: RGB = [0xff, 0xfd, 0xf8];
const INK: RGB = [0x2b, 0x2b, 0x2b];
const GREY: RGB = [0x55, 0x55, 0x55];
const WHITE: RGB = [255, 255, 255];

const PAGE_W = 595.28;
const PAGE_H = 841.89;
const ML = 42;
const MR = 42;
const MT = 92;
const MB = 52;
const CW = PAGE_W - ML - MR;

/** Las fuentes estándar de PDF usan WinAnsi: se sustituyen los caracteres que no existen en esa codificación. */
function safe(s: string | null | undefined): string {
  return (s ?? '—').replace(/[−‐‑]/g, '-').replace(/[   ]/g, ' ')
    .replace(/[≤]/g, '<=').replace(/[≥]/g, '>=').replace(/[·]/g, '·')
    .replace(/[^\u0000-ÿ–—‘’“”•…€]/g, '');
}

function cut(s: string | null | undefined, max: number): string {
  if (!s) return '—';
  const t = s.trim();
  return t.length <= max ? t : t.slice(0, Math.max(0, max - 1)).trim() + '…';
}

function healthColor(status: string): RGB {
  switch (status) {
    case 'BUENA': return LEAF;
    case 'ESTRES': return [0xb8, 0x8a, 0x2e];
    case 'ATENCION': return [0xa2, 0x4b, 0x32];
    default: return [0x7a, 0x7a, 0x7a];
  }
}

interface Layout { level: number; body: number; maxItems: number; maxChars: number; maxSources: number; photoWidth: number }
const layout = (level: number): Layout => ({
  level, body: 9.2 - level * 0.6, maxItems: 5 - level, maxChars: 520 - level * 110, maxSources: 10 - level * 2,
  photoWidth: 150 - level * 15,
});

type Style = 'normal' | 'bold' | 'italic' | 'bolditalic';

class Writer {
  readonly doc: jsPDF;
  y = MT;
  constructor(private readonly r: CompleteReport) {
    this.doc = new jsPDF({ unit: 'pt', format: 'a4', compress: true });
    this.doc.setProperties({ title: 'VERDANT AI — Informe de evaluación vegetal', creator: 'VERDANT AI' });
  }

  font(size: number, style: Style, color: RGB) {
    this.doc.setFont('helvetica', style);
    this.doc.setFontSize(size);
    this.doc.setTextColor(...color);
  }

  lines(text: string, width: number): string[] {
    return this.doc.splitTextToSize(safe(text), width) as string[];
  }

  ensure(h: number) {
    if (this.y + h > PAGE_H - MB) { this.doc.addPage(); this.y = MT; }
  }

  /** Párrafo con salto de página línea a línea. */
  para(text: string, size: number, style: Style = 'normal', color: RGB = INK, indent = 0, spacingAfter = 2) {
    this.font(size, style, color);
    const lh = size * 1.32;
    for (const line of this.lines(text, CW - indent)) {
      this.ensure(lh);
      this.doc.text(line, ML + indent, this.y + size);
      this.y += lh;
    }
    this.y += spacingAfter;
  }

  bullet(text: string, size: number, color: RGB = INK) {
    this.font(size, 'normal', color);
    const lh = size * 1.3;
    const ls = this.lines(text, CW - 18);
    ls.forEach((line, i) => {
      this.ensure(lh);
      if (i === 0) this.doc.text('•', ML + 8, this.y + size);
      this.doc.text(line, ML + 18, this.y + size);
      this.y += lh;
    });
  }

  heading(text: string, size: number) {
    this.y += 7;
    this.ensure(size * 1.4 + 3 * size);
    this.font(size, 'bold', FOREST);
    this.doc.text(safe(text), ML, this.y + size);
    this.y += size * 1.3 + 2;
  }

  /** Dibuja cabecera y pie en todas las páginas. */
  decorate() {
    const n = this.doc.getNumberOfPages();
    const date = new Intl.DateTimeFormat('es', { day: 'numeric', month: 'long', year: 'numeric', hour: '2-digit', minute: '2-digit' })
      .format(new Date(this.r.generatedAt));
    for (let p = 1; p <= n; p++) {
      this.doc.setPage(p);
      const d = this.doc;
      d.setFillColor(...BEIGE); d.rect(0, 0, PAGE_W, 72, 'F');
      d.setFillColor(...LEAF); d.rect(0, 72, PAGE_W, 2, 'F');
      logo(d, 40, 18, 44);
      this.font(17, 'bold', FOREST); d.text('VERDANT AI', 92, 36);
      this.font(9.5, 'normal', EARTH); d.text('Informe técnico de evaluación vegetal', 92, 52);
      this.font(8.5, 'normal', [0x44, 0x44, 0x44]);
      d.text(safe('Fecha del análisis: ' + date), PAGE_W - MR, 36, { align: 'right' });
      d.text('Ref. ' + this.r.analysisId.slice(0, 8).toUpperCase(), PAGE_W - MR, 50, { align: 'right' });
      this.font(8, 'italic', LEAF); d.text('«El conocimiento es libre. La naturaleza nos une.»', ML, PAGE_H - 28);
      this.font(8, 'normal', [0x66, 0x66, 0x66]); d.text('Página ' + p, PAGE_W - MR, PAGE_H - 28, { align: 'right' });
    }
  }
}

/** Logotipo vectorial (hoja + lupa + nodos), equivalente al SVG de la página (viewBox 64x64). */
function logo(d: jsPDF, x: number, y: number, size: number) {
  const s = size / 64;
  const P = (sx: number, sy: number): [number, number] => [x + sx * s, y + sy * s];
  d.setFillColor(...LEAF);
  const a = P(10, 54), c1 = P(10, 28), c2 = P(26, 10), b = P(54, 10), c3 = P(54, 38), c4 = P(38, 54);
  d.moveTo(...a); d.curveTo(...c1, ...c2, ...b); d.curveTo(...c3, ...c4, ...a); d.fill();
  d.setDrawColor(...FOREST); d.setLineCap('round'); d.setLineWidth(4 * s);
  d.line(...P(12, 52), ...P(29.5, 34.5));
  d.setFillColor(...PAPER); d.setLineWidth(3.5 * s);
  const lc = P(36, 28); d.circle(lc[0], lc[1], 9 * s, 'FD');
  d.setLineWidth(1.2 * s);
  const n1 = P(32.5, 26), n2 = P(39.5, 25), n3 = P(36, 32);
  d.line(...n1, ...n2); d.line(...n2, ...n3); d.line(...n3, ...n1);
  d.setFillColor(...LEAF);
  for (const n of [n1, n2, n3]) d.circle(n[0], n[1], 1.9 * s, 'F');
}

function render(r: CompleteReport, photo: string | null, L: Layout): jsPDF {
  const w = new Writer(r);
  const d = w.doc;
  const B = L.body;
  const id = r.identification;
  const best = id.candidates[0] ?? null;

  // --- Identificación + foto
  let x0 = ML;
  let photoBottom = w.y;
  if (photo) {
    try {
      const props = d.getImageProperties(photo);
      const maxW = L.photoWidth - 8, maxH = 170 - L.level * 20;
      const k = Math.min(maxW / props.width, maxH / props.height);
      d.addImage(photo, 'JPEG', ML, w.y, props.width * k, props.height * k);
      photoBottom = w.y + props.height * k;
    } catch {
      w.font(B - 1.2, 'normal', GREY); d.text('Fotografía no disponible', ML, w.y + B);
    }
    x0 = ML + L.photoWidth;
  }
  const colW = PAGE_W - MR - x0;
  const labelW = colW * (1.1 / 3.7);
  let y = w.y;
  w.font(B + 6, best ? 'bolditalic' : 'bold', FOREST);
  for (const line of w.lines(best ? best.scientificName : 'Especie no identificada', colW)) { d.text(line, x0, y + B + 6); y += (B + 6) * 1.2; }
  y += 4;
  const row = (label: string, value: string) => {
    w.font(B, 'normal', INK);
    const vl = w.lines(value, colW - labelW - 4);
    w.font(B, 'bold', INK);
    const ll = w.lines(label, labelW - 4);
    ll.forEach((l, i) => d.text(l, x0, y + B + i * B * 1.25));
    w.font(B, 'normal', INK);
    vl.forEach((l, i) => d.text(l, x0 + labelW, y + B + i * B * 1.25));
    y += Math.max(ll.length, vl.length) * B * 1.25 + 3;
  };
  row('Identificación', id.statusLabel);
  if (best) {
    row('Nombre común', best.commonName);
    row('Familia / Género', `${best.family} / ${best.genus}`);
    row('Compatibilidad', `${Math.round(best.confidence * 100)}% de los rasgos comparables coinciden con la ficha`);
  }
  if (id.candidates.length > 1) {
    row('Alternativas', id.candidates.slice(1).map((c) => `${c.scientificName} (${Math.round(c.confidence * 100)}%)`).join('; '));
  }
  w.font(B, 'bold', INK); d.text('Estado de salud', x0, y + 5 + B);
  w.font(B + 0.5, 'bold', WHITE);
  const hl = w.lines(r.health.label, colW - labelW - 10);
  const hh = hl.length * (B + 0.5) * 1.25 + 10;
  d.setFillColor(...healthColor(r.health.status)); d.rect(x0 + labelW, y, colW - labelW, hh, 'F');
  hl.forEach((l, i) => d.text(l, x0 + labelW + 5, y + 5 + B + 0.5 + i * (B + 0.5) * 1.25));
  y += hh;
  w.y = Math.max(y, photoBottom) + 6;

  // --- Resumen ejecutivo
  w.heading('Resumen ejecutivo', B + 2.4);
  w.para(cut(r.executiveSummary, L.maxChars), B);
  if (r.speciesCharacteristics?.trim()) {
    w.heading('Características de la especie', B + 2.4);
    w.para(cut(r.speciesCharacteristics, L.maxChars), B);
  }

  // --- Salud
  w.heading('Evaluación de salud y síntomas detectados', B + 2.4);
  if (r.health.rationale) w.para(cut(r.health.rationale, L.maxChars), B);
  if (r.symptoms.length === 0) w.para('El análisis automático no detectó síntomas visibles.', B);
  for (const s of r.symptoms.slice(0, L.maxItems)) {
    w.bullet((s.origin === 'INDICIO_IMAGEN' ? '[Indicio de color, sin confirmar] ' : s.origin === 'DETECTADO_MODELO' ? '[Detectado por modelo visual] ' : '') + s.description
      + (s.location ? ' — ' + s.location : '') + (s.severity ? ` (${s.severity})` : ''), B);
  }

  // --- Diagnóstico diferencial
  w.heading('Problemas sospechados y diagnóstico diferencial', B + 2.4);
  if (r.differential.length === 0) {
    w.para('No hay hipótesis con suficiente respaldo en la información disponible.', B);
  } else {
    const weights = [2.2, 1.3, 0.8, 1.1, 3.6];
    const total = weights.reduce((a, b) => a + b, 0);
    const cols = weights.map((x) => (x / total) * CW);
    const pad = 4;
    const header = ['Hipótesis', 'Tipo', 'Prob.', 'Estado', 'Evidencia (a favor / en contra)'];
    const drawHeader = () => {
      w.font(B - 0.5, 'bold', WHITE);
      const lh = (B - 0.5) * 1.25;
      const h = lh + pad * 2;
      w.ensure(h + 20);
      d.setFillColor(...FOREST); d.rect(ML, w.y, CW, h, 'F');
      let cx = ML;
      header.forEach((t, i) => { d.text(t, cx + pad, w.y + pad + B - 0.5); cx += cols[i]; });
      w.y += h;
    };
    drawHeader();
    r.differential.slice(0, L.maxItems).forEach((dd, idx) => {
      const ev = '+ ' + cut(dd.evidenceFor, Math.floor(L.maxChars / 3))
        + (dd.evidenceAgainst?.trim() ? '\n- ' + cut(dd.evidenceAgainst, Math.floor(L.maxChars / 4)) : '')
        + (dd.citations.length ? '\n' + dd.citations.map((c) => c.slice(0, c.indexOf(']') + 1)).join(' ') : '');
      const cells: { text: string; size: number; style: Style }[] = [
        { text: dd.name + (dd.causalAgent ? '\n' + dd.causalAgent : ''), size: B, style: 'bold' },
        { text: PROBLEM_TYPES[parseType(dd.type)].short, size: B - 1.2, style: 'normal' },
        { text: dd.likelihood, size: B, style: 'normal' },
        { text: dd.status === 'SOSPECHADA' ? 'Sospechada' : 'Hipótesis', size: B, style: 'normal' },
        { text: ev, size: B - 1.2, style: 'normal' },
      ];
      const wrapped = cells.map((c, i) => { w.font(c.size, c.style, INK); return w.lines(c.text, cols[i] - pad * 2); });
      const h = Math.max(...wrapped.map((ls, i) => ls.length * cells[i].size * 1.25)) + pad * 2;
      if (w.y + h > PAGE_H - MB) { d.addPage(); w.y = MT; drawHeader(); }
      let cx = ML;
      wrapped.forEach((ls, i) => {
        // jsPDF comparte el operador de color de relleno con el del texto: se fija antes de cada celda.
        d.setFillColor(...(idx % 2 === 1 ? BEIGE : WHITE)); d.setDrawColor(...LIGHT); d.setLineWidth(0.5);
        d.rect(cx, w.y, cols[i], h, 'FD');
        w.font(cells[i].size, cells[i].style, i === 4 ? GREY : INK);
        ls.forEach((l, j) => d.text(l, cx + pad, w.y + pad + cells[i].size + j * cells[i].size * 1.25));
        cx += cols[i];
      });
      w.y += h;
    });
    w.y += 3;
    if (r.differentialNotes?.trim()) w.para('Cómo distinguirlas: ' + cut(r.differentialNotes, L.maxChars), B - 1.2, 'normal', GREY);
  }

  // --- Recomendaciones
  w.heading('Recomendaciones', B + 2.4);
  if (r.mainRecommendation) w.para('Recomendación principal: ' + cut(r.mainRecommendation, L.maxChars), B, 'bold');
  const half = (CW - 8) / 2;
  const listLines = (title: string, items: string[]) => {
    const out: { text: string; style: Style; bullet: boolean }[] = [{ text: title, style: 'bold', bullet: false }];
    const list = items.length ? items.slice(0, L.maxItems).map((s) => cut(s, Math.floor(L.maxChars / 2))) : ['Sin elementos específicos.'];
    w.font(B, 'normal', INK);
    for (const it of list) {
      w.lines(it, half - 14).forEach((l, i) => out.push({ text: l, style: 'normal', bullet: items.length > 0 && i === 0 }));
    }
    return out;
  };
  const left = listLines('Tratamiento y manejo', r.treatments);
  const right = listLines('Medidas preventivas', r.prevention);
  const lh = B * 1.3;
  for (let i = 0; i < Math.max(left.length, right.length); i++) {
    w.ensure(lh);
    for (const [col, xBase] of [[left, ML], [right, ML + half + 8]] as const) {
      const it = col[i];
      if (!it) continue;
      w.font(B, it.style, INK);
      if (it.bullet) d.text('•', xBase + 2, w.y + B);
      d.text(it.text, xBase + (it.style === 'bold' ? 0 : 12), w.y + B);
    }
    w.y += lh;
  }
  w.y += 2;
  if (r.additionalInfoNeeded?.length) {
    w.para('Para confirmar: ' + r.additionalInfoNeeded.slice(0, Math.max(2, L.maxItems - 1)).join(' · '), B - 1.2, 'normal', GREY);
  }

  // --- Fuentes
  w.heading('Fuentes consultadas', B + 2.4);
  const small = B - 1.2;
  r.bibliography.slice(0, L.maxSources).forEach((s, i) => {
    const label = `${i + 1}. ${s.name}${s.kind === 'API' ? ' [consulta en tiempo real]' : s.kind === 'MODELO' ? ' [modelo de reconocimiento]' : ''} `;
    w.para(label, small, 'normal', GREY, 0, 0);
    if (s.url) {
      w.font(B - 1.6, 'normal', LEAF);
      const u = safe(cut(s.url, 95));
      w.ensure(small * 1.3);
      d.textWithLink(u, ML + 10, w.y + B - 1.6, { url: s.url });
      d.setDrawColor(...LEAF); d.setLineWidth(0.3);
      d.line(ML + 10, w.y + B - 0.8, ML + 10 + d.getTextWidth(u), w.y + B - 0.8);
      w.y += small * 1.3;
    }
  });
  if (r.bibliography.length > L.maxSources) w.para(`(+${r.bibliography.length - L.maxSources} referencias más en la plataforma)`, small, 'normal', GREY);
  w.y += 2;
  w.para(`Método: ${r.method}. Este informe es orientativo y no sustituye el examen presencial o de laboratorio de un `
    + 'profesional en sanidad vegetal.', small, 'normal', GREY);
  w.decorate();
  return d;
}

/** Genera el PDF y devuelve el documento con su número de páginas (≤ 2 salvo contenido excepcional). */
export function buildPdf(report: CompleteReport, photo: string | null): { blob: Blob; pages: number } {
  let doc: jsPDF | null = null;
  for (let level = 0; level < 4; level++) {
    doc = render(report, photo, layout(level));
    if (doc.getNumberOfPages() <= MAX_PAGES) break;
  }
  return { blob: doc!.output('blob'), pages: doc!.getNumberOfPages() };
}
