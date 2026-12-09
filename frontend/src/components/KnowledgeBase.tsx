import { useEffect, useState } from 'react';
import { api } from '../api/client';
import type { KbProblem, KbSource, KbSpecies, Page } from '../types';

type Tab = 'species' | 'diseases' | 'pests' | 'sources';
const TABS: { id: Tab; label: string }[] = [
  { id: 'species', label: 'Especies' },
  { id: 'diseases', label: 'Enfermedades y condiciones' },
  { id: 'pests', label: 'Plagas' },
  { id: 'sources', label: 'Fuentes' },
];
const TYPE_LABEL: Record<string, string> = {
  HONGO: 'Hongo / oomiceto', BACTERIA: 'Bacteria', VIRUS: 'Virus', PLAGA: 'Plaga',
  DEFICIENCIA_NUTRICIONAL: 'Deficiencia nutricional', ESTRES_AMBIENTAL: 'Estrés ambiental', RIEGO: 'Riego', DANO_FISICO: 'Daño físico',
};

function SourceLinks({ sources }: { sources: { code: string; name: string; link: string }[] }) {
  return (
    <p className="kb-sources">
      {sources.map((s) => <a key={s.code} href={s.link} target="_blank" rel="noopener noreferrer" title={s.name}>{s.code}</a>)}
    </p>
  );
}

export function KnowledgeBase() {
  const [tab, setTab] = useState<Tab>('species');
  const [q, setQ] = useState('');
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page<KbSpecies | KbProblem> | null>(null);
  const [sources, setSources] = useState<KbSource[]>([]);
  const [stats, setStats] = useState<Record<string, number> | null>(null);
  const [open, setOpen] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => { api.stats().then(setStats).catch(() => setStats(null)); }, []);
  useEffect(() => { const t = setTimeout(() => { setQuery(q); setPage(0); }, 300); return () => clearTimeout(t); }, [q]);
  useEffect(() => {
    setError(null); setOpen(null);
    const load = tab === 'species' ? api.species(query, page) : tab === 'diseases' ? api.diseases(query, page)
      : tab === 'pests' ? api.pests(query, page) : null;
    if (load) load.then((d) => setData(d as Page<KbSpecies | KbProblem>)).catch(() => setError('No se pudo cargar la base botánica.'));
    else api.sources().then(setSources).catch(() => setError('No se pudieron cargar las fuentes.'));
  }, [tab, query, page]);

  return (
    <section className="section kb">
      <div className="container">
        <div className="section-head">
          <h2>Base botánica</h2>
          <p>Conocimiento local de VERDANT AI: especies, enfermedades, plagas y las fuentes en las que se apoya. Crece con cada actualización.</p>
          {stats && (
            <p className="kb-stats">
              <span><strong>{stats.species}</strong> especies</span><span><strong>{stats.diseases}</strong> enfermedades y condiciones</span>
              <span><strong>{stats.pests}</strong> plagas</span><span><strong>{stats.sources}</strong> fuentes</span>
            </p>
          )}
        </div>
        <div className="kb-toolbar">
          <div className="tabs" role="tablist">
            {TABS.map((t) => (
              <button key={t.id} role="tab" aria-selected={tab === t.id} className={tab === t.id ? 'tab active' : 'tab'}
                onClick={() => { setTab(t.id); setPage(0); setData(null); }}>{t.label}</button>
            ))}
          </div>
          {tab !== 'sources' && (
            <input className="search" type="search" placeholder="Buscar por nombre, familia o síntoma…" value={q}
              onChange={(e) => setQ(e.target.value)} aria-label="Buscar en la base botánica" maxLength={80} />
          )}
        </div>
        {error && <p className="error-box">{error}</p>}

        {tab === 'sources' ? (
          <div className="kb-grid">
            {sources.map((s) => (
              <article key={s.code} className="card kb-card">
                <h3><a href={s.url} target="_blank" rel="noopener noreferrer">{s.name}</a></h3>
                <p className="muted">{s.specialty}</p>
                <p className="small">Confiabilidad: {'●'.repeat(s.reliability)}{'○'.repeat(5 - s.reliability)} · {s.apiConnector ? 'Conector de API activo' : 'Referencia registrada'} · Revisión: {s.lastReviewed}</p>
              </article>
            ))}
          </div>
        ) : (
          <>
            <div className="kb-grid">
              {data?.items.map((item) => {
                const isSpecies = tab === 'species';
                const sp = item as KbSpecies;
                const pr = item as KbProblem;
                const expanded = open === item.id;
                return (
                  <article key={item.id} className="card kb-card">
                    {isSpecies ? (
                      <>
                        <h3>{sp.commonName}</h3>
                        <p className="sci-name"><em>{sp.scientificName}</em></p>
                        <p className="muted small">{sp.family} · {sp.taxonomyVerified ? 'Taxonomía verificada con GBIF' : 'Taxonomía pendiente de verificación automática'}</p>
                        <p>{sp.description}</p>
                        {expanded && (
                          <dl className="details">
                            <dt>Hojas</dt><dd>{sp.leaves}</dd><dt>Flores y frutos</dt><dd>{sp.flowersFruits}</dd>
                            <dt>Distribución</dt><dd>{sp.distribution}</dd><dt>Cultivo</dt><dd>{sp.growingConditions}</dd>
                          </dl>
                        )}
                        <SourceLinks sources={sp.sources} />
                      </>
                    ) : (
                      <>
                        <h3>{pr.name}</h3>
                        <p className="muted small">{TYPE_LABEL[pr.type] ?? pr.type}{pr.causalAgent ? ` · ${pr.causalAgent}` : ''}</p>
                        <p>{pr.symptoms}</p>
                        {expanded && (
                          <dl className="details">
                            {pr.hostsNote && (<><dt>Hospedantes</dt><dd>{pr.hostsNote}</dd></>)}
                            {pr.favorableConditions && (<><dt>Condiciones favorables</dt><dd>{pr.favorableConditions}</dd></>)}
                            {pr.prevention && (<><dt>Prevención</dt><dd>{pr.prevention}</dd></>)}
                            {pr.treatment && (<><dt>{pr.kind === 'PLAGA' ? 'Métodos de control' : 'Tratamiento recomendado'}</dt><dd>{pr.treatment}</dd></>)}
                          </dl>
                        )}
                        <SourceLinks sources={pr.sources} />
                      </>
                    )}
                    <button className="btn btn-ghost btn-sm" onClick={() => setOpen(expanded ? null : item.id)}>
                      {expanded ? 'Ver menos' : 'Ver ficha completa'}
                    </button>
                  </article>
                );
              })}
            </div>
            {data && data.items.length === 0 && <p className="muted">No se encontraron resultados para «{query}».</p>}
            {data && data.totalPages > 1 && (
              <div className="pager">
                <button className="btn btn-ghost btn-sm" disabled={page === 0} onClick={() => setPage(page - 1)}>← Anterior</button>
                <span>Página {page + 1} de {data.totalPages}</span>
                <button className="btn btn-ghost btn-sm" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Siguiente →</button>
              </div>
            )}
          </>
        )}
      </div>
    </section>
  );
}
