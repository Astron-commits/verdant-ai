/** Logotipo original de VERDANT AI: una hoja, una lupa y nodos de inteligencia artificial. */
export function LogoMark({ size = 40 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 64 64" role="img" aria-label="Logotipo de VERDANT AI">
      <path d="M10 54C10 28 26 10 54 10C54 38 38 54 10 54Z" fill="#5F8D4E" />
      <path d="M12 52L29.5 34.5" stroke="#234D36" strokeWidth="4" strokeLinecap="round" />
      <circle cx="36" cy="28" r="9" fill="#FFFDF8" stroke="#234D36" strokeWidth="3.5" />
      <path d="M32.5 26L39.5 25L36 32Z" fill="none" stroke="#234D36" strokeWidth="1.2" strokeLinejoin="round" />
      <circle cx="32.5" cy="26" r="1.9" fill="#5F8D4E" />
      <circle cx="39.5" cy="25" r="1.9" fill="#5F8D4E" />
      <circle cx="36" cy="32" r="1.9" fill="#5F8D4E" />
    </svg>
  );
}

export function Logo() {
  return (
    <span className="logo">
      <LogoMark />
      <span className="logo-text">
        VERDANT <strong>AI</strong>
      </span>
    </span>
  );
}
