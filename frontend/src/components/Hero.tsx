import jpg480 from '../assets/portada-480.jpg';
import jpg900 from '../assets/portada-900.jpg';
import webp480 from '../assets/portada-480.webp';
import webp900 from '../assets/portada-900.webp';

export function Hero({ onAnalyze }: { onAnalyze: () => void }) {
  return (
    <section id="inicio" className="hero">
      <div className="container hero-grid">
        <div className="hero-copy">
          <p className="eyebrow">Botánica · Análisis visual automático · Conocimiento abierto</p>
          <h1>Descubre la vida que hay en cada planta.</h1>
          <p className="lead">
            Identifica especies, comprende sus síntomas y descubre cómo cuidar mejor la naturaleza con ayuda de una base
            de conocimiento botánico abierta y verificable.
          </p>
          <div className="hero-actions">
            <button className="btn btn-primary btn-lg" onClick={onAnalyze}>Analizar una planta</button>
            <span className="hero-note">Hasta 3 fotografías · Análisis automático · Informe en PDF</span>
          </div>
        </div>
        <div className="hero-visual">
          <picture>
            <source type="image/webp" srcSet={`${webp480} 480w, ${webp900} 900w`} sizes="(max-width: 960px) 92vw, 45vw" />
            <img className="hero-photo" src={jpg900} srcSet={`${jpg480} 480w, ${jpg900} 900w`}
              sizes="(max-width: 960px) 92vw, 45vw" width={900} height={1200} fetchPriority="high"
              alt="Una estudiante fotografía una rosa con su tableta para identificarla y revisar su salud" />
          </picture>
        </div>
      </div>
    </section>
  );
}
