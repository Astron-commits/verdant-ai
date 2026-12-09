import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { Observation, ObservationCatalog, SpeciesOption } from '../types';

interface Props {
  value: Observation;
  disabled: boolean;
  onChange: (o: Observation) => void;
}

function Chip({ on, label, onClick, disabled }: { on: boolean; label: string; onClick: () => void; disabled: boolean }) {
  return (
    <button type="button" className={`chip ${on ? 'on' : ''}`} aria-pressed={on} disabled={disabled} onClick={onClick}>
      {label}
    </button>
  );
}

const toggle = (list: string[], code: string) => (list.includes(code) ? list.filter((c) => c !== code) : [...list, code]);

/**
 * Observación guiada: la especie (si se conoce), rasgos de la planta y síntomas.
 * Se compara con las fichas de la base botánica; las fotos por sí solas no identifican la especie.
 */
export function ObservationForm({ value, disabled, onChange }: Props) {
  const [catalog, setCatalog] = useState<ObservationCatalog | null>(null);
  const [species, setSpecies] = useState<SpeciesOption[]>([]);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    Promise.all([api.observationCatalog(), api.speciesIndex()])
      .then(([c, s]) => { setCatalog(c); setSpecies(s); })
      .catch(() => setFailed(true));
  }, []);

  if (failed) {
    return <p className="config-warning">No se pudo cargar el formulario de observación. Recarga la página para intentarlo de nuevo.</p>;
  }
  if (!catalog) return <p className="muted">Cargando la observación guiada…</p>;

  const set = (patch: Partial<Observation>) => onChange({ ...value, ...patch });
  const traitCount = Object.keys(value.traits).length;
  const symptomCount = value.symptoms.length;

  return (
    <div className="observation">
      <div className="observation-intro">
        <h3>Cuéntanos lo que ves</h3>
        <p className="muted">
          VERDANT compara tus respuestas con las fichas de su base botánica. Cuantos más datos aportes, más fiable será
          el resultado. Todo es opcional; responde solo lo que puedas ver con seguridad.
        </p>
      </div>

      <details className="obs-step" open>
        <summary><span className="obs-num">A</span> ¿Sabes qué planta es?
          <span className="obs-count">{value.declaredSpeciesId ? 'Indicada' : 'Opcional'}</span></summary>
        <label className="obs-label" htmlFor="species-select">Especie</label>
        <select id="species-select" className="obs-select" disabled={disabled}
          value={value.declaredSpeciesId ?? ''}
          onChange={(e) => set({ declaredSpeciesId: e.target.value ? Number(e.target.value) : null })}>
          <option value="">No lo sé / no está en la lista</option>
          {species.map((s) => <option key={s.id} value={s.id}>{s.commonName} ({s.scientificName})</option>)}
        </select>
        <p className="muted small">Si la indicas, VERDANT comprobará que los rasgos que describas coinciden con su ficha.</p>
      </details>

      <details className="obs-step" open>
        <summary><span className="obs-num">B</span> Describe la planta
          <span className="obs-count">{traitCount ? `${traitCount} rasgos` : 'Sin rasgos'}</span></summary>
        <div className="traits">
          {catalog.traits.map((t) => (
            <div key={t.code} className="trait">
              <p className="obs-label">{t.label}{t.help && <span className="muted small"> · {t.help}</span>}</p>
              <div className="chips">
                {t.options.map((o) => (
                  <Chip key={o.code} label={o.label} disabled={disabled} on={value.traits[t.code] === o.code}
                    onClick={() => {
                      const traits = { ...value.traits };
                      if (traits[t.code] === o.code) delete traits[t.code]; else traits[t.code] = o.code;
                      set({ traits });
                    }} />
                ))}
              </div>
            </div>
          ))}
        </div>
      </details>

      <details className="obs-step" open>
        <summary><span className="obs-num">C</span> ¿Qué síntomas ves?
          <span className="obs-count">{value.noSymptoms ? 'Sin síntomas' : symptomCount ? `${symptomCount} síntomas` : 'Sin indicar'}</span></summary>
        <div className="chips">
          <Chip label="No veo síntomas: la planta parece sana" disabled={disabled} on={value.noSymptoms}
            onClick={() => set({ noSymptoms: !value.noSymptoms, symptoms: [], locations: [], extent: null })} />
        </div>
        {!value.noSymptoms && (
          <>
            {catalog.symptomGroups.map((g) => (
              <div key={g.group} className="trait">
                <p className="obs-label">{g.group}</p>
                <div className="chips">
                  {g.items.map((it) => (
                    <Chip key={it.code} label={it.label} disabled={disabled} on={value.symptoms.includes(it.code)}
                      onClick={() => set({ symptoms: toggle(value.symptoms, it.code), noSymptoms: false })} />
                  ))}
                </div>
              </div>
            ))}
            {symptomCount > 0 && (
              <>
                <div className="trait">
                  <p className="obs-label">¿Dónde aparecen?</p>
                  <div className="chips">
                    {catalog.locations.map((l) => (
                      <Chip key={l.code} label={l.label} disabled={disabled} on={value.locations.includes(l.code)}
                        onClick={() => set({ locations: toggle(value.locations, l.code) })} />
                    ))}
                  </div>
                </div>
                <div className="trait">
                  <p className="obs-label">¿Cuánto de la planta está afectado?</p>
                  <div className="chips">
                    {catalog.extent.map((x) => (
                      <Chip key={x.code} label={x.label} disabled={disabled} on={value.extent === x.code}
                        onClick={() => set({ extent: value.extent === x.code ? null : x.code })} />
                    ))}
                  </div>
                </div>
              </>
            )}
          </>
        )}
        <div className="trait">
          <p className="obs-label">Condiciones recientes</p>
          <div className="chips">
            {catalog.context.map((c) => (
              <Chip key={c.code} label={c.label} disabled={disabled} on={value.context.includes(c.code)}
                onClick={() => set({ context: toggle(value.context, c.code) })} />
            ))}
          </div>
        </div>
      </details>
    </div>
  );
}
