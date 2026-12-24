import { defineConfig, loadEnv } from "vite";
import react from "@vitejs/plugin-react";

// The phone apps load their pages from the device, so they need the full API address at build time.
function requireApiUrl(mode) {
  const url = loadEnv(mode, process.cwd(), "VITE_").VITE_API_URL;
  if (!url || !/^https?:\/\/[^/]+$/.test(url)) {
    throw new Error("Set VITE_API_URL to the address of the Centrix API, such as https://api.example.com, before building the apps.");
  }
}

export default defineConfig(({ mode }) => {
  const forApps = mode === "app";
  if (forApps) {
    requireApiUrl(mode);
  }
  return {
    plugins: [react()],
    build: { outDir: forApps ? "dist-app" : "dist" },
    server: {
      proxy: {
        "/api": "http://localhost:9090",
      },
    },
  };
});
