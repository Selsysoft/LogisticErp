import { describe, expect, it } from "vitest";
import { driverPayload, driverSearchTerm } from "./driverForm";

const base = {
  fullName: "Ali Veli",
  phone: "",
  licenseClass: "E",
  status: "ACTIVE",
  branchId: "b1",
  hireDate: "2026-01-05",
  nationality: "tr",
  nationalId: "",
  address: "",
};

describe("driverPayload", () => {
  it("boş T.C. no ve adres null gider (güncellemede kayıtlı değer korunur)", () => {
    const body = driverPayload(base);
    expect(body).toMatchObject({
      branchId: "b1",
      phone: null,
      hireDate: "2026-01-05",
      nationality: "TR",
      nationalId: null,
      address: null,
    });
  });

  it("girilen T.C. no boşluksuz, adres kırpılmış gider", () => {
    const body = driverPayload({ ...base, nationalId: "100 000 001 46", address: "  Ankara  " });
    expect(body.nationalId).toBe("10000000146");
    expect(body.address).toBe("Ankara");
  });

  it("sil kutusu işaretliyse boş metin gider (sunucu siler)", () => {
    const body = driverPayload(
      { ...base, nationalId: "10000000146" },
      { clearNationalId: true, clearAddress: true },
    );
    expect(body.nationalId).toBe("");
    expect(body.address).toBe("");
  });
});

describe("driverSearchTerm", () => {
  it("11 haneli girdi boşluksuz T.C. no aramasıdır", () => {
    expect(driverSearchTerm("100 000 001 46")).toBe("10000000146");
  });

  it("diğer girdiler kırpılarak aynen gider", () => {
    expect(driverSearchTerm("  Ali ")).toBe("Ali");
    expect(driverSearchTerm("1234")).toBe("1234");
  });
});
