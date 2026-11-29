import { describe, expect, it } from "vitest";
import type {
  AccountTransactionRow,
  AccountTransferHistoryRow,
  BalanceBreakdownRow,
} from "../../../../pages/finance/types";
import {
  BALANCE_CHART_LIMIT,
  balanceTick,
  lastBalanceSeries,
  pointColor,
  preBalances,
  splitBySign,
  transferSourceCodes,
  yBounds,
} from "./balanceChartLogic";

function tx(id: string, date: string, kind: AccountTransactionRow["kind"], amount: number) {
  return { id, transactionDate: date, kind, amount } as AccountTransactionRow;
}

describe("lastBalanceSeries", () => {
  it("en yeni 30 hareket, kronolojik sırada; etiket 'AA YY'", () => {
    const rows = Array.from({ length: 35 }, (_, i) =>
      tx(`t${i}`, `2026-01-${String(35 - i).padStart(2, "0")}`, "DEBT", i),
    );
    const balances = new Map(rows.map((r, i) => [r.id, -i]));
    const s = lastBalanceSeries(rows, balances);
    expect(BALANCE_CHART_LIMIT).toBe(30);
    expect(s.points).toHaveLength(30);
    expect(s.points[0].id).toBe("t29");
    expect(s.points[29].id).toBe("t0");
    expect(s.points[29]).toMatchObject({ label: "01 26", kind: "DEBT", amount: 0 });
    expect(s.points[0]).toMatchObject({ balance: -29, amount: 29 });
    expect(lastBalanceSeries([], new Map()).points).toEqual([]);
  });

  it("bakiyesi bilinmeyen satır 0", () => {
    const s = lastBalanceSeries([tx("a", "2026-02-03", "RECEIVABLE", 5)], new Map());
    expect(s.points[0].balance).toBe(0);
  });
});

describe("splitBySign", () => {
  it("yeşil (≥0) ve turuncu (<0) diziler; işaret değişiminde iki komşu nokta iki dizide", () => {
    expect(splitBySign([1, 2, -1, -2, 3])).toEqual({
      positive: [1, 2, -1, -2, 3],
      negative: [null, 2, -1, -2, 3],
    });
    expect(splitBySign([5, 6])).toEqual({ positive: [5, 6], negative: [null, null] });
    expect(splitBySign([])).toEqual({ positive: [], negative: [] });
  });
});

describe("yardımcılar", () => {
  it("nokta rengi türe göre (ZTO pointColorByType)", () => {
    expect(pointColor("DEBT")).toBe("#dc3545");
    expect(pointColor("PAYMENT")).toBe("#198754");
    expect(pointColor("RECEIVABLE")).toBe("#0d6efd");
    expect(pointColor("COLLECTION")).toBe("#fd7e14");
  });

  it("eksen etiketi K / M kısaltması", () => {
    expect(balanceTick(1_500_000)).toBe("1.5M");
    expect(balanceTick(-2_000_000)).toBe("-2M");
    expect(balanceTick(12_300)).toBe("12.3K");
    expect(balanceTick(1000)).toBe("1K");
    expect(balanceTick(999.6)).toBe("1000");
  });

  it("eksen sınırı %10 pay; düz seride 5000", () => {
    expect(yBounds([0, 100])).toEqual({ min: -10, max: 110 });
    expect(yBounds([7, 7])).toEqual({ min: -4993, max: 5007 });
    expect(yBounds([])).toEqual({ min: -5000, max: 5000 });
  });
});

describe("preBalances", () => {
  const b = (segment: BalanceBreakdownRow["segment"], currency: string, balance: number) =>
    ({ segment, currency, balance }) as BalanceBreakdownRow;

  it("sezon → seçili para biriminde BEFORE bakiyesi; veri yoksa yok", () => {
    const map = preBalances(
      [
        { id: "s1", rows: [b("BEFORE", "TRY", 120), b("BEFORE", "USD", 3), b("AFTER", "TRY", 9)] },
        { id: "s2", rows: undefined },
      ],
      "TRY",
    );
    expect(map.get("s1")).toBe(120);
    expect(map.has("s2")).toBe(false);
  });
});

describe("transferSourceCodes", () => {
  it("bu cariye gelen taşıma satırı → kaynak cari kodu", () => {
    const h = (lineId: string, from: string, to: string) =>
      ({ lineId, fromAccountCode: from, toAccountId: to }) as AccountTransferHistoryRow;
    const map = transferSourceCodes([h("l1", "M-9", "acc"), h("l2", "M-7", "other")], "acc");
    expect([...map]).toEqual([["l1", "M-9"]]);
    expect(transferSourceCodes(undefined, "acc").size).toBe(0);
  });
});
