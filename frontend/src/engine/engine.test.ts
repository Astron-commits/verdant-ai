import { describe, expect, it } from 'vitest';
import { EMPTY_OBSERVATION, type Observation } from '../types';
import { complete, evaluate, identify, initial, quick, sanitize } from './analysis';
import { computeFeatures, type Pixels } from './imageFeatures';
import { CATALOG, PROBLEMS, SPECIES } from './kb';
import { buildPdf } from './pdf';

const tomato = SPECIES.find((s) => s.scientificName === 'Solanum lycopersicum')!;
const tomatoTraits = Object.fromEntries(Object.entries(tomato.traits).map(([k, v]) => [k, v[0]]));
const obs = (o: Partial<Observation>): Observation => ({ ...EMPTY_OBSERVATION, ...o });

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

describe('base de conocimiento empaquetada', () => {
  it('conserva todas las especies, enfermedades, plagas y el catálogo', () => {
    expect(SPECIES.length).toBe(25);
    expect(PROBLEMS.filter((p) => p.kind === 'ENFERMEDAD').length).toBe(27);
    expect(PROBLEMS.filter((p) => p.kind === 'PLAGA').length).toBe(12);
    expect(CATALOG.traits.length).toBeGreaterThan(5);
  });
});

describe('clave de identificación', () => {
  it('sin rasgos ni especie declarada: información insuficiente (las fotos solas no identifican)', () => {
    const r = identify(sanitize(EMPTY_OBSERVATION));
    expect(r.status).toBe('INSUFICIENTE');
    expect(r.candidates).toHaveLength(0);
  });
  it('rasgos completos del tomate: tomate como primera especie compatible', () => {
    const r = identify(sanitize(obs({ traits: tomatoTraits })));
    expect(['PROBABLE', 'INCIERTA']).toContain(r.status);
    expect(r.candidates[0].species.id).toBe(tomato.id);
  });
  it('especie declarada con rasgos coincidentes: confirmada', () => {
    const r = identify(sanitize(obs({ declaredSpeciesId: tomato.id, traits: { fruit: 'baya', leafType: 'compuesta' } })));
    expect(r.status).toBe('CONFIRMADA');
  });
  it('especie declarada con un rasgo contradictorio: incierta, con el conflicto explicado', () => {
    const r = identify(sanitize(obs({ declaredSpeciesId: tomato.id, traits: { leafType: 'simple', fruit: 'baya' } })));
    expect(r.status).toBe('INCIERTA');
    expect(r.explanation).toMatch(/no coincide/);
  });
  it('descarta códigos que no existen en el catálogo', () => {
    const s = sanitize(obs({ traits: { leafType: 'inventado', foo: 'bar' }, symptoms: ['nada', 'manchas_concentricas'] }));
    expect(s.traits).toEqual({});
    expect(s.symptoms).toEqual(['manchas_concentricas']);
  });
});

describe('análisis completo', () => {
  const green = solid(256, 256, greenWithTexture);
  const features = computeFeatures(1, 'Planta completa', 1024, 1024, green, solid(512, 512, greenWithTexture));

  it('las fotos verdes y nítidas no generan indicios falsos', () => {
    expect(features.vegetationPct).toBeGreaterThan(95);
    expect(features.indicators).toHaveLength(0);
    expect(features.usable).toBe(true);
  });

  it('una foto amarilla junto a zonas verdes genera el indicio de amarilleo, sin confirmarlo', () => {
    const half = solid(256, 256, (x, y) => (x < 128 ? greenWithTexture(x, y) : [215, 190, 40]));
    const f = computeFeatures(2, 'Hojas', 1024, 1024, half, solid(512, 512, (x, y) => (x < 256 ? greenWithTexture(x, y) : [215, 190, 40])));
    expect(f.indicators.map((i) => i.code)).toContain('AMARILLEO');
  });

  it('síntoma de manchas concéntricas en tomate: tizón temprano sospechado, informe rápido y completo', () => {
    const ev = evaluate(obs({ traits: tomatoTraits, symptoms: ['manchas_concentricas'], locations: [] }), [features]);
    const r = initial('00000000-test', ev);
    expect(r.status).toBe('COMPLETED');
    expect(r.causes[0].name).toMatch(/Tizón temprano/);
    expect(r.causes[0].status).toBe('SOSPECHADA');
    expect(r.health.status).toBe('ATENCION');
    const q = quick(r);
    expect(q.identification).toMatch(/Tomate/);
    expect(q.method).toMatch(/sin inteligencia artificial/);
    const c = complete(r, ev, [], [{ sourceCode: 'GBIF', sourceName: 'GBIF', ok: false, results: 0, message: 'sin red' }], r.notices);
    expect(c.differential.length).toBeGreaterThan(0);
    expect(c.bibliography.every((b) => b.kind === 'BASE_LOCAL')).toBe(true);
  });

  it('sin síntomas declarados no inventa enfermedades', () => {
    const ev = evaluate(obs({ traits: tomatoTraits, noSymptoms: true }), [features]);
    const r = initial('00000000-test', ev);
    expect(r.causes).toHaveLength(0);
  });

  it('el PDF no supera dos páginas aunque se marquen todos los síntomas', () => {
    const all = CATALOG.symptomGroups.flatMap((g) => g.items.map((i) => i.code));
    const ev = evaluate(obs({ traits: tomatoTraits, symptoms: all, locations: CATALOG.locations.map((l) => l.code), context: CATALOG.context.map((c) => c.code) }), [features]);
    const r = initial('00000000-test', ev);
    const c = complete(r, ev, [], [], r.notices);
    const pdf = buildPdf(c, null);
    expect(pdf.pages).toBeLessThanOrEqual(2);
    expect(pdf.blob.size).toBeGreaterThan(2000);
  });
});
