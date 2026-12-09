import { useEffect, useState } from 'react';
import { LogoMark } from './Logo';

const DEFAULT_STEPS = [
  'Reconociendo la especie en las fotografías...',
  'Revisando las hojas en busca de enfermedades...',
  'Midiendo cambios de color...',
  'Consultando la base botánica...',
];

/** Progreso del análisis. Si recibe el paso real (descarga de modelos, foto analizada), lo muestra con su porcentaje. */
export function AnalysisProgress({ steps = DEFAULT_STEPS, title, progress }: {
  steps?: string[]; title?: string; progress?: { step: string; fraction: number | null } | null;
}) {
  const [i, setI] = useState(0);
  useEffect(() => {
    if (progress) return undefined;
    const t = setInterval(() => setI((x) => (x + 1) % steps.length), 2200);
    return () => clearInterval(t);
  }, [steps.length, progress]);
  const fraction = progress?.fraction ?? null;
  return (
    <div className="progress" role="status" aria-live="polite">
      <div className="progress-mark"><LogoMark size={52} /></div>
      {title && <p className="progress-title">{title}</p>}
      <p className="progress-step" key={progress?.step ?? i}>
        {progress ? progress.step : steps[i]}{fraction !== null ? ` (${Math.round(fraction * 100)} %)` : ''}
      </p>
      <div className={`progress-bar${fraction !== null ? ' determinate' : ''}`}>
        <span style={fraction !== null ? { width: `${Math.max(4, fraction * 100)}%` } : undefined} />
      </div>
    </div>
  );
}
