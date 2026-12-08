import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

function manualChunks(id: string) {
  if (!id.includes('node_modules')) return undefined;
  if (id.includes('recharts') || id.includes('d3-') || id.includes('victory-vendor')) {
    return 'charts';
  }
  if (
    id.includes('/react/') ||
    id.includes('/react-dom/') ||
    id.includes('/react-router') ||
    id.includes('/scheduler/') ||
    id.includes('@tanstack/react-query')
  ) {
    return 'react-vendor';
  }
  return undefined;
}

export default defineConfig({
  plugins: [react()],
  server: {
    port: 3000,
    strictPort: true,
    proxy: {
      '/api': { target: 'http://127.0.0.1:8081', changeOrigin: true },
      '/v1': { target: 'http://127.0.0.1:8080', changeOrigin: true },
    },
  },
  build: {
    rollupOptions: { output: { manualChunks } },
  },
});
