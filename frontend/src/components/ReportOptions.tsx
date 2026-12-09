import { useState } from 'react';
import { ApiError, api } from '../api/client';
import type { ApiErrorBody, CompleteReport, QuickReport } from '../types';
import { AnalysisProgress } from './AnalysisProgress';
import { CompleteReportView } from './CompleteReportView';
import { ErrorBox } from './ErrorBox';
import { QuickReportView } from './QuickReportView';

const COMPLETE_STEPS = [
  'Consultando fuentes especializadas (GBIF, POWO)...',
  'Comparando la información recuperada...',
  'Elaborando el diagnóstico diferencial...',
  'Preparando el informe técnico en PDF...',
];

function toError(e: unknown): ApiErrorBody {
  return e instanceof ApiError ? e.body : { code: 'UNKNOWN', message: 'Error inesperado.', retryable: true };
}

export function ReportOptions({ analysisId, onNewAnalysis }: { analysisId: string; onNewAnalysis: () => void }) {
  const [quick, setQuick] = useState<QuickReport | null>(null);
  const [complete, setComplete] = useState<CompleteReport | null>(null);
  const [loading, setLoading] = useState<'quick' | 'complete' | null>(null);
  const [error, setError] = useState<{ kind: 'quick' | 'complete'; body: ApiErrorBody } | null>(null);

  const runQuick = async () => {
    setLoading('quick'); setError(null);
    try { setQuick(await api.quickReport(analysisId)); } catch (e) { setError({ kind: 'quick', body: toError(e) }); }
    finally { setLoading(null); }
  };
  const runComplete = async () => {
    setLoading('complete'); setError(null);
    try { setComplete(await api.completeReport(analysisId)); } catch (e) { setError({ kind: 'complete', body: toError(e) }); }
    finally { setLoading(null); }
  };

  return (
    <div className="report-options">
      <h3>Elige tu informe</h3>
      <div className="option-buttons">
        <button className="option" onClick={runQuick} disabled={loading !== null}>
          <span className="option-title">INFORME RÁPIDO</span>
          <span className="option-desc">Respuesta inmediata y concisa en esta página.</span>
        </button>
        <button className="option option-strong" onClick={runComplete} disabled={loading !== null}>
          <span className="option-title">INFORME COMPLETO</span>
          <span className="option-desc">Investigación en varias fuentes y PDF técnico de hasta dos páginas.</span>
        </button>
      </div>
      {loading === 'quick' && <AnalysisProgress steps={['Organizando la información botánica...', 'Preparando el informe rápido...']} />}
      {loading === 'complete' && <AnalysisProgress title="El informe completo puede tardar un poco más." steps={COMPLETE_STEPS} />}
      {error && <ErrorBox error={error.body} onRetry={error.kind === 'quick' ? runQuick : runComplete} />}
      {quick && <QuickReportView report={quick} />}
      {complete && <CompleteReportView report={complete} />}
      <div className="new-analysis">
        <button className="btn btn-ghost" onClick={onNewAnalysis}>↺ Realizar un nuevo análisis</button>
      </div>
    </div>
  );
}
