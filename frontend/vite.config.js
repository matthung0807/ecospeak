import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';
import { resolve } from 'node:path';

export default defineConfig({
    plugins: [vue()],
    server: { proxy: { '/api': 'http://localhost:8080' } },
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
