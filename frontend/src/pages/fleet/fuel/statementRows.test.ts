import { describe, expect, it } from "vitest";
import {
  emptyRow,
  parseDecimal,
  parsePastedRows,
  rowsTotals,
  splitErrorDetails,
  toRequestLines,
} from "./statementRows";

describe("parseDecimal", () => {
  it("ondalık virgül, binlik nokta ve nokta ondalığı okur", () => {
    expect(parseDecimal("1.234,56")).toBe(1234.56);
    expect(parseDecimal("45,5")).toBe(45.5);
    expect(parseDecimal("12.5")).toBe(12.5);
    expect(parseDecimal("1.200")).toBe(1200);
    expect(parseDecimal("345.678")).toBe(345678);
    expect(parseDecimal(" 100 ")).toBe(100);
  });
  it("boş ya da bozuk metin NaN olur", () => {
    expect(parseDecimal("")).toBeNaN();
    expect(parseDecimal("abc")).toBeNaN();
  });
});

describe("parsePastedRows", () => {
  const text = [
    "34ABC123\t05.11.2026\t45,5\t1.820,00\t120500\tF-001",
    "34 ABC 124\t06.11.2026\t30\t1200,5\t\tF-002",
    "06XYZ99\t2026-11-07\t10,25\t410\t99000\t",
  ].join("\r\n");

  it("sekme ayraçlı üç satırı satırlara böler", () => {
    const rows = parsePastedRows(text);
    expect(rows).toHaveLength(3);
    expect(rows[0]).toMatchObject({
      plate: "34ABC123",
      date: "2026-11-05",
      liters: "45,5",
      amount: "1.820,00",
      odometerKm: "120500",
      receiptNo: "F-001",
    });
    expect(rows[1].plate).toBe("34ABC124");
    expect(rows[2].date).toBe("2026-11-07");
    expect(new Set(rows.map((row) => row.key)).size).toBe(3);
  });

  it("başlık satırını ve boş satırları atlar", () => {
    const rows = parsePastedRows(`Plaka\tTarih\tLitre\tTutar\tKm\tFiş\n\n${text}\n`);
    expect(rows).toHaveLength(3);
  });

  it("geçersiz tarihi boş bırakır (satırda hata olarak görünür)", () => {
    const rows = parsePastedRows("34ABC123\t31.02.2026\t10\t100");
    expect(rows[0].date).toBe("");
    expect(rows[0].odometerKm).toBe("");
  });
});

describe("rowsTotals", () => {
  it("litre ve tutarı virgüllü girişlerle toplar, bozuk satırı atlar", () => {
    const rows = parsePastedRows(
      "A\t05.11.2026\t45,5\t1.820,00\nB\t05.11.2026\t30\t1200,5\nC\t05.11.2026\tx\t",
    );
    const totals = rowsTotals(rows);
    expect(totals.liters).toBeCloseTo(75.5);
    expect(totals.amount).toBeCloseTo(3020.5);
  });
});

describe("toRequestLines", () => {
  it("noktalı sayıya çevirir, plakayı büyütür, boş alanı null yapar", () => {
    const rows = [
      {
        ...emptyRow(),
        plate: " 34abc123 ",
        date: "2026-11-05",
        liters: "45,5",
        amount: "1.820,00",
      },
    ];
    expect(toRequestLines(rows)).toEqual([
      {
        plate: "34ABC123",
        date: "2026-11-05",
        liters: 45.5,
        amount: 1820,
        odometerKm: null,
        receiptNo: null,
        partialFill: false,
      },
    ]);
  });
});

describe("splitErrorDetails", () => {
  it("line=N ayrıntılarını satır numarasına eşler", () => {
    const map = splitErrorDetails(["line=2: Plaka bulunamadı", "line=3: 34ABC", "genel"]);
    expect(map.get(2)).toBe("Plaka bulunamadı");
    expect(map.get(3)).toBe("34ABC");
    expect(map.size).toBe(2);
  });
});
