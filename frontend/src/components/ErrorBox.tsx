import type { ApiErrorBody } from '../types';

export function ErrorBox({ error, onRetry }: { error: ApiErrorBody; onRetry?: () => void }) {
  return (
    <div className="error-box" role="alert">
      <strong>{error.provider ? `${error.provider}: ` : ''}{error.message}</strong>
      {error.details && error.details.length > 0 && (
        <ul>{error.details.map((d) => <li key={d}>{d}</li>)}</ul>
      )}
      {error.retryable && onRetry && (
        <button className="btn btn-secondary btn-sm" onClick={onRetry}>Reintentar</button>
      )}
    </div>
  );
}
