import { describe, expect, it } from "vitest";
import { draftsOf, evaluateShares, newDraft, shareLinesOf } from "./shareMath";
import type { CostShareSet, ShareDraft } from "./types";

const draft = (patch: Partial<ShareDraft>): ShareDraft => ({ ...newDraft("OURS"), ...patch });

describe("evaluateShares", () => {
  it("boş takım geçerli: masrafın tamamı bize ait", () => {
    const result = evaluateShares(1000, [], { hasShipment: false });
    expect(result.valid).toBe(true);
    expect(result.remaining).toBe(0);
  });

  it("%40 müşteri / 200 sürücü / kalan bize: kalan 400, geçerli", () => {
    const result = evaluateShares(
      1000,
      [
        draft({ key: "a", party: "CUSTOMER", accountId: "c1", basis: "PERCENT", value: "40" }),
        draft({ key: "b", party: "DRIVER", driverId: "d1", basis: "AMOUNT", value: "200" }),
        draft({ key: "c", party: "OURS", value: "" }),
      ],
      { hasShipment: false },
    );
    expect(result.amounts).toEqual([400, 200, 400]);
    expect(result.allocated).toBe(1000);
    expect(result.remaining).toBe(0);
    expect(result.valid).toBe(true);
  });

  it("toplam masrafa eşit değilse geçersiz ve kalan gösterilir", () => {
    const result = evaluateShares(
      1000,
      [draft({ key: "a", party: "OURS", basis: "AMOUNT", value: "300,50" })],
      { hasShipment: false },
    );
    expect(result.remaining).toBe(699.5);
    expect(result.valid).toBe(false);
    expect(result.sumError).toBe("mismatch");
  });

  it("yüzde yuvarlama farkı pay başına 0,01'e kadar kabul edilir", () => {
    const result = evaluateShares(
      100,
      [
        draft({ key: "a", party: "OURS", basis: "PERCENT", value: "33,33" }),
        draft({ key: "b", party: "CUSTOMER", basis: "PERCENT", value: "33,33" }),
        draft({ key: "c", party: "DRIVER", driverId: "d", basis: "PERCENT", value: "33,34" }),
      ],
      { hasShipment: true },
    );
    expect(result.valid).toBe(true);
  });

  it("kalan satırı birden fazla olamaz; aşan dağıtımda kalan pozitif olmalı", () => {
    const two = evaluateShares(
      100,
      [draft({ key: "a", value: "" }), draft({ key: "b", party: "CUSTOMER", value: "" })],
      { hasShipment: true },
    );
    expect(two.valid).toBe(false);
    expect(two.sumError).toBe("multipleOpen");
    const over = evaluateShares(
      100,
      [draft({ key: "a", basis: "AMOUNT", value: "150" }), draft({ key: "b", party: "CUSTOMER" })],
      { hasShipment: true },
    );
    expect(over.valid).toBe(false);
    expect(over.sumError).toBe("exceeds");
  });

  it("taşeron payında kip sorusu ve düşülecek gider zorunlu", () => {
    const base = { key: "a", party: "SUBCONTRACTOR" as const, accountId: "t1", value: "" };
    expect(evaluateShares(100, [draft(base)], { hasShipment: true }).errors.a).toBe(
      "carrierModeRequired",
    );
    expect(
      evaluateShares(100, [draft({ ...base, carrierMode: "DEDUCT" })], { hasShipment: true }).errors
        .a,
    ).toBe("offsetRequired");
    expect(
      evaluateShares(100, [draft({ ...base, carrierMode: "SEPARATE" })], { hasShipment: true })
        .valid,
    ).toBe(true);
  });

  it("taraf kuralları: sefersiz müşteri carisi, sürücü, taşeron carisi, tekrar", () => {
    const errors = evaluateShares(
      100,
      [
        draft({ key: "a", party: "CUSTOMER", value: "10" }),
        draft({ key: "b", party: "DRIVER", value: "10" }),
        draft({ key: "c", party: "SUBCONTRACTOR", value: "10", carrierMode: "SEPARATE" }),
        draft({ key: "d", party: "OURS", value: "abc" }),
        draft({ key: "e", party: "OURS", value: "" }),
      ],
      { hasShipment: false },
    ).errors;
    expect(errors).toMatchObject({
      a: "accountRequired",
      b: "driverRequired",
      c: "accountRequired",
      d: "valueInvalid",
      e: "duplicate",
    });
  });

  it("yüzde 100'ü aşamaz", () => {
    expect(
      evaluateShares(100, [draft({ key: "a", basis: "PERCENT", value: "120" })], {
        hasShipment: true,
      }).errors.a,
    ).toBe("valueInvalid");
  });
});

describe("shareLinesOf / draftsOf", () => {
  it("satırları PUT gövdesine çevirir; boş değer kalan payı anlatır", () => {
    expect(
      shareLinesOf([
        draft({ key: "a", party: "CUSTOMER", basis: "PERCENT", value: "40" }),
        draft({ key: "b", party: "DRIVER", driverId: "d1", basis: "AMOUNT", value: "200,5" }),
        draft({
          key: "c",
          party: "SUBCONTRACTOR",
          accountId: "t1",
          carrierMode: "DEDUCT",
          offsetCostId: "k1",
        }),
      ]),
    ).toEqual([
      { party: "CUSTOMER", accountId: null, percent: "40" },
      { party: "DRIVER", driverId: "d1", amount: "200.5" },
      { party: "SUBCONTRACTOR", accountId: "t1", carrierMode: "DEDUCT", offsetCostId: "k1" },
    ]);
  });

  it("kayıtlı payları düzenleyici satırına çevirir; sürücü carisinden sürücüyü bulur", () => {
    const set: CostShareSet = {
      sourceType: "VEHICLE_EXPENSE",
      sourceId: "v1",
      companyId: "co",
      branchId: "b",
      shipmentId: null,
      tripCostId: null,
      money: { amount: "1000.00", currency: "TRY" },
      tlAmount: "1000.00",
      invoiceMode: "REFLECTION_INVOICE",
      shares: [
        share({ id: "s1", party: "CUSTOMER", accountId: "c1", basis: "PERCENT", percent: "40" }),
        share({ id: "s2", party: "DRIVER", accountId: "acc-d1", amount: "200.00" }),
        share({ id: "s3", party: "OURS", amount: "400.00", status: "POSTED" }),
      ],
    };
    const drafts = draftsOf(set, [{ id: "d1", label: "Ali", accountId: "acc-d1" }]);
    expect(drafts.map((d) => [d.party, d.basis, d.value, d.driverId, d.accountId])).toEqual([
      ["CUSTOMER", "PERCENT", "40", "", "c1"],
      ["DRIVER", "AMOUNT", "200.00", "d1", ""],
      ["OURS", "AMOUNT", "400.00", "", ""],
    ]);
    expect(drafts[2].status).toBe("POSTED");
  });
});

function share(patch: {
  id: string;
  party: CostShareSet["shares"][number]["party"];
  accountId?: string;
  basis?: "AMOUNT" | "PERCENT";
  percent?: string;
  amount?: string;
  status?: CostShareSet["shares"][number]["status"];
}): CostShareSet["shares"][number] {
  return {
    id: patch.id,
    sourceType: "VEHICLE_EXPENSE",
    sourceId: "v1",
    party: patch.party,
    accountId: patch.accountId ?? null,
    accountName: null,
    basis: patch.basis ?? "AMOUNT",
    percent: patch.percent ?? null,
    money: { amount: patch.amount ?? "400.00", currency: "TRY" },
    tlAmount: null,
    carrierMode: null,
    offsetCostId: null,
    status: patch.status ?? "OPEN",
    accountDocumentId: null,
    shareDate: null,
  };
}
