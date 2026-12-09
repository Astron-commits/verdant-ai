export const ACCEPTED_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
export const ACCEPTED_EXTENSIONS = ['.jpg', '.jpeg', '.png', '.webp'];

/** Devuelve un mensaje de error en español o null si el archivo es válido. */
export function validateImageFile(file: Pick<File, 'name' | 'type' | 'size'>, maxMb: number): string | null {
  const name = file.name.toLowerCase();
  const extOk = ACCEPTED_EXTENSIONS.some((e) => name.endsWith(e));
  const typeOk = file.type === '' || ACCEPTED_TYPES.includes(file.type);
  if (!extOk || !typeOk) return 'Formato no admitido. Usa imágenes JPG, JPEG, PNG o WEBP.';
  if (file.size === 0) return 'El archivo está vacío.';
  if (file.size > maxMb * 1024 * 1024) return `La imagen supera el máximo de ${maxMb} MB.`;
  return null;
}

export function percent(value: number | null | undefined): string {
  if (value == null || Number.isNaN(value)) return '—';
  return `${Math.round(value * 100)} %`;
}
