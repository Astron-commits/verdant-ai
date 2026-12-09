// Fotos reales del proyecto, optimizadas en dos tamaños (WebP + JPEG de respaldo).
import type { BandPhoto } from './PhotoBand';
import mJpg480 from '../assets/margaritas-480.jpg';
import mJpg800 from '../assets/margaritas-800.jpg';
import mWebp480 from '../assets/margaritas-480.webp';
import mWebp800 from '../assets/margaritas-800.webp';
import rJpg480 from '../assets/hojas-rojizas-480.jpg';
import rJpg800 from '../assets/hojas-rojizas-800.jpg';
import rWebp480 from '../assets/hojas-rojizas-480.webp';
import rWebp800 from '../assets/hojas-rojizas-800.webp';

export const MARGARITAS: BandPhoto = {
  webp480: mWebp480, webp800: mWebp800, jpg480: mJpg480, jpg800: mJpg800,
  alt: 'Margaritas blancas de centro amarillo junto a una columna del jardín',
};
export const HOJAS_ROJIZAS: BandPhoto = {
  webp480: rWebp480, webp800: rWebp800, jpg480: rJpg480, jpg800: rJpg800,
  alt: 'Arbusto de hojas rojizas iluminado por el sol en un jardín',
};
