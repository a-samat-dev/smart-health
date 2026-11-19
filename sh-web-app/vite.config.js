import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  // The cluster build serves the app under /smart-health/ (see Dockerfile); development uses /.
  base: process.env.BASE_PATH ?? '/',
  // The gateway allows this origin in its CORS settings, so the port must not drift.
  server: { port: 5173, strictPort: true },
});
