import { useRef, useState } from 'react';

export interface SlotImage {
  file: File;
  previewUrl: string;
}

interface Props {
  index: number;
  title: string;
  hint: string;
  icon: React.ReactNode;
  image: SlotImage | null;
  error: string | null;
  disabled: boolean;
  onSelect: (file: File) => void;
  onRemove: () => void;
}

export function UploadSlot({ index, title, hint, icon, image, error, disabled, onSelect, onRemove }: Props) {
  const input = useRef<HTMLInputElement>(null);
  const [dragging, setDragging] = useState(false);

  const open = () => !disabled && input.current?.click();

  return (
    <div className={`slot ${image ? 'has-image' : ''} ${dragging ? 'dragging' : ''} ${error ? 'has-error' : ''}`}>
      <div className="slot-head">
        <span className="slot-number">{index}</span>
        <div>
          <h3>{title}</h3>
          <p>{hint}</p>
        </div>
      </div>

      <div
        className="dropzone"
        role="button"
        tabIndex={0}
        aria-label={`Seleccionar o arrastrar la fotografía ${index}: ${title}`}
        onClick={() => !image && open()}
        onKeyDown={(e) => { if ((e.key === 'Enter' || e.key === ' ') && !image) { e.preventDefault(); open(); } }}
        onDragOver={(e) => { e.preventDefault(); if (!disabled) setDragging(true); }}
        onDragLeave={() => setDragging(false)}
        onDrop={(e) => {
          e.preventDefault();
          setDragging(false);
          if (disabled) return;
          const f = e.dataTransfer.files?.[0];
          if (f) onSelect(f);
        }}
      >
        {image ? (
          <img src={image.previewUrl} alt={`Vista previa: ${title}`} />
        ) : (
          <div className="dropzone-empty">
            <span className="slot-icon">{icon}</span>
            <span><strong>Arrastra una imagen</strong> o haz clic para elegir</span>
            <small>JPG, JPEG, PNG o WEBP</small>
          </div>
        )}
      </div>

      {image && (
        <div className="slot-actions">
          <span className="file-name" title={image.file.name}>{image.file.name}</span>
          <button type="button" className="btn btn-ghost btn-sm" onClick={open} disabled={disabled}>Sustituir</button>
          <button type="button" className="btn btn-ghost btn-sm danger" onClick={onRemove} disabled={disabled}>Eliminar</button>
        </div>
      )}
      {error && <p className="slot-error" role="alert">{error}</p>}

      <input
        ref={input}
        type="file"
        accept=".jpg,.jpeg,.png,.webp,image/jpeg,image/png,image/webp"
        hidden
        onChange={(e) => {
          const f = e.target.files?.[0];
          if (f) onSelect(f);
          e.target.value = '';
        }}
      />
    </div>
  );
}
