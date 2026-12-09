import { useEffect, useState } from 'react';
import { STATIC_MODE } from '../api/client';
import { validateImageFile } from '../lib/validation';
import { compressIfNeeded } from '../lib/imageResize';
import type { ApiErrorBody, PlatformStatus } from '../types';
import { UploadSlot, type SlotImage } from './UploadSlot';
import { LeafZoomIcon, PlantIcon, SymptomIcon } from './icons';
import { ErrorBox } from './ErrorBox';
import { AnalysisProgress } from './AnalysisProgress';

const SLOTS = [
  { title: 'Fotografía general', hint: 'La planta completa, con buena luz natural.', icon: <PlantIcon /> },
  { title: 'Hojas, flores o frutos de cerca', hint: 'Un primer plano nítido de una hoja, una flor o un fruto.', icon: <LeafZoomIcon /> },
  { title: 'Otro ángulo (opcional)', hint: 'La planta desde otro lado, si lo consideras necesario.', icon: <SymptomIcon /> },
];

interface Props {
  status: PlatformStatus | null;
  busy: boolean;
  error: ApiErrorBody | null;
  resetKey: number;
  progress: { step: string; fraction: number | null } | null;
  onSubmit: (files: { file: File; slot: number }[]) => void;
}

export function UploadSection({ status, busy, error, resetKey, progress, onSubmit }: Props) {
  const [images, setImages] = useState<(SlotImage | null)[]>([null, null, null]);
  const [errors, setErrors] = useState<(string | null)[]>([null, null, null]);
  const maxMb = status?.maxFileMb ?? 8;

  useEffect(() => {
    setImages((prev) => {
      prev.forEach((img) => img && URL.revokeObjectURL(img.previewUrl));
      return [null, null, null];
    });
    setErrors([null, null, null]);
  }, [resetKey]);

  const select = async (i: number, file: File) => {
    const problem = validateImageFile(file, maxMb);
    setErrors((e) => e.map((v, k) => (k === i ? problem : v)));
    if (problem) return;
    const prepared = await compressIfNeeded(file);
    setImages((prev) => prev.map((img, k) => {
      if (k !== i) return img;
      if (img) URL.revokeObjectURL(img.previewUrl);
      return { file: prepared, previewUrl: URL.createObjectURL(prepared) };
    }));
  };

  const remove = (i: number) => {
    setImages((prev) => prev.map((img, k) => {
      if (k === i && img) URL.revokeObjectURL(img.previewUrl);
      return k === i ? null : img;
    }));
    setErrors((e) => e.map((v, k) => (k === i ? null : v)));
  };

  const selected = images.map((img, i) => (img ? { file: img.file, slot: i + 1 } : null))
    .filter((x): x is { file: File; slot: number } => x !== null);
  const unavailable = status !== null && !status.analysisAvailable;

  return (
    <section id="observa" className="section upload-section">
      <div className="container">
        <div className="section-head">
          <h2>Observa tu planta</h2>
          <p>Sube hasta tres fotografías y pulsa PLANTEAR. VERDANT reconoce la especie, revisa las hojas en busca de
            enfermedades y mide los cambios de color, y lo contrasta con su base botánica. No tienes que describir nada.</p>
        </div>

        <div className="slots">
          {SLOTS.map((s, i) => (
            <UploadSlot key={i} index={i + 1} title={s.title} hint={s.hint} icon={s.icon} image={images[i]}
              error={errors[i]} disabled={busy} onSelect={(f) => select(i, f)} onRemove={() => remove(i)} />
          ))}
        </div>

        <div className="submit-row">
          {STATIC_MODE ? (
            <p className="privacy-note">
              🔒 Tus fotografías no salen de tu dispositivo: los modelos de reconocimiento se ejecutan dentro de tu navegador.
              La primera vez se descargan unos 53 MB de modelos; después quedan guardados en el navegador.
            </p>
          ) : (
            <p className="privacy-note">
              🔒 Tus fotografías se usan únicamente para este análisis: se procesan en memoria, se eliminan los metadatos
              (como la ubicación GPS) y no se guardan en el servidor. Solo la imagen principal se conserva en memoria
              {status ? ` durante ${status.photoRetentionMinutes} minutos` : ' unos minutos'} para incluirla en tu informe PDF.
            </p>
          )}
          {busy ? (
            <AnalysisProgress progress={progress} />
          ) : (
            <>
              <button className="btn btn-primary btn-xl" disabled={selected.length === 0 || unavailable}
                onClick={() => onSubmit(selected)}>
                PLANTEAR
              </button>
              <p className="submit-hint">
                {selected.length === 0
                  ? 'Añade al menos una fotografía para comenzar. No es obligatorio subir las tres.'
                  : `${selected.length} de 3 fotografías listas. Pulsa PLANTEAR y el análisis empezará automáticamente.`}
              </p>
            </>
          )}
          {unavailable && (
            <p className="config-warning">El análisis no está disponible en este momento. Inténtalo más tarde.</p>
          )}
          {error && !busy && <ErrorBox error={error} onRetry={selected.length ? () => onSubmit(selected) : undefined} />}
        </div>
      </div>
    </section>
  );
}
