import type { AnalysisResult } from '../types';
import { CauseItem, ConfidenceBar, HealthBadge, IdentificationBadge, List, Notices, SourceList } from './shared';

interface Props {
  result: AnalysisResult;
  onAddPhotos: () => void;
}

export function Results({ result, onAddPhotos }: Props) {
  if (result.status !== 'COMPLETED' || !result.identification) {
    return (
      <div className="card needs-more">
        <h3>Las fotografías no son suficientes</h3>
        <p>{result.message}</p>
        {result.health.rationale && <p className="muted">{result.health.rationale}</p>}
        {result.requestedPhotos.length > 0 && (<><p><strong>Qué puedes mejorar (opcional):</strong></p><List items={result.requestedPhotos} /></>)}
        <button className="btn btn-primary" onClick={onAddPhotos}>Cambiar o añadir fotografías</button>
      </div>
    );
  }
  const id = result.identification;
  const best = id.candidates.length ? id.candidates[0] : null;
  const d = id.details;
  const detected = result.symptoms.filter((s) => s.origin === 'DETECTADO_MODELO');
  const indicators = result.symptoms.filter((s) => s.origin === 'INDICIO_IMAGEN');
  const undetermined = result.health.status === 'INDETERMINADO';
  const name = (c: { commonName: string; scientificName: string; inKnowledgeBase: boolean }) =>
    (c.inKnowledgeBase ? `${c.commonName} (${c.scientificName})` : c.scientificName);

  return (
    <>
      <p className={`result-headline ${id.ambiguous ? 'ambiguous' : ''}`}>{result.message}</p>

      <div className="cards">
        {/* Tarjeta 1: Identificación botánica */}
        <article className="card card-wide">
          <header className="card-head"><span className="card-num">1</span><h3>Identificación botánica</h3></header>
          <div className="id-status">
            <IdentificationBadge status={id.status} label={id.statusLabel} />
            <p>{id.explanation}</p>
          </div>
          {id.candidates.length > 0 && (
            <ol className="candidates">
              {id.candidates.map((c, i) => (
                <li key={c.scientificName} className={i === 0 ? 'top' : ''}>
                  <div>
                    <p className="common-name">{c.inKnowledgeBase ? c.commonName : <em>{c.scientificName}</em>}</p>
                    {c.inKnowledgeBase && <p className="sci-name"><em>{c.scientificName}</em></p>}
                    <p className="muted">Familia {c.family} · Género <em>{c.genus}</em> · {c.inKnowledgeBase ? 'Ficha en la base VERDANT' : 'Sin ficha en la base VERDANT'}</p>
                    {c.keyFeatures.length > 0 && <p className="features">✓ {c.keyFeatures.join(' · ')}</p>}
                  </div>
                  <ConfidenceBar value={c.confidence} label={`Coincidencia visual${c.source ? ` (${c.source})` : ''}`} />
                </li>
              ))}
            </ol>
          )}
          <dl className="details">
            {d?.observedHabit && (<><dt>Qué muestran las fotos</dt><dd>{d.observedHabit}</dd></>)}
            {d?.description && (<><dt>Características principales</dt><dd>{d.description}</dd></>)}
            {d?.leaves && (<><dt>Hojas de la especie</dt><dd>{d.leaves}</dd></>)}
            {d?.flowersFruits && (<><dt>Flores y frutos</dt><dd>{d.flowersFruits}</dd></>)}
            {d?.growingConditions && (<><dt>Condiciones de crecimiento</dt><dd>{d.growingConditions}</dd></>)}
          </dl>
          {d && !d.taxonomyVerified && best?.inKnowledgeBase && (
            <p className="muted small">La taxonomía de esta ficha aún no se ha verificado con GBIF.</p>
          )}
        </article>

        {/* Tarjeta 2: Estado de salud */}
        <article className="card">
          <header className="card-head"><span className="card-num">2</span><h3>Estado de salud</h3></header>
          <div className={`health-visual hv-${result.health.status.toLowerCase()}`}>
            <span className="health-dot" />
            <HealthBadge health={result.health} />
          </div>
          {result.health.rationale && <p>{result.health.rationale}</p>}
          {result.imageAnalysis.length > 0 && (
            <div className="image-metrics">
              <p className="label">Medición de las fotos</p>
              {result.imageAnalysis.map((f) => (
                <p key={f.slot} className="muted small">
                  Foto {f.slot}: vegetación {Math.round(f.vegetationPct)} %, tonos amarillos {Math.round(f.yellowPct)} %,
                  zonas oscuras {Math.round(f.lesionPct)} %{f.qualityIssues.length ? ` · ${f.qualityIssues.join(' ')}` : ''}
                </p>
              ))}
            </div>
          )}
        </article>

        {/* Tarjeta 3: Síntomas detectados */}
        <article className="card">
          <header className="card-head"><span className="card-num">3</span><h3>Síntomas detectados</h3></header>
          {detected.length === 0 && indicators.length === 0 && <p className="muted">{undetermined
            ? 'No se pudo comprobar con seguridad si hay síntomas: los modelos no reconocen bien estas fotos.'
            : 'No se detectaron manchas, amarilleo ni otras anomalías en las fotos.'}</p>}
          {detected.length > 0 && (
            <ul className="symptoms">
              {detected.map((s, i) => (<li key={i}><p>{s.description}</p><p className="muted">{[s.location, s.categoryLabel].filter(Boolean).join(' · ')}</p></li>))}
            </ul>
          )}
          {indicators.length > 0 && (
            <>
              <p className="label">Cambios de color medidos en las fotos</p>
              <ul className="symptoms indicators">
                {indicators.map((s, i) => (<li key={i}><p>{s.description}</p><p className="muted">{s.location}</p></li>))}
              </ul>
            </>
          )}
        </article>

        {/* Tarjeta 4: Diagnóstico probable */}
        <article className="card">
          <header className="card-head"><span className="card-num">4</span><h3>Diagnóstico probable</h3></header>
          {result.causes.length === 0 ? <p className="muted">{undetermined
            ? 'Sin diagnóstico: las fotos no permiten evaluar el estado de salud con suficiente seguridad.'
            : 'No se detectaron enfermedades, plagas ni carencias en las fotos.'}</p> : (
            <ul className="causes">{result.causes.map((c) => <CauseItem key={c.name} cause={c} />)}</ul>
          )}
          <p className="muted small">«Sospechada»: el modelo de hojas reconoce el patrón con alta confianza. «Hipótesis»: los cambios de color coinciden con la ficha. Ninguna se da por confirmada sin un examen presencial o de laboratorio.</p>
        </article>

        {/* Tarjeta 5: Recomendaciones */}
        <article className="card">
          <header className="card-head"><span className="card-num">5</span><h3>Recomendaciones</h3></header>
          <List items={result.recommendations} empty="Sin recomendaciones específicas." />
          {result.requestedPhotos.length > 0 && (<><p className="muted small"><strong>Para mejorar el análisis (opcional):</strong></p><List items={result.requestedPhotos} /></>)}
        </article>

        {/* Tarjeta 6: Fuentes científicas */}
        <article className="card card-span2">
          <header className="card-head"><span className="card-num">6</span><h3>Fuentes científicas</h3></header>
          <SourceList sources={result.sources} />
        </article>
      </div>
      <Notices notices={result.notices} />

      {/* Resumen */}
      <article className="card health-summary">
        <h3>Resumen del análisis</h3>
        <div className="summary-grid">
          <div><span className="label">Evaluación general</span><HealthBadge health={result.health} /></div>
          <div><span className="label">Identificación</span><p>{best ? name(best) : 'No identificada'} · {id.statusLabel.toLowerCase()}</p></div>
          <div className="span2"><span className="label">Síntomas detectados</span>
            <p>{result.symptoms.length ? result.symptoms.map((s) => s.description).join('; ') : 'Ninguno visible en las fotos'}</p></div>
          <div className="span2"><span className="label">Diagnóstico probable</span>
            <p>{result.causes.length ? result.causes.map((c) => `${c.name} (${c.status === 'SOSPECHADA' ? 'sospechada' : 'hipótesis'})`).join('; ') : 'Sin problemas detectados'}</p></div>
          <div className="span2 main-rec"><span className="label">Recomendación principal</span><p>{result.mainRecommendation}</p></div>
        </div>
      </article>
    </>
  );
}
