import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { defineConfig, type Plugin } from "vite";
import react from "@vitejs/plugin-react";

// One HTML file per page. It is a
// multi-page build and not a single-page app with a client router on purpose:
// the server guards each page BEFORE sending it (PageGuard in
// backend/.../identity/web/guard), and that only works while every page
// is a file of its own with a path the guard table can name.
const PAGES = ["index", "stanza", "login", "account", "aspetto"];

// The app's version, ../VERSION, raised by every merge into main (see
// scripts/bump-version.sh). Baked into the pages, which compare it with what
// the server says (/api/version) and offer a reload when a deploy has
// happened under an open tab.
const VERSION = (() => {
  try {
    return readFileSync(resolve(import.meta.dirname, "../VERSION"), "utf8").trim();
  } catch {
    return "sviluppo";
  }
})();

// What every page's <head> has in common — the theme and look applied before
// the first paint, the fonts, the stylesheet — is written once, in
// html/head.html, and put into each page here. The pages themselves stay one
// file each at the root (see PAGES): a title, a root, and their entry.
function sharedHead(): Plugin {
  const MARK = /[ \t]*<!-- shared-head[^>]*-->\n/;
  return {
    name: "chibeve-shared-head",
    transformIndexHtml: {
      order: "pre",
      handler(html) {
        if (!MARK.test(html)) throw new Error("a page without the shared-head marker");
        return html.replace(MARK, readFileSync(resolve(import.meta.dirname, "html/head.html"), "utf8"));
      },
    },
  };
}

const API = process.env.CHIBEVE_API ?? "http://localhost:8080";

export default defineConfig({
  plugins: [sharedHead(), react()],
  define: { __APP_VERSION__: JSON.stringify(VERSION) },
  build: {
    // the stylesheet is written for browsers that have light-dark() and
    // color-mix(), behind @supports where it matters: nothing is to be
    // rewritten for older ones on the way out
    cssTarget: "esnext",
    outDir: "dist",
    emptyOutDir: true,
    rollupOptions: {
      // The stylesheet keeps the address it always had, /style.css: the
      // server may link it by name.
      output: {
        assetFileNames: (asset) => (asset.names?.[0]?.endsWith(".css") ? "style.css" : "assets/[name]-[hash][extname]"),
      },
      input: Object.fromEntries(PAGES.map((page) => [page, resolve(import.meta.dirname, `${page}.html`)])),
    },
  },
  server: {
    port: 5173,
    // `npm run dev` serves the pages and sends the API, socket included, to the
    // real server. That server accepts commands only from its own origin, so
    // the proxy speaks with the server's. NOTE: pages are not guarded here.
    proxy: { "/api": { target: API, ws: true, changeOrigin: true, headers: { origin: API } } },
  },
});
