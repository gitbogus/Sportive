import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// /api 요청은 Spring Boot 백엔드(localhost:8080, context-path /api/v1)로 프록시한다.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
});
