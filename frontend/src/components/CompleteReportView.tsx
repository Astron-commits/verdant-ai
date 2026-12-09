import { api } from '../api/client';
import type { CompleteReport } from '../types';
import { ConfidenceBar, HealthBadge, IdentificationBadge, List, Notices, SourceList } from './shared';

export function CompleteReportView({ report }: { report: CompleteReport }) {
  const best = report.identification.candidates[0];
  return (
    <article className="card report complete-report">
      <header className="report-head">
        <h3>Informe completo</h3>
        <div className="pdf-actions">
          <a className="btn btn-secondary" href={api.pdfUrl(report.analysisId)} target="_blank" rel="noopener noreferrer">Ver PDF</a>
          <a className="btn btn-primary" href={api.pdfUrl(report.analysisId, true)}
            download={`VERDANT-AI-informe-${report.analysisId.slice(0, 8)}.pdf`}>Descargar PDF</a>
        </div>
      </header>
      <Notices notices={report.notices} />

      <section><h4>1. Identificación botánica</h4>
        <IdentificationBadge status={report.identification.status} label={report.identification.statusLabel} />
        {best ? (
          <>
            <p><strong>{best.commonName}</strong> — <em>{best.scientificName}</em> · {best.family}</p>
            <ConfidenceBar value={best.confidence} label="Coincidencia visual" />
          </>
        ) : <p className="muted">Especie no identificada.</p>}
        <p className="muted">{report.identification.explanation}</p>
        {report.identification.candidates.length > 1 && (
          <p className="muted">Otras especies compatibles: {report.identification.candidates.slice(1).map((c) => `${c.commonName} (${c.scientificName})`).join(', ')}</p>
        )}
      </section>
      <section><h4>2. Características de la especie</h4><p>{report.speciesCharacteristics ?? '—'}</p></section>
      <section><h4>3. Evaluación del estado de salud</h4><HealthBadge health={report.health} />
        {report.executiveSummary && <p className="lead-sm">{report.executiveSummary}</p>}
        {report.health.rationale && <p>{report.health.rationale}</p>}</section>
      <section><h4>4. Síntomas detectados</h4>
        <List items={report.symptoms.map((s) => (s.origin === 'INDICIO_IMAGEN' ? 'Indicio de color (sin confirmar): ' : s.origin === 'DETECTADO_MODELO' ? 'Detectado por el modelo visual: ' : '') + s.description + (s.location ? ` — ${s.location}` : ''))} empty="El análisis automático no detectó síntomas visibles." /></section>
      <section><h4>5–7. Problemas sospechados, diagnóstico diferencial y evidencia</h4>
        {report.differential.length === 0 ? <p className="muted">No hay problemas registrados en la base local que coincidan con lo detectado en las fotografías.</p> : (
          <div className="table-wrap">
            <table className="diff-table">
              <thead><tr><th>Hipótesis</th><th>Tipo</th><th>Probabilidad</th><th>Estado</th><th>Evidencia</th></tr></thead>
              <tbody>
                {report.differential.map((d) => (
                  <tr key={d.name}>
                    <td><strong>{d.name}</strong>{d.causalAgent && <><br /><em className="muted">{d.causalAgent}</em></>}</td>
                    <td>{d.typeLabel}</td>
                    <td>{d.likelihood}</td>
                    <td>{d.status === 'SOSPECHADA' ? 'Sospechada' : 'Hipótesis'}</td>
                    <td>
                      {d.evidenceFor && <p>A favor: {d.evidenceFor}</p>}
                      {d.evidenceAgainst && <p className="muted">En contra / por confirmar: {d.evidenceAgainst}</p>}
                      {d.citations.length > 0 && <p className="small muted">{d.citations.join(' · ')}</p>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        {report.differentialNotes && <p><strong>Cómo distinguirlas:</strong> {report.differentialNotes}</p>}
      </section>
      <section><h4>8. Recomendaciones de tratamiento</h4>
        {report.mainRecommendation && <p className="main-rec-inline"><strong>Principal:</strong> {report.mainRecommendation}</p>}
        <List items={report.treatments} empty="Sin tratamientos específicos." /></section>
      <section><h4>9. Medidas preventivas</h4><List items={report.prevention} empty="Sin medidas específicas." />
        {report.additionalInfoNeeded.length > 0 && (<><p className="muted small"><strong>Para confirmar:</strong></p><List items={report.additionalInfoNeeded} /></>)}
      </section>
      <section><h4>10. Fuentes bibliográficas</h4>
        <SourceList sources={report.bibliography} />
        <div className="source-status">
          {report.externalSources.map((s) => (
            <span key={s.sourceCode} className={`status-pill ${s.ok ? 'ok' : 'fail'}`} title={s.message}>
              {s.sourceCode}: {s.ok ? `${s.results} resultado(s)` : s.message}
            </span>
          ))}
        </div>
        <p className="muted small">Método: {report.method}. Este informe es orientativo y no sustituye el examen de un profesional en sanidad vegetal.</p>
      </section>
    </article>
  );
}
