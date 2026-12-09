import { LogoMark } from './Logo';

export function Footer() {
  return (
    <footer className="footer">
      <div className="container footer-inner">
        <span className="footer-brand"><LogoMark size={28} /> VERDANT AI</span>
        <span className="muted small">Los resultados son orientativos y no sustituyen el diagnóstico de un profesional en sanidad vegetal.</span>
      </div>
    </footer>
  );
}
