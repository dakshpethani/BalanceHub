import { defineConfig } from "vitest/config";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";

export default defineConfig(({ mode }) => ({
  cacheDir: mode === "e2e" ? "node_modules/.vite-e2e" : "node_modules/.vite",
  plugins: [react(), tailwindcss()],
  preview: {
    proxy: {
      "/api/": process.env.BALANCEHUB_API_TARGET ?? "http://127.0.0.1:8080",
    },
  },
  server: {
    host: "127.0.0.1",
    strictPort: true,
    proxy: {
      "/api/": process.env.BALANCEHUB_API_TARGET ?? "http://127.0.0.1:8080",
    },
  },
  test: { include: ["src/**/*.test.ts"] },
}));
