import { describe, expect, it } from "vitest";
import {
  addOneYear,
  instantToLocal,
  localToInstant,
  mountKmError,
  partLineTotal,
  serviceRangeError,
  formatDowntime,
  stateTone,
  tyreUsageLabelKey,
} from "./maintenanceRules";

describe("maintenanceRules", () => {
  it("garanti bitişi servis tarihinden bir yıl sonradır", () => {
    expect(addOneYear("2026-11-23")).toBe("2027-11-23");
  });

  it("29 Şubat'ta garanti 28 Şubat'a düşer", () => {
    expect(addOneYear("2024-02-29")).toBe("2025-02-28");
  });

  it("bozuk tarih boş döner", () => {
    expect(addOneYear("")).toBe("");
    expect(addOneYear("bozuk")).toBe("");
  });

  it("parça satır toplamı virgüllü girişi de okur", () => {
    expect(partLineTotal("2", "150,50")).toBe(301);
    expect(partLineTotal("", "10")).toBe(0);
    expect(partLineTotal("x", "10")).toBe(0);
  });

  it("bakım durumu renge eşlenir", () => {
    expect(stateTone("OK")).toBe("success");
    expect(stateTone("DUE_SOON")).toBe("warning");
    expect(stateTone("OVERDUE")).toBe("error");
    expect(stateTone("NONE")).toBe("default");
  });

  it("lastik anahtarı sabittir", () => {
    expect(tyreUsageLabelKey).toBe("maintenance.vehicle.tyreUsage");
  });

  it("takma/sökme km'si zorunlu, eksi olamaz; sökümde takma km'sinin altına inemez", () => {
    expect(mountKmError("", null)).toBe("invalid");
    expect(mountKmError("abc", null)).toBe("invalid");
    expect(mountKmError("-1", null)).toBe("invalid");
    expect(mountKmError("1500,5", null)).toBeNull();
    expect(mountKmError("900", 1000)).toBe("backwards");
    expect(mountKmError("1000", 1000)).toBeNull();
    expect(mountKmError("1200", 1000)).toBeNull();
  });

  it("yerel tarih-saat anlığa, anlık yerel biçime çevrilir", () => {
    const instant = localToInstant("2026-11-23T10:30");
    expect(instant).toMatch(/^2026-11-23T\d{2}:\d{2}:00\.000Z$/);
    expect(instantToLocal(instant)).toBe("2026-11-23T10:30");
    expect(localToInstant("")).toBeNull();
    expect(instantToLocal(null)).toBe("");
  });

  it("servis çıkışı girişten önce olamaz ve girişsiz çıkış olmaz", () => {
    expect(serviceRangeError("", "")).toBeNull();
    expect(serviceRangeError("2026-11-23T10:00", "")).toBeNull();
    expect(serviceRangeError("", "2026-11-23T10:00")).toBe("outWithoutIn");
    expect(serviceRangeError("2026-11-23T10:00", "2026-11-23T09:00")).toBe("outBeforeIn");
    expect(serviceRangeError("2026-11-23T10:00", "2026-11-24T09:00")).toBeNull();
  });

  it("duruş süresi gün/saat/dakika olarak biçimlenir", () => {
    expect(formatDowntime(45)).toEqual({ days: 0, hours: 0, minutes: 45 });
    expect(formatDowntime(1500)).toEqual({ days: 1, hours: 1, minutes: 0 });
  });
});
