import type { PlatformStatus } from '../types';

export function StatusBanner({ status, offline }: { status: PlatformStatus | null; offline: boolean }) {
  if (offline) {
    return (
      <div className="status-banner warn">
        No se pudo contactar con el servidor de VERDANT AI. Si estuvo inactivo, puede tardar hasta un minuto en
        despertar: espera unos segundos y recarga la página.
      </div>
    );
  }
  if (!status || status.analysisAvailable) return null;
  return <div className="status-banner warn">El análisis no está disponible en este momento.</div>;
}
