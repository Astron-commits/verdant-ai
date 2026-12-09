import type { Cause, Health, SourceRef } from '../types';
import { percent } from '../lib/validation';

export function HealthBadge({ health }: { health: Health }) {
  return <span className={`health-badge h-${health.status.toLowerCase()}`}>{health.label}</span>;
}

export function ConfidenceBar({ value, label }: { value: number | null; label?: string }) {
  const v = Math.max(0, Math.min(1, value ?? 0));
  return (
    <div className="confidence" aria-label={`${label ?? 'Confianza'}: ${percent(value)}`}>
      <div className="confidence-track"><span style={{ width: `${v * 100}%` }} /></div>
      <span className="confidence-value">{percent(value)}</span>
    </div>
  );
}

export function CauseItem({ cause }: { cause: Cause }) {
  return (
    <li className="cause">
      <div className="cause-head">
        <strong>{cause.name}</strong>
        <span className={`tag ${cause.status === 'SOSPECHADA' ? 'tag-probable' : 'tag-hypothesis'}`}>
          {cause.status === 'SOSPECHADA' ? 'Sospechada' : 'Hipótesis'}
        </span>
        <span className={`tag tag-${cause.likelihood.toLowerCase()}`}>Probabilidad {cause.likelihood.toLowerCase()}</span>
      </div>
      <p className="muted">{cause.typeLabel}{cause.causalAgent ? ` · ${cause.causalAgent}` : ''}</p>
      {cause.evidence && <p>{cause.evidence}</p>}
      {cause.toConfirm && <p className="muted small">{cause.toConfirm}</p>}
    </li>
  );
}

const KIND_LABEL: Record<string, string> = {
  API: 'Consultada en tiempo real',
  BASE_LOCAL: 'Referencia de la base VERDANT',
  VERIFICAR: 'Enlace para verificar',
  MODELO: 'Modelo de reconocimiento visual',
};

export function SourceList({ sources }: { sources: SourceRef[] }) {
  if (!sources.length) return <p className="muted">No hay fuentes asociadas a este resultado.</p>;
  return (
    <ul className="sources">
      {sources.map((s, i) => (
        <li key={i}>
          {s.url ? <a href={s.url} target="_blank" rel="noopener noreferrer">{s.name}</a> : <span>{s.name}</span>}
          <span className={`source-kind k-${s.kind.toLowerCase()}`}>{KIND_LABEL[s.kind] ?? s.kind}</span>
          {s.note && <small className="muted">{s.note}</small>}
        </li>
      ))}
    </ul>
  );
}

export function Notices({ notices }: { notices: string[] }) {
  if (!notices.length) return null;
  return (
    <div className="notices">
      {notices.map((n) => (
        <p key={n} className="notice">{n}</p>
      ))}
    </div>
  );
}

const ID_CLASS: Record<string, string> = {
  CONFIRMADA: 'id-confirmed', PROBABLE: 'id-probable', INCIERTA: 'id-uncertain', INSUFICIENTE: 'id-insufficient',
};

export function IdentificationBadge({ status, label }: { status: string; label: string }) {
  return <span className={`id-badge ${ID_CLASS[status] ?? ''}`}>{label}</span>;
}

export function List({ items, empty }: { items: string[]; empty?: string }) {
  if (!items || items.length === 0) return <p className="muted">{empty ?? 'Sin elementos.'}</p>;
  return <ul className="bullets">{items.map((x, i) => <li key={i}>{x}</li>)}</ul>;
}
