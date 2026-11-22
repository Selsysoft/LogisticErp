// @vitest-environment node
/// <reference types="node" />
/**
 * Tarih alanı kuralı (P4b-F0): ekranlar yerel `<input type="date">` yerine `DateField` kullanır;
 * böylece tarayıcı dilinden bağımsız GG.AA.YYYY görünür. Sürücü PWA'sı (`pages/driver`, kararla
 * hariç) ve ZTO kopyası (`zto`, içerik değişmez) dışarıda; `DateField` gizli seçicisini kendisi
 * kullanır.
 */
import { readdirSync, readFileSync, statSync } from "node:fs";
import { dirname, join, relative, resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { describe, expect, it } from "vitest";

const SRC = resolve(dirname(fileURLToPath(import.meta.url)), "..");
const EXCLUDED = ["pages/driver/", "zto/", "components/DateField.tsx"];

function sources(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const path = join(dir, name);
    if (statSync(path).isDirectory()) return sources(path);
    return /\.tsx$/.test(name) && !/\.test\.tsx$/.test(name) ? [path] : [];
  });
}

describe("DateField kuralı", () => {
  it('ekran kodunda yerel type="date" alanı yok', () => {
    const offenders = sources(SRC)
      .map((path) => relative(SRC, path).split("\\").join("/"))
      .filter((path) => !EXCLUDED.some((prefix) => path.startsWith(prefix)))
      .filter((path) => readFileSync(join(SRC, path), "utf8").includes('type="date"'));
    expect(offenders).toEqual([]);
  });
});
