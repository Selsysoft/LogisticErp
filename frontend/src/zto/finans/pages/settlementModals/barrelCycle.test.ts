import { describe, expect, it } from "vitest";

/*
 * `index.ts` bileşenleri yeniden dışa aktarır; klasör içi dosyalar ondan içe aktarırsa
 * `index → Bileşen → index` döngüsü oluşur. İç dosyalar tipleri `./types`'tan, bileşenleri kendi
 * dosyalarından alır; `index.ts` yalnız klasör dışındaki tüketicilerin giriş noktasıdır.
 */
const sources = import.meta.glob<string>(["./*.ts", "./*.tsx", "!./*.test.ts", "!./*.test.tsx"], {
  query: "?raw",
  import: "default",
  eager: true,
});

describe("settlementModals giriş noktası", () => {
  it("klasör içi dosyalar ./index'ten içe aktarmaz", () => {
    const offenders = Object.entries(sources)
      .filter(([path]) => path !== "./index.ts")
      .filter(([, source]) => /from\s+["']\.(?:\/index)?["']/.test(source))
      .map(([path]) => path);
    expect(Object.keys(sources).length).toBeGreaterThan(10);
    expect(offenders).toEqual([]);
  });
});
