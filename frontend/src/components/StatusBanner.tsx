import type { PlatformStatus } from '../types';

export function StatusBanner({ status, offline }: { status: PlatformStatus | null; offline: boolean }) {
  if (offline) {
    return <div className="status-banner warn">No se pudo contactar con el backend de VERDANT AI. Inícialo y recarga la página.</div>;
  }
  if (!status) return null;
  const msgs: string[] = [];
  if (status.demoMode) msgs.push('Modo demostración activo: la observación visual es un ejemplo fijo y no analiza tus fotos.');
  else if (!status.vision.configured) msgs.push('Falta configurar GEMINI_API_KEY: el análisis de fotografías no está disponible.');
  if (!status.reasoning.configured) msgs.push('DeepSeek no está configurado: los informes se basarán solo en la base botánica local.');
  if (!msgs.length) return null;
  return <div className={`status-banner ${status.demoMode ? 'demo' : 'warn'}`}>{msgs.join(' ')}</div>;
}
