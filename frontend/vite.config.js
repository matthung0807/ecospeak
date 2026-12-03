import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';
import { resolve } from 'node:path';

export default defineConfig({
    plugins: [vue()],
    server: { proxy: Object.fromEntries(['/api', '/oauth2', '/login/oauth2'].map(path => [path, { target: 'http://localhost:8080', changeOrigin: false }])) },
    build: {
        outDir: '../target/frontend',
        emptyOutDir: true,
        rollupOptions: {
            input: {
                index: resolve(import.meta.dirname, 'index.html'),
                history: resolve(import.meta.dirname, 'history.html'),
                dialogue: resolve(import.meta.dirname, 'dialogue.html')
            }
        }
    }
});
