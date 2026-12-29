import { defineConfig } from "@playwright/test";

export default defineConfig({
  // All isolated cases share one local API and disposable PostgreSQL instance.
  workers: process.env.BALANCEHUB_ISOLATED_TEST === "true" ? 1 : undefined,
  use: { channel: "msedge", baseURL: "http://127.0.0.1:5194" },
  webServer: {
    command:
      "npm run build && npm run preview -- --host 127.0.0.1 --port 5194 --strictPort",
    timeout: 180000,
    url: "http://127.0.0.1:5194",
  },
});
