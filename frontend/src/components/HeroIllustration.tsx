/**
 * Ilustración vectorial original: una persona fotografía con su teléfono una planta
 * en maceta para descubrir qué especie es y si presenta algún problema de salud.
 */
export function HeroIllustration() {
  return (
    <svg className="hero-art" viewBox="0 0 560 480" role="img"
      aria-label="Ilustración: una persona fotografía una planta con su teléfono móvil para identificarla y revisar su salud">
      <defs>
        <linearGradient id="sky" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#EEF4E9" />
          <stop offset="1" stopColor="#DCE8D5" />
        </linearGradient>
        <linearGradient id="screen" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#DCE8D5" />
          <stop offset="1" stopColor="#B9D0AC" />
        </linearGradient>
        <clipPath id="screenClip"><rect x="232" y="146" width="88" height="150" rx="10" /></clipPath>
      </defs>

      {/* Fondo */}
      <path d="M60 250C40 140 140 40 280 40C430 40 530 130 520 260C510 390 410 450 280 450C140 450 80 360 60 250Z" fill="url(#sky)" />
      <circle cx="455" cy="105" r="34" fill="#F5F1E8" />
      <path d="M90 410C150 392 420 392 500 410" stroke="#C9B89A" strokeWidth="3" strokeLinecap="round" fill="none" />

      {/* Planta en maceta */}
      <g>
        <path d="M402 300C398 250 402 205 420 160" stroke="#3E6B3A" strokeWidth="6" strokeLinecap="round" fill="none" />
        <path d="M410 300C430 260 452 236 478 220" stroke="#3E6B3A" strokeWidth="5" strokeLinecap="round" fill="none" />
        <path d="M404 300C380 268 356 252 334 246" stroke="#3E6B3A" strokeWidth="5" strokeLinecap="round" fill="none" />
        <path d="M420 160C392 150 382 118 398 92C426 104 436 136 420 160Z" fill="#5F8D4E" />
        <path d="M420 160C410 130 404 112 398 92" stroke="#234D36" strokeWidth="2" fill="none" />
        <path d="M478 220C486 190 512 176 536 182C528 210 504 226 478 220Z" fill="#6E9C5B" />
        <path d="M478 220C500 204 518 192 536 182" stroke="#234D36" strokeWidth="2" fill="none" />
        <path d="M334 246C318 222 292 216 270 226C284 250 310 258 334 246Z" fill="#5F8D4E" />
        <path d="M334 246C312 236 292 230 270 226" stroke="#234D36" strokeWidth="2" fill="none" />
        <path d="M412 210C384 200 372 172 384 150C410 158 424 184 412 210Z" fill="#7BA866" />
        <path d="M424 196C450 176 482 178 498 194C476 214 446 214 424 196Z" fill="#5F8D4E" />
        {/* Hoja con síntomas (manchas) */}
        <path d="M406 262C378 248 348 254 336 274C362 290 392 286 406 262Z" fill="#8FB270" />
        <circle cx="366" cy="268" r="5" fill="#8B6F47" />
        <circle cx="366" cy="268" r="8" fill="none" stroke="#D9B65A" strokeWidth="2" />
        <circle cx="386" cy="264" r="3.5" fill="#8B6F47" />
        <circle cx="352" cy="275" r="3" fill="#8B6F47" />
        <path d="M368 298H448L436 392C435 400 428 406 420 406H396C388 406 381 400 380 392Z" fill="#8B6F47" />
        <rect x="360" y="290" width="96" height="18" rx="6" fill="#A0835A" />
      </g>

      {/* Persona */}
      <g>
        <path d="M120 450C118 380 128 320 160 296C186 278 226 280 246 300C266 322 272 390 270 450Z" fill="#234D36" />
        <path d="M168 300L196 336L222 298" fill="none" stroke="#F5F1E8" strokeWidth="5" strokeLinejoin="round" />
        {/* Cuello y cabeza */}
        <rect x="183" y="250" width="26" height="40" rx="12" fill="#C68E6B" />
        <circle cx="196" cy="224" r="38" fill="#C68E6B" />
        <path d="M158 222C154 186 182 168 206 172C232 176 244 196 236 214C224 202 206 198 186 204C172 208 164 216 158 222Z" fill="#3B2A20" />
        <path d="M158 222C156 240 160 254 168 262C166 246 168 232 172 222Z" fill="#3B2A20" />
        <circle cx="214" cy="226" r="3.2" fill="#3B2A20" />
        <path d="M206 244C212 248 220 248 226 243" stroke="#8A5A43" strokeWidth="2.5" strokeLinecap="round" fill="none" />
      </g>

      {/* Teléfono */}
      <g transform="translate(28 4)">
        <rect x="224" y="136" width="104" height="170" rx="16" fill="#1F2A24" />
        <rect x="232" y="146" width="88" height="150" rx="10" fill="url(#screen)" />
        <g clipPath="url(#screenClip)">
          <path d="M300 250C278 238 252 246 242 266C264 280 290 274 300 250Z" fill="#8FB270" />
          <circle cx="270" cy="258" r="4" fill="#8B6F47" />
          <circle cx="284" cy="254" r="3" fill="#8B6F47" />
          <path d="M276 210C262 200 262 178 276 166C290 178 290 200 276 210Z" fill="#5F8D4E" />
          <rect x="232" y="226" width="88" height="2" fill="#FFFDF8" opacity="0.85" className="scanline" />
        </g>
        {/* Marco de enfoque */}
        <g stroke="#FFFDF8" strokeWidth="3" fill="none" strokeLinecap="round">
          <path d="M244 172V162H254" /><path d="M298 162H308V172" />
          <path d="M244 276V286H254" /><path d="M298 286H308V276" />
        </g>
        <circle cx="276" cy="141" r="2" fill="#4A5650" />
      </g>

      {/* Brazo y mano sosteniendo el teléfono */}
      <path d="M226 334C246 326 262 314 270 300" stroke="#234D36" strokeWidth="24" strokeLinecap="round" fill="none" />
      <path d="M262 286c6-6 18-6 22 2l2 14c0 8-8 12-16 10l-10-4c-6-4-6-14 2-22Z" fill="#C68E6B" />
      <rect x="276" y="270" width="10" height="20" rx="5" fill="#C68E6B" />

      {/* Tarjeta de análisis flotante */}
      <g className="float-card">
        <rect x="58" y="92" width="150" height="74" rx="14" fill="#FFFDF8" stroke="#DCE8D5" strokeWidth="2" />
        <g transform="translate(70 104) scale(0.5)">
          <path d="M10 54C10 28 26 10 54 10C54 38 38 54 10 54Z" fill="#5F8D4E" />
          <circle cx="36" cy="28" r="9" fill="#FFFDF8" stroke="#234D36" strokeWidth="3.5" />
        </g>
        <rect x="108" y="108" width="84" height="8" rx="4" fill="#234D36" opacity="0.85" />
        <rect x="108" y="124" width="62" height="7" rx="3.5" fill="#8B6F47" opacity="0.6" />
        <rect x="72" y="146" width="122" height="7" rx="3.5" fill="#DCE8D5" />
        <rect x="72" y="146" width="80" height="7" rx="3.5" fill="#5F8D4E" />
      </g>
      {/* Puntos de conexión (conocimiento) */}
      <g fill="#5F8D4E">
        <circle cx="330" cy="120" r="4" /><circle cx="356" cy="96" r="3" /><circle cx="342" cy="78" r="2.5" />
      </g>
      <path d="M330 120L356 96L342 78" stroke="#5F8D4E" strokeWidth="1.5" fill="none" />
    </svg>
  );
}
