/**
 * Redimensiona en el navegador las fotografías muy grandes antes de subirlas
 * (menos datos, análisis más rápido). Si el navegador no puede decodificar la
 * imagen, se envía el archivo original y el servidor la validará.
 */
const MAX_SIDE = 2000;
const RESIZE_ABOVE_BYTES = 1.5 * 1024 * 1024;

export async function compressIfNeeded(file: File): Promise<File> {
  if (file.size < RESIZE_ABOVE_BYTES) return file;
  try {
    const bitmap = await createImageBitmap(file);
    const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
    const w = Math.round(bitmap.width * scale);
    const h = Math.round(bitmap.height * scale);
    const canvas = document.createElement('canvas');
    canvas.width = w;
    canvas.height = h;
    const ctx = canvas.getContext('2d');
    if (!ctx) return file;
    ctx.drawImage(bitmap, 0, 0, w, h);
    bitmap.close();
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.88));
    if (!blob || blob.size >= file.size) return file;
    return new File([blob], file.name.replace(/\.[^.]+$/, '') + '.jpg', { type: 'image/jpeg' });
  } catch {
    return file;
  }
}
