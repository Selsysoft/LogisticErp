import { describe, expect, it } from "vitest";
import { formatStamp } from "./DailyRatesPage";

describe("formatStamp", () => {
  it("tarihi saat gibi yerel saatten alır", () => {
    const iso = "2026-12-01T23:30:00.000Z";
    const local = new Date(iso);
    const day = String(local.getDate()).padStart(2, "0");
    expect(formatStamp(iso)?.startsWith(`${day}.12.2026`) || local.getMonth() !== 11).toBe(true);
    expect(formatStamp(null)).toBeNull();
  });
});
