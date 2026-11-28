import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Geliştirme ortamında (npm run dev) /api istekleri ilgili servise yönlendirilir.
// Production'da aynı işi nginx (docker) veya Ingress (k8s) yapar. Böylece tarayıcı her
// şeyi tek origin'den görür ve CORS ayarına gerek kalmaz.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api/orders': 'http://localhost:8081',
      '/api/products': 'http://localhost:8082',
    },
  },
});
