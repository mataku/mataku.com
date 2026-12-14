import { cloudflare } from "@cloudflare/vite-plugin";
import { defineConfig } from "vite";

export default defineConfig({
	// The generator already writes the finished site; Vite only copies it as static assets.
	publicDir: "output",
	// Vite leaves Worker (SSR) bundles unminified unless asked.
	build: { minify: true },
	plugins: [cloudflare()],
});
