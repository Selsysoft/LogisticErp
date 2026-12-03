import { describe, expect, it } from "vitest";
import { amountText, suggestionBody, validate } from "./NewShipmentDialog";

const base = {
  accountId: "a",
  branchId: "b",
  origin: "İstanbul",
  destination: "Ankara",
  plannedPickup: "2026-12-05T08:00",
  plannedDelivery: "2026-12-06T08:00",
};

describe("yeni sefer doğrulaması (2026-12-03)", () => {
  it("Türkçe binlik ve ondalık tutarı okur", () => {
    expect(amountText("12.500,50")).toBe("12500.5");
    expect(amountText("12500,5")).toBe("12500.5");
    expect(amountText("12500.5")).toBe("12500.5");
    expect(amountText("")).toBe("");
    expect(amountText("12a")).toBe("12a");
  });

  it("geçersiz, sıfır ve negatif tutarı ayırır", () => {
    expect(validate({ ...base, manualNet: "12.500,50" })).toEqual({});
    expect(validate({ ...base, manualNet: "abc" }).manualNet).toBe("amount");
    expect(validate({ ...base, manualNet: "0" }).manualNet).toBe("positive");
    expect(validate({ ...base, weightKg: "-5" }).weightKg).toBe("amount");
    expect(validate({ ...base, tollAmount: "0" })).toEqual({});
    expect(validate({ ...base, pallets: "2,5" }).pallets).toBe("amount");
  });

  it("teslim alınıştan sonra olmalı", () => {
    expect(validate({ ...base, plannedDelivery: "2026-12-05T08:00" }).plannedDelivery).toBe(
      "dateOrder",
    );
    expect(validate({ ...base, plannedDelivery: "2026-12-04T08:00" }).plannedDelivery).toBe(
      "dateOrder",
    );
  });

  it("öneri isteği binlik ayırıcılı ağırlığı sayıya çevirir", () => {
    expect(suggestionBody({ ...base, weightKg: "24.000" }, false)?.weightKg).toBe("24000");
  });
});
