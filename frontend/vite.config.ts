import { defineConfig } from "vitest/config";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { readFileSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import {
  PublicPage,
  publicTitle,
  type PublicPath,
} from "./src/PublicPages.tsx";

function publicHTML(html: string, path: PublicPath) {
  const token = process.env.GOOGLE_SITE_VERIFICATION;
  if (token && !/^[A-Za-z0-9_-]+$/.test(token))
    throw new Error(
      "GOOGLE_SITE_VERIFICATION must contain only the Google token",
    );
  const meta =
    path === "/" && token
      ? `<meta name="google-site-verification" content="${token}" />`
      : "";
  return html
    .replace(
      /<title>.*?<\/title>/,
      () => `<title>${publicTitle(path)}</title>${meta}`,
    )
    .replace(
      '<div id="root"></div>',
      () =>
        '<div id="root">' +
        renderToStaticMarkup(createElement(PublicPage, { path })) +
        "</div>",
    );
}

export default defineConfig(({ mode }) => ({
  cacheDir: mode === "e2e" ? "node_modules/.vite-e2e" : "node_modules/.vite",
  plugins: [
    react(),
    tailwindcss(),
    {
      name: "balancehub-public-html",
      transformIndexHtml(html, context) {
        if (!context.server) return;
        const path = context.originalUrl?.split("?")[0];
        if (path === "/" || path === "/privacy" || path === "/terms")
          return publicHTML(html, path);
      },
      writeBundle(options) {
        if (!options.dir) return;
        const file = join(options.dir, "index.html");
        const shell = readFileSync(file, "utf8");
        for (const path of ["/privacy", "/terms"] as const)
          writeFileSync(
            join(options.dir, path.slice(1) + ".html"),
            publicHTML(shell, path),
          );
        writeFileSync(file, publicHTML(shell, "/"));
      },
    },
  ],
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
