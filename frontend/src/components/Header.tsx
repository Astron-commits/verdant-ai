import { useState } from 'react';
import { Logo } from './Logo';

export type View = 'home' | 'base';

interface Props {
  view: View;
  onNavigate: (view: View, anchor?: string) => void;
}

const LINKS: { label: string; view: View; anchor?: string }[] = [
  { label: 'Inicio', view: 'home', anchor: 'inicio' },
  { label: 'Identificar planta', view: 'home', anchor: 'observa' },
  { label: 'Base botánica', view: 'base' },
  { label: 'Acerca del proyecto', view: 'home', anchor: 'acerca' },
];

export function Header({ view, onNavigate }: Props) {
  const [open, setOpen] = useState(false);
  return (
    <header className="topbar">
      <div className="container topbar-inner">
        <a href="#inicio" className="brand" onClick={(e) => { e.preventDefault(); onNavigate('home', 'inicio'); }}>
          <Logo />
        </a>
        <button className="menu-toggle" aria-expanded={open} aria-label="Abrir menú" onClick={() => setOpen(!open)}>
          <span /><span /><span />
        </button>
        <nav className={open ? 'nav open' : 'nav'} aria-label="Navegación principal">
          {LINKS.map((l) => (
            <a
              key={l.label}
              href={l.view === 'base' ? '#base' : `#${l.anchor}`}
              className={(l.view === 'base' && view === 'base') || (l.anchor === 'inicio' && view === 'home') ? 'active' : ''}
              onClick={(e) => { e.preventDefault(); setOpen(false); onNavigate(l.view, l.anchor); }}
            >
              {l.label}
            </a>
          ))}
        </nav>
      </div>
    </header>
  );
}
