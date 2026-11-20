import { describe, expect, it } from "vitest";
import { cargoBody } from "./CargoSection";

describe("cargoBody", () => {
  const item = {
    id: "c1",
    description: "Demir",
    quantity: 10,
    packaging: null,
    weightKg: 15000,
    grossWeightKg: 20000,
    tareWeightKg: 5000,
    receiptNo: null,
    weighbridgeNo: null,
    volumeM3: null,
    adrClass: null,
    unNumber: null,
  };

  it("brüt ve dara doluyken net gönderilmez (sunucu brüt − dara hesaplar)", () => {
    const body = cargoBody(item, { grossWeightKg: "21000" });
    expect(body.grossWeightKg).toBe("21000");
    expect(body.tareWeightKg).toBe("5000");
    expect(body.weightKg).toBeNull();
  });

  it("brüt/dara yoksa girilen net gider", () => {
    const body = cargoBody(null, { description: "Yeni", weightKg: "800" });
    expect(body.description).toBe("Yeni");
    expect(body.weightKg).toBe("800");
  });
});
