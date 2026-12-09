import type { ReactNode } from 'react';

export interface BandPhoto { webp480: string; webp800: string; jpg480: string; jpg800: string; alt: string }

/** Franja con una foto real y un mensaje breve; acompaña cada etapa al ir bajando por la página. */
export function PhotoBand({ photo, eyebrow, title, children, reverse = false, dark = false }: {
  photo: BandPhoto; eyebrow: string; title: string; children: ReactNode; reverse?: boolean; dark?: boolean;
}) {
  const sizes = '(max-width: 960px) 92vw, 40vw';
  return (
    <div className={`photo-band${reverse ? ' reverse' : ''}${dark ? ' dark' : ''}`}>
      <picture>
        <source type="image/webp" srcSet={`${photo.webp480} 480w, ${photo.webp800} 800w`} sizes={sizes} />
        <img className="band-photo" src={photo.jpg800} srcSet={`${photo.jpg480} 480w, ${photo.jpg800} 800w`} sizes={sizes}
          width={800} height={800} loading="lazy" decoding="async" alt={photo.alt} />
      </picture>
      <div className="band-copy">
        <p className="eyebrow">{eyebrow}</p>
        <h3>{title}</h3>
        {children}
      </div>
    </div>
  );
}
