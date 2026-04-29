import { defineConfig } from "@solidjs/start/config";

export default defineConfig({
  server: {
    preset: "static",
    baseURL: "/ui",
    prerender: {
      crawlLinks: false,
      routes: [],
    },
  },
  ssr: false,
});
