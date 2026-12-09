import { describe, expect, it } from 'vitest';
import type { OrganCode, PhotoVision, VisualFindings } from '../types';
import { complete, evaluate, INSUFFICIENT_MESSAGE, initial, quick } from './analysis';
import { DISEASE_LABELS } from './diseaseLabels';
import { computeFeatures, type Pixels } from './imageFeatures';
import { PROBLEMS, SPECIES } from './kb';
import { buildPdf } from './pdf';

// Las pruebas usan salidas de modelo fijas (no hay red ni WebAssembly en vitest): verifican la fusión de
// resultados, los filtros de coherencia y los informes. Los modelos reales se prueban en el navegador (e2e).

function solid(w: number, h: number, rgb: (x: number, y: number) => [number, number, number]): Pixels {
  const data = new Uint8ClampedArray(w * h * 4);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const [r, g, b] = rgb(x, y);
    const i = (y * w + x) * 4;
    data[i] = r; data[i + 1] = g; data[i + 2] = b; data[i + 3] = 255;
  }
  return { data, width: w, height: h };
}
const greenWithTexture = (x: number, y: number): [number, number, number] => ((x + y) % 2 ? [40, 140, 50] : [60, 170, 70]);
const green = computeFeatures(1, 'Fotografía general de la planta', 1024, 1024, solid(256, 256, greenWithTexture), solid(512, 512, greenWithTexture));

const KB_IN_CLEF = ['Solanum tuberosum', 'Malus domestica', 'Rosa spp.', 'Zea mays'];
const disease = (name: string) => DISEASE_LABELS.findIndex((l) => l.name === name);

function photo(p: Partial<PhotoVision> & { organ?: OrganCode; organProb?: number }): PhotoVision {
  const organ = p.organ ?? 'PLANTA';
  const organProb = p.organProb ?? 0.8;
  return {
    slot: p.slot ?? 1, organs: p.organs ?? [{ code: organ, prob: organProb }, { code: 'OBJETO', prob: 1 - organProb }],
    clef: p.clef ?? [], clefKb: p.clefKb ?? {}, topFamily: p.topFamily ?? null, clip: p.clip ?? [],
    disease: p.disease ?? null, diseaseTop3: p.diseaseTop3 ?? [],
  };
}
const findings = (photos: PhotoVision[]): VisualFindings =>
  ({ photos, models: ['test'], diseaseModelAvailable: true, kbInClef: KB_IN_CLEF });

describe('base de conocimiento empaquetada', () => {
  it('conserva todas las especies, enfermedades y plagas', () => {
    expect(SPECIES.length).toBe(25);
    expect(PROBLEMS.filter((p) => p.kind === 'ENFERMEDAD').length).toBe(27);
    expect(PROBLEMS.filter((p) => p.kind === 'PLAGA').length).toBe(12);
  });
  it('las 38 clases del modelo de hojas están traducidas y sus fichas existen en la base', () => {
    expect(DISEASE_LABELS).toHaveLength(38);
    for (const l of DISEASE_LABELS.filter((x) => x.kbProblem)) {
      expect(PROBLEMS.some((p) => p.name.startsWith(l.kbProblem!)), l.kbProblem!).toBe(true);
    }
  });
});

describe('análisis automático (sin preguntas al usuario)', () => {
  it('si ninguna foto muestra una planta, pide fotos mejores con el mensaje acordado', () => {
    const ev = evaluate([green], findings([photo({ organ: 'PERSONA', organProb: 0.9 })]));
    const r = initial('t', ev);
    expect(r.status).toBe('NEEDS_MORE_PHOTOS');
    expect(r.message).toBe(INSUFFICIENT_MESSAGE);
    expect(r.causes).toHaveLength(0);
  });

  it('Pl@ntNet seguro sobre una especie de la base: identificación probable (nunca confirmada)', () => {
    const ev = evaluate([green], findings([photo({ organ: 'FLOR', clefKb: { 'Rosa spp.': 0.82 },
      clef: [{ species: 'Rosa chinensis Jacq.', genus: 'Rosa', family: 'Rosaceae', prob: 0.5 }],
      topFamily: { family: 'Rosaceae', prob: 0.9 } })]));
    const r = initial('t', ev);
    expect(r.status).toBe('COMPLETED');
    expect(r.identification!.status).toBe('PROBABLE');
    expect(r.identification!.candidates[0].scientificName).toBe('Rosa spp.');
    expect(r.identification!.candidates[0].source).toMatch(/Pl@ntNet/);
    expect(r.health.status).toBe('BUENA');
  });

  it('especie fuera de la base: la nombra sin inventar ficha', () => {
    const ev = evaluate([green], findings([photo({ organ: 'FLOR',
      clef: [{ species: 'Bellis perennis L.', genus: 'Bellis', family: 'Asteraceae', prob: 0.7 }],
      topFamily: { family: 'Asteraceae', prob: 0.8 } })]));
    const r = initial('t', ev);
    expect(r.identification!.status).toBe('PROBABLE');
    expect(r.identification!.candidates[0].scientificName).toBe('Bellis perennis');
    expect(r.identification!.candidates[0].inKnowledgeBase).toBe(false);
  });

  it('puntuaciones bajas y repartidas: especie incierta', () => {
    const ev = evaluate([green], findings([photo({ clefKb: { 'Solanum tuberosum': 0.3, 'Malus domestica': 0.28 } })]));
    expect(initial('t', ev).identification!.status).toBe('INCIERTA');
  });

  it('hoja de papa con tizón temprano detectado por el modelo: diagnóstico sospechado con ficha y tratamiento', () => {
    const ev = evaluate([green], findings([photo({ organ: 'HOJA', clefKb: { 'Solanum tuberosum': 0.6 },
      topFamily: { family: 'Solanaceae', prob: 0.85 }, disease: { index: disease('Tizón temprano de la papa'), prob: 0.95 } })]));
    const r = initial('t', ev);
    expect(r.identification!.candidates[0].scientificName).toBe('Solanum tuberosum');
    expect(r.health.status).toBe('ATENCION');
    expect(r.causes[0].name).toMatch(/Tizón temprano/);
    expect(r.causes[0].status).toBe('SOSPECHADA');
    expect(r.symptoms.some((s) => s.origin === 'DETECTADO_MODELO')).toBe(true);
    expect(r.recommendations.length).toBeGreaterThan(0);
    expect(r.sources.some((s) => s.kind === 'MODELO')).toBe(true);
    const q = quick(r);
    expect(q.identification).toMatch(/Papa|Solanum tuberosum/i);
    const c = complete(r, ev, [], [{ sourceCode: 'GBIF', sourceName: 'GBIF', ok: false, results: 0, message: 'sin red' }], r.notices);
    expect(c.differential[0].name).toMatch(/Tizón temprano/);
    const pdf = buildPdf(c, null);
    expect(pdf.pages).toBeLessThanOrEqual(2);
    expect(pdf.blob.size).toBeGreaterThan(2000);
  });

  it('descarta una enfermedad cuando Pl@ntNet ve otra familia de plantas', () => {
    const ev = evaluate([green], findings([photo({ organ: 'HOJA', clefKb: { 'Rosa spp.': 0.7 },
      topFamily: { family: 'Rosaceae', prob: 0.8 }, disease: { index: disease('Tizón tardío del tomate'), prob: 0.97 } })]));
    const r = initial('t', ev);
    expect(r.causes.some((c) => /Tizón/.test(c.name))).toBe(false);
    expect(ev.rejected.length).toBe(1);
  });

  it('descarta resultados del modelo de hojas con poca confianza', () => {
    const ev = evaluate([green], findings([photo({ organ: 'HOJA', clefKb: { 'Solanum tuberosum': 0.6 },
      disease: { index: disease('Tizón tardío de la papa'), prob: 0.5 } })]));
    expect(ev.detected).toHaveLength(0);
    expect(initial('t', ev).causes.some((c) => /Tizón/.test(c.name))).toBe(false);
  });

  it('una foto segura de la flor basta aunque la foto de hojas sea dudosa', () => {
    const ev = evaluate([green], findings([
      photo({ slot: 1, organ: 'FLOR', clef: [{ species: 'Bellis perennis L.', genus: 'Bellis', family: 'Asteraceae', prob: 0.9 }] }),
      photo({ slot: 2, organ: 'HOJA', clef: [{ species: 'Plantago major L.', genus: 'Plantago', family: 'Plantaginaceae', prob: 0.08 }] }),
    ]));
    expect(initial('t', ev).identification!.status).toBe('PROBABLE');
  });

  it('dos fotos que muestran con seguridad especies distintas: incierta', () => {
    const ev = evaluate([green], findings([
      photo({ slot: 1, organ: 'FLOR', clef: [{ species: 'Bellis perennis L.', genus: 'Bellis', family: 'Asteraceae', prob: 0.9 }] }),
      photo({ slot: 2, organ: 'FLOR', clef: [{ species: 'Dahlia pinnata Cav.', genus: 'Dahlia', family: 'Asteraceae', prob: 0.7 }] }),
    ]));
    expect(initial('t', ev).identification!.status).toBe('INCIERTA');
  });

  it('si los modelos no reconocen la planta ni la hoja, no afirma que esté sana', () => {
    const ev = evaluate([green], findings([photo({ organ: 'HOJA',
      clef: [{ species: 'Valeriana tripteris L.', genus: 'Valeriana', family: 'Caprifoliaceae', prob: 0.1 }],
      disease: { index: disease('Tizón norteño de la hoja del maíz'), prob: 0.7 } })]));
    const r = initial('t', ev);
    expect(r.health.status).toBe('INDETERMINADO');
    expect(r.health.rationale).toContain(INSUFFICIENT_MESSAGE);
    expect(r.causes).toHaveLength(0);
  });

  it('las fotos verdes y nítidas no generan indicios de color falsos', () => {
    expect(green.vegetationPct).toBeGreaterThan(95);
    expect(green.indicators).toHaveLength(0);
    expect(green.usable).toBe(true);
  });

  it('una foto amarilla junto a zonas verdes genera el indicio de amarilleo, sin confirmarlo', () => {
    const half = solid(256, 256, (x, y) => (x < 128 ? greenWithTexture(x, y) : [215, 190, 40]));
    const f = computeFeatures(2, 'Hojas', 1024, 1024, half, solid(512, 512, (x, y) => (x < 256 ? greenWithTexture(x, y) : [215, 190, 40])));
    expect(f.indicators.map((i) => i.code)).toContain('AMARILLEO');
  });
});
