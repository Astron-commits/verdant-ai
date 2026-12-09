import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

// El frontend nunca habla directamente con Gemini ni DeepSeek: todas las
// operaciones que requieren claves pasan por el backend Java (/api).
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '..', '');
  const backend = env.VITE_BACKEND_URL || 'http://localhost:8080';
  return {
    plugins: [react()],
    server: {
      port: Number(env.FRONTEND_PORT || 5173),
      proxy: { '/api': { target: backend, changeOrigin: true } },
    },
    build: { outDir: 'dist', sourcemap: false },
  };
});
