import { describe, expect, it } from "vitest";
import { shareAmountError, shareRequest } from "./incidentRules";

describe("incidentRules", () => {
  it("boş tutar tam tutardır ve geçerlidir", () => {
    expect(shareAmountError("", "1000.00")).toBeNull();
    expect(shareRequest("", "2026-11-23")).toEqual({ amount: null, date: "2026-11-23" });
  });

  it("kısmi tutar sıfırdan büyük ve toplamı aşmayan olmalı", () => {
    expect(shareAmountError("400,50", "1000.00")).toBeNull();
    expect(shareAmountError("1000", "1000.00")).toBeNull();
    expect(shareAmountError("1000,01", "1000.00")).toBe("exceeds");
    expect(shareAmountError("0", "1000.00")).toBe("invalid");
    expect(shareAmountError("-5", "1000.00")).toBe("invalid");
    expect(shareAmountError("abc", "1000.00")).toBe("invalid");
  });

  it("istek tutarı noktalı biçime çevirir", () => {
    expect(shareRequest("400,5", "")).toEqual({ amount: "400.5", date: null });
  });

  it("toplam bilinmiyorsa (mali alan maskeli) üst sınır denetlenmez", () => {
    expect(shareAmountError("99999", null)).toBeNull();
  });
});
