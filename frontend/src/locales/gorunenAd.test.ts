import { readdirSync, readFileSync, statSync } from "node:fs";
import { join, resolve } from "node:path";
import { describe, expect, it } from "vitest";

const kok = resolve(__dirname, "..", "..");

function dosyalar(klasor: string): string[] {
  return readdirSync(klasor).flatMap((ad) => {
    const yol = join(klasor, ad);
    return statSync(yol).isDirectory() ? dosyalar(yol) : [yol];
  });
}

/** Yorum satırları kullanıcıya görünmez; yalnız kod/metin kısmı taranır. */
function yorumsuz(kaynak: string): string {
  return kaynak.replace(/\/\*[\s\S]*?\*\//g, "").replace(/^\s*\/\/.*$/gm, "");
}

describe("görünen ad", () => {
  it("locale metinlerinde Blackrose geçmez", () => {
    const ihlal = dosyalar(join(kok, "src", "locales", "tr")).filter((d) =>
      /blackrose/i.test(yorumsuz(readFileSync(d, "utf8"))),
    );
    expect(ihlal).toEqual([]);
  });

  it("index.html ve manifest ZTO Lojistik adını taşır", () => {
    const html = readFileSync(join(kok, "index.html"), "utf8");
    const manifest = readFileSync(join(kok, "public", "manifest.webmanifest"), "utf8");
    expect(html).not.toMatch(/blackrose/i);
    expect(html).toContain("<title>ZTO Lojistik</title>");
    expect(manifest).not.toMatch(/blackrose/i);
    expect(manifest).toContain("ZTO Lojistik");
  });
});
