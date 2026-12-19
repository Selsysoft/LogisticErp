/// <reference types="vitest/config" />
import react from "@vitejs/plugin-react";
import { execSync } from "node:child_process";
import { existsSync, readFileSync, writeFileSync } from "node:fs";
import { resolve } from "node:path";
import { defineConfig, type Plugin } from "vite";
import { ztoScopePlugin } from "./src/zto/styles/prefixTransform.ts";
import { ztoLicensePlugin } from "./src/zto/styles/thirdPartyNotice.ts";

/**
 * Kullanıcı menüsündeki "Sürüm …" metni: kısa commit + derleme tarihi. Ortamda VITE_APP_VERSION
 * verilmişse (Docker derlemesi build-arg ile; kapsayıcıda .git yok) o kullanılır; git yoksa commit
 * yerine "bilinmiyor" yazılır.
 */
function appVersion(): string {
  const given = process.env.VITE_APP_VERSION?.trim();
  if (given) return given;
  const date = new Date().toISOString().slice(0, 10);
  let commit = "bilinmiyor";
  try {
    commit = execSync("git rev-parse --short HEAD", { stdio: ["ignore", "pipe", "ignore"] })
      .toString()
      .trim();
  } catch {
    // git kurulu değil ya da depo dışında derleniyor.
  }
  return `${commit || "bilinmiyor"} · ${date}`;
}

/**
 * dist/sw.js içindeki __BUILD_ID__ yerine derleme kimliği yazılır: her yayında servis çalışanı
 * dosyası değişir ve açık uygulama yeni sürümü fark eder (sofor.md SFR-F01-002).
 */
function swBuildIdPlugin(): Plugin {
  let outDir = "dist";
  return {
    name: "sw-build-id",
    apply: "build",
    configResolved(config) {
      outDir = resolve(config.root, config.build.outDir);
    },
    closeBundle() {
      const file = resolve(outDir, "sw.js");
      if (!existsSync(file)) return;
      const id = `${Date.now().toString(36)}-${appVersion().replace(/[^A-Za-z0-9]+/g, "-")}`;
      writeFileSync(file, readFileSync(file, "utf8").replaceAll("__BUILD_ID__", id));
    },
  };
}

export default defineConfig({
  define: {
    "import.meta.env.VITE_APP_VERSION": JSON.stringify(appVersion()),
  },
  // ztoLicensePlugin: küçültücü lisans yorumlarını sildiği için ZTO CSS paketine bildirim derleme sonunda eklenir.
  plugins: [react(), ztoLicensePlugin(), swBuildIdPlugin()],
  server: {
    proxy: { "/api": "http://localhost:8080" },
  },
  css: {
    postcss: {
      // ZTO Finans CSS'i (src/zto/styles, içe aktardığı vendor ve Font Awesome dahil) .zto-finans altına
      // alınır; diğer CSS'e (fontsource) dokunulmaz. @layer kullanılmaz: gerekçe prefixTransform.ts'te.
      plugins: [ztoScopePlugin()],
    },
  },
  // Uçtan uca testler (e2e/) Playwright ile ayrıca çalışır.
  test: {
    include: ["src/**/*.test.{ts,tsx}"],
    // Tam koşuda (260+ dosya, jsdom) yerel makinede yük altında 5 sn'lik varsayılan yetmiyor;
    // tek başına yeşil testler rastgele zaman aşımına düşüyordu (GUNLUK O-51).
    testTimeout: 15000,
    // Ekranlar (.tsx) uçtan uca testlerle sınanır; birim kapsamı ekrandan bağımsız mantığı ölçer:
    // API istemcisi, oturum, çevrimdışı sürücü kuyruğu, durum kuralları, biçimlendirme.
    coverage: {
      provider: "v8",
      include: ["src/**/*.ts"],
      exclude: [
        "src/**/*.tsx",
        "src/**/*.test.ts",
        "src/**/types.ts",
        "src/i18n.ts",
        "src/theme.ts",
        "src/locales/**",
      ],
      reporter: ["text-summary", "json-summary", "html"],
      // 2026-11-10 ölçümü: satır %79, dal %90. Eksikler çoğunlukla React Query sarmalayıcıları ve
      // tarayıcıya özgü IndexedDB/fotoğraf küçültme kodu.
      thresholds: { lines: 75, branches: 85 },
    },
  },
});
