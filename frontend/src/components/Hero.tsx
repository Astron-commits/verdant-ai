import { HeroIllustration } from './HeroIllustration';

export function Hero({ onAnalyze }: { onAnalyze: () => void }) {
  return (
    <section id="inicio" className="hero">
      <div className="container hero-grid">
        <div className="hero-copy">
          <p className="eyebrow">Botánica · Observación guiada · Conocimiento abierto</p>
          <h1>Descubre la vida que hay en cada planta.</h1>
          <p className="lead">
            Identifica especies, comprende sus síntomas y descubre cómo cuidar mejor la naturaleza con ayuda de una base
            de conocimiento botánico abierta y verificable.
          </p>
          <div className="hero-actions">
            <button className="btn btn-primary btn-lg" onClick={onAnalyze}>Analizar una planta</button>
            <span className="hero-note">Hasta 3 fotografías · Observación guiada · Informe en PDF</span>
          </div>
        </div>
        <div className="hero-visual">
          <HeroIllustration />
        </div>
      </div>
    </section>
  );
}
