// Normalización ligera de texto en español (port de TextMatcher.java).
const STOP = new Set([
  'de', 'del', 'la', 'las', 'el', 'los', 'un', 'una', 'unos', 'unas', 'con', 'sin', 'por', 'para', 'que',
  'en', 'y', 'o', 'a', 'al', 'se', 'su', 'sus', 'es', 'son', 'como', 'mas', 'muy', 'hoja', 'hojas',
  'planta', 'plantas', 'zona', 'zonas', 'parte', 'partes', 'puede', 'pueden', 'visible', 'visibles',
  'presenta', 'presentan', 'algunas', 'algunos', 'otras', 'otros', 'sobre', 'entre', 'desde', 'hasta',
  'cerca', 'tambien', 'aspecto', 'posible', 'posibles', 'general', 'imagen', 'foto', 'color',
  'superficie', 'superior', 'inferior', 'nivel', 'tipo', 'forma', 'this', 'the', 'and', 'with',
]);

export function normalize(s: string | null | undefined): string {
  if (!s) return '';
  return s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
}

export function stem(w: string): string {
  let s = w;
  if (s.endsWith('es') && s.length > 5) s = s.slice(0, -2);
  else if (s.endsWith('s') && s.length > 4) s = s.slice(0, -1);
  return s.length > 6 ? s.slice(0, 6) : s;
}

export function stems(text: string | null | undefined): Set<string> {
  const out = new Set<string>();
  for (const w of normalize(text).split(/[^a-z0-9]+/)) {
    if (w.length < 3 || STOP.has(w)) continue;
    out.add(stem(w));
  }
  return out;
}
