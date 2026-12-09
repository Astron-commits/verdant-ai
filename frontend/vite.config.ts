import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

// Dos modos:
//  - Servidor (por defecto): la interfaz llama al backend Java en /api.
//  - Estático (VITE_STATIC=true): todo el análisis se ejecuta en el navegador con la misma base
//    de conocimiento (archivos JSON del backend), para publicar gratis como sitio estático.
import { fileURLToPath } from 'node:url';
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '..', '');
  const backend = env.VITE_BACKEND_URL || 'http://localhost:8080';
  return {
    plugins: [react()],
    base: env.VITE_BASE || '/',
    resolve: { alias: { '@kb': fileURLToPath(new URL('../backend/src/main/resources', import.meta.url)) } },
    server: {
      port: Number(env.FRONTEND_PORT || 5173),
      proxy: { '/api': { target: backend, changeOrigin: true } },
    },
    build: { outDir: 'dist', sourcemap: false },
  };
});
