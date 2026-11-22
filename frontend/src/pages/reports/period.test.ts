import { describe, expect, it } from "vitest";
import { defaultPeriod, matchPreset, presetRange } from "./components";

describe("rapor dönemi", () => {
  it("varsayılan: ay başından bugüne (gelecek tarih yok)", () => {
    expect(defaultPeriod("2026-11-21")).toEqual({ from: "2026-11-01", to: "2026-11-21" });
  });

  it("hazır dönemler; geçen ay sonu ve ocakta yıl geçişi", () => {
    expect(presetRange("lastMonth", "2026-03-15")).toEqual({
      from: "2026-02-01",
      to: "2026-02-28",
    });
    expect(presetRange("lastMonth", "2026-01-10")).toEqual({
      from: "2025-12-01",
      to: "2025-12-31",
    });
    expect(presetRange("last30", "2026-11-21")).toEqual({ from: "2026-10-23", to: "2026-11-21" });
    expect(presetRange("thisYear", "2026-11-21")).toEqual({ from: "2026-01-01", to: "2026-11-21" });
  });

  it("seçili aralığın hazır dönemi; denk gelmeyen aralık özel", () => {
    expect(matchPreset("2026-11-01", "2026-11-21", "2026-11-21")).toBe("thisMonth");
    expect(matchPreset("2026-10-01", "2026-10-31", "2026-11-21")).toBe("lastMonth");
    expect(matchPreset("2026-10-02", "2026-10-31", "2026-11-21")).toBe("");
  });
});
