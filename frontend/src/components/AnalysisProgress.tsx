import { useEffect, useState } from 'react';
import { LogoMark } from './Logo';

const DEFAULT_STEPS = [
  'Analizando características de la planta...',
  'Comparando patrones botánicos...',
  'Evaluando posibles síntomas...',
  'Consultando la base botánica...',
];

export function AnalysisProgress({ steps = DEFAULT_STEPS, title }: { steps?: string[]; title?: string }) {
  const [i, setI] = useState(0);
  useEffect(() => {
    const t = setInterval(() => setI((x) => (x + 1) % steps.length), 2200);
    return () => clearInterval(t);
  }, [steps.length]);
  return (
    <div className="progress" role="status" aria-live="polite">
      <div className="progress-mark"><LogoMark size={52} /></div>
      {title && <p className="progress-title">{title}</p>}
      <p className="progress-step" key={i}>{steps[i]}</p>
      <div className="progress-bar"><span /></div>
    </div>
  );
}
