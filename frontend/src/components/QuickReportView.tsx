import type { QuickReport } from '../types';
import { CauseItem, HealthBadge, List, Notices, SourceList } from './shared';

export function QuickReportView({ report }: { report: QuickReport }) {
  return (
    <article className="card report quick-report">
      <header className="report-head">
        <h3>Informe rápido</h3>
        <span className="muted small">Método: {report.method}</span>
      </header>
      <Notices notices={report.notices} />
      <div className="report-grid">
        <div><span className="label">Identificación</span><p>{report.identification}</p></div>
        <div><span className="label">Estado general</span><HealthBadge health={report.health} /></div>
      </div>
      {report.summary && <p className="lead-sm">{report.summary}</p>}
      <span className="label">Síntomas detectados</span>
      <List items={report.symptoms} empty="El análisis automático no detectó síntomas visibles." />
      <span className="label">Posibles causas</span>
      {report.causes.length ? <ul className="causes">{report.causes.map((c) => <CauseItem key={c.name} cause={c} />)}</ul>
        : <p className="muted">Sin causas identificadas.</p>}
      <div className="main-rec"><span className="label">Recomendación principal</span><p>{report.mainRecommendation}</p></div>
      <span className="label">Fuentes consultadas</span>
      <SourceList sources={report.sources} />
    </article>
  );
}
