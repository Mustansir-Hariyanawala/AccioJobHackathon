import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    proxy: {
      '/api/v1': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/api/agent': {
        target: 'http://localhost:8000',
        changeOrigin: true,
      },
      '/agent-health': {
        target: 'http://localhost:8000',
        changeOrigin: true,
        rewrite: () => '/health',
      },
    },
  },
});
