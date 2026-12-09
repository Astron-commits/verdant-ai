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
        <h3>Necesitamos otra fotografía</h3>
        <p>{result.message}</p>
        {result.requestedPhotos.length > 0 && (<><p><strong>Fotografías que ayudarían:</strong></p><List items={result.requestedPhotos} /></>)}
        <Notices notices={result.notices} />
        <button className="btn btn-primary" onClick={onAddPhotos}>Añadir fotografías</button>
      </div>
    );
  }
  const id = result.identification;
  const best = id.candidates.length ? id.candidates[0] : null;
  const d = id.details;
  const reported = result.symptoms.filter((s) => s.origin === 'REPORTADO');
  const indicators = result.symptoms.filter((s) => s.origin === 'INDICIO_IMAGEN');

  return (
    <>
      <Notices notices={result.notices} />
      <p className={`result-headline ${id.ambiguous ? 'ambiguous' : ''}`}>{result.message}</p>

      <div className="cards">
        {/* Tarjeta 1: Identificación */}
        <article className="card card-wide">
          <header className="card-head"><span className="card-num">1</span><h3>Identificación</h3></header>
          <div className="id-status">
            <IdentificationBadge status={id.status} label={id.statusLabel} />
            <p>{id.explanation}</p>
          </div>
          {id.candidates.length > 0 && (
            <ol className="candidates">
              {id.candidates.map((c, i) => (
                <li key={c.scientificName} className={i === 0 ? 'top' : ''}>
                  <div>
                    <p className="common-name">{c.commonName}{c.declared && <span className="muted small"> · indicada por ti</span>}</p>
                    <p className="sci-name"><em>{c.scientificName}</em></p>
                    <p className="muted">Familia {c.family} · Género <em>{c.genus}</em> · Ficha en la base VERDANT</p>
                    {c.keyFeatures.length > 0 && <p className="features">✓ {c.keyFeatures.join(' · ')}</p>}
                    {c.conflicts.length > 0 && <p className="conflicts">✗ {c.conflicts.join(' · ')}</p>}
                  </div>
                  <ConfidenceBar value={c.confidence} label="Compatibilidad con la ficha" />
                </li>
              ))}
            </ol>
          )}
          {id.distinguishingFeatures && (
            <p className="distinguish">{id.distinguishingFeatures}</p>
          )}
          <dl className="details">
            {d?.observedLeaves && (<><dt>Hojas (observado)</dt><dd>{d.observedLeaves}</dd></>)}
            {d?.observedFlowersFruits && (<><dt>Flores o frutos (observado)</dt><dd>{d.observedFlowersFruits}</dd></>)}
            {d?.observedHabit && (<><dt>Porte y otros rasgos (observado)</dt><dd>{d.observedHabit}</dd></>)}
            {d?.description && (<><dt>Características principales</dt><dd>{d.description}</dd></>)}
            {d?.leaves && (<><dt>Hojas de la especie</dt><dd>{d.leaves}</dd></>)}
            {d?.flowersFruits && (<><dt>Flores y frutos</dt><dd>{d.flowersFruits}</dd></>)}
            {d?.distribution && (<><dt>Distribución conocida</dt><dd>{d.distribution}</dd></>)}
            {d?.growingConditions && (<><dt>Condiciones de crecimiento</dt><dd>{d.growingConditions}</dd></>)}
          </dl>
          {d && !d.taxonomyVerified && best && (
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
              <p className="label">Lectura de las fotos</p>
              {result.imageAnalysis.map((f) => (
                <p key={f.slot} className="muted small">
                  Foto {f.slot}: vegetación {Math.round(f.vegetationPct)} %, tonos amarillos {Math.round(f.yellowPct)} %,
                  zonas oscuras {Math.round(f.lesionPct)} %{f.qualityIssues.length ? ` · ${f.qualityIssues.join(' ')}` : ''}
                </p>
              ))}
            </div>
          )}
        </article>

        {/* Tarjeta 3: Síntomas */}
        <article className="card">
          <header className="card-head"><span className="card-num">3</span><h3>Síntomas detectados</h3></header>
          {reported.length === 0 ? <p className="muted">No indicaste síntomas.</p> : (
            <ul className="symptoms">
              {reported.map((s, i) => (
                <li key={i}>
                  <p>{s.description}</p>
                  <p className="muted">{[s.location, s.severity && `severidad ${s.severity}`, s.categoryLabel].filter(Boolean).join(' · ')}</p>
                </li>
              ))}
            </ul>
          )}
          {indicators.length > 0 && (
            <>
              <p className="label">Indicios en las fotos (sin confirmar)</p>
              <ul className="symptoms indicators">
                {indicators.map((s, i) => (<li key={i}><p>{s.description}</p><p className="muted">{s.location}</p></li>))}
              </ul>
            </>
          )}
          {result.suggestedChecks.length > 0 && (
            <p className="muted small"><strong>Comprueba si observas:</strong> {result.suggestedChecks.join(' · ')}</p>
          )}
        </article>

        {/* Tarjeta 4: Posibles causas */}
        <article className="card">
          <header className="card-head"><span className="card-num">4</span><h3>Posibles causas</h3></header>
          {result.causes.length === 0 ? <p className="muted">{reported.length ? 'Los síntomas indicados no coinciden con ningún problema registrado en la base local.' : 'Sin síntomas indicados no se proponen causas.'}</p> : (
            <ul className="causes">{result.causes.map((c) => <CauseItem key={c.name} cause={c} />)}</ul>
          )}
          <p className="muted small">Proceden de las fichas de la base local. «Sospechada» significa que varios síntomas coinciden; la confirmación requiere un examen presencial o de laboratorio.</p>
        </article>

        {/* Tarjeta 5: Recomendaciones */}
        <article className="card">
          <header className="card-head"><span className="card-num">5</span><h3>Recomendaciones</h3></header>
          <List items={result.recommendations} empty="Sin recomendaciones específicas." />
          {result.additionalInfoNeeded.length > 0 && (<><p className="muted small"><strong>Para confirmar:</strong></p><List items={result.additionalInfoNeeded} /></>)}
        </article>

        {/* Tarjeta 6: Fuentes */}
        <article className="card card-span2">
          <header className="card-head"><span className="card-num">6</span><h3>Fuentes</h3></header>
          <SourceList sources={result.sources} />
        </article>
      </div>

      {/* Resumen del estado de salud */}
      <article className="card health-summary">
        <h3>Estado de salud de tu planta</h3>
        <div className="summary-grid">
          <div><span className="label">Evaluación general</span><HealthBadge health={result.health} /></div>
          <div><span className="label">Identificación</span><p>{best ? `${best.commonName} (${best.scientificName})` : 'No identificada'} · {id.statusLabel.toLowerCase()}</p></div>
          <div className="span2"><span className="label">Síntomas observados</span>
            <p>{reported.length ? reported.map((s) => s.description).join('; ') : 'No se indicaron síntomas'}</p></div>
          <div className="span2"><span className="label">Posibles causas</span>
            <p>{result.causes.length ? result.causes.map((c) => `${c.name} (${c.status === 'SOSPECHADA' ? 'sospechada' : 'hipótesis'})`).join('; ') : 'Sin causas identificadas'}</p></div>
          <div className="span2 main-rec"><span className="label">Recomendación principal</span><p>{result.mainRecommendation}</p></div>
        </div>
      </article>
    </>
  );
}
