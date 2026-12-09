import type { AnalysisResult } from '../types';
import { CauseItem, ConfidenceBar, HealthBadge, List, Notices, SourceList } from './shared';

interface Props {
  result: AnalysisResult;
  onAddPhotos: () => void;
}

export function Results({ result, onAddPhotos }: Props) {
  if (result.status !== 'COMPLETED' || !result.identification) {
    return (
      <div className="card needs-more">
        <h3>{result.status === 'NOT_A_PLANT' ? 'No se detectó una planta' : 'Necesitamos otra fotografía'}</h3>
        <p>{result.message}</p>
        {result.requestedPhotos.length > 0 && (<><p><strong>Fotografías que ayudarían:</strong></p><List items={result.requestedPhotos} /></>)}
        <Notices notices={result.notices} />
        <button className="btn btn-primary" onClick={onAddPhotos}>Añadir fotografías</button>
      </div>
    );
  }
  const id = result.identification;
  const best = id.candidates[0];
  const d = id.details;

  return (
    <>
      <Notices notices={result.notices} />
      <p className={`result-headline ${id.ambiguous ? 'ambiguous' : ''}`}>{result.message}</p>

      <div className="cards">
        {/* Tarjeta 1: Identificación */}
        <article className="card card-wide">
          <header className="card-head"><span className="card-num">1</span><h3>Identificación</h3></header>
          {id.ambiguous && <p className="muted">La identificación no es definitiva: compara los candidatos.</p>}
          <ol className="candidates">
            {id.candidates.map((c, i) => (
              <li key={c.scientificName} className={i === 0 ? 'top' : ''}>
                <div>
                  <p className="common-name">{c.commonName}</p>
                  <p className="sci-name"><em>{c.scientificName}</em></p>
                  <p className="muted">Familia {c.family} · Género <em>{c.genus}</em>{c.inKnowledgeBase ? ' · En la base VERDANT' : ''}</p>
                  {c.keyFeatures.length > 0 && <p className="features">{c.keyFeatures.join(' · ')}</p>}
                </div>
                <ConfidenceBar value={c.confidence} />
              </li>
            ))}
          </ol>
          {id.distinguishingFeatures && (
            <p className="distinguish"><strong>Cómo distinguirlas:</strong> {id.distinguishingFeatures}</p>
          )}
          <dl className="details">
            {d?.observedLeaves && (<><dt>Hojas (observado)</dt><dd>{d.observedLeaves}</dd></>)}
            {d?.observedFlowersFruits && (<><dt>Flores o frutos (observado)</dt><dd>{d.observedFlowersFruits}</dd></>)}
            {d?.description && (<><dt>Características principales</dt><dd>{d.description}</dd></>)}
            {d?.leaves && (<><dt>Hojas de la especie</dt><dd>{d.leaves}</dd></>)}
            {d?.flowersFruits && (<><dt>Flores y frutos</dt><dd>{d.flowersFruits}</dd></>)}
            {d?.distribution && (<><dt>Distribución conocida</dt><dd>{d.distribution}</dd></>)}
            {d?.growingConditions && (<><dt>Condiciones de crecimiento</dt><dd>{d.growingConditions}</dd></>)}
          </dl>
          {!best.inKnowledgeBase && (
            <p className="muted">Esta especie aún no tiene ficha en la base VERDANT; los datos de la especie se completarán en el informe completo.</p>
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
          {result.health.confidence != null && <ConfidenceBar value={result.health.confidence} label="Confianza de la evaluación" />}
        </article>

        {/* Tarjeta 3: Síntomas */}
        <article className="card">
          <header className="card-head"><span className="card-num">3</span><h3>Síntomas detectados</h3></header>
          {result.symptoms.length === 0 ? <p className="muted">No se observaron síntomas visibles en las fotografías.</p> : (
            <ul className="symptoms">
              {result.symptoms.map((s, i) => (
                <li key={i}>
                  <p>{s.description}</p>
                  <p className="muted">{[s.location, s.severity && `severidad ${s.severity}`, s.categoryLabel].filter(Boolean).join(' · ')}</p>
                </li>
              ))}
            </ul>
          )}
        </article>

        {/* Tarjeta 4: Posibles causas */}
        <article className="card">
          <header className="card-head"><span className="card-num">4</span><h3>Posibles causas</h3></header>
          {result.causes.length === 0 ? <p className="muted">No hay coincidencias suficientes para proponer causas.</p> : (
            <ul className="causes">{result.causes.map((c) => <CauseItem key={c.name} cause={c} />)}</ul>
          )}
          <p className="muted small">Son hipótesis: la confirmación requiere un examen presencial o de laboratorio.</p>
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
          <div><span className="label">Nivel de confianza</span><ConfidenceBar value={result.health.confidence ?? best.confidence} /></div>
          <div className="span2"><span className="label">Síntomas observados</span>
            <p>{result.symptoms.length ? result.symptoms.map((s) => s.description).join('; ') : 'Ninguno visible'}</p></div>
          <div className="span2"><span className="label">Posibles causas</span>
            <p>{result.causes.length ? result.causes.map((c) => `${c.name} (${c.status === 'PROBABLE' ? 'probable' : 'hipótesis'})`).join('; ') : 'Sin causas identificadas'}</p></div>
          <div className="span2 main-rec"><span className="label">Recomendación principal</span><p>{result.mainRecommendation}</p></div>
        </div>
      </article>
    </>
  );
}
