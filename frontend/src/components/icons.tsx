const common = { width: 34, height: 34, viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', strokeWidth: 1.6, strokeLinecap: 'round' as const, strokeLinejoin: 'round' as const };

export const PlantIcon = () => (
  <svg {...common}><path d="M12 21v-8" /><path d="M12 13C12 8 8.5 5 4 5c0 4.5 3.5 8 8 8Z" /><path d="M12 11c0-4 3-7 8-7 0 4-3.2 7-8 7Z" /><path d="M8 21h8" /></svg>
);
export const LeafZoomIcon = () => (
  <svg {...common}><path d="M4 20C4 11 9 5 19 5c0 9-6 14-15 15Z" /><path d="M4 20 13 11" /><circle cx="17" cy="17" r="3" /><path d="m19.5 19.5 2 2" /></svg>
);
export const SymptomIcon = () => (
  <svg {...common}><path d="M5 19C5 10 10 5 20 5c0 9-5 14-15 14Z" /><circle cx="12" cy="12" r="1.6" /><circle cx="15" cy="9" r="1" /><circle cx="10" cy="15" r="1" /><path d="M5 19 9 15" /></svg>
);
