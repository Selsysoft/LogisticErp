import { describe, expect, it } from "vitest";

import { TRIP_REPORTS } from "./reportDefs";
import { cellText } from "./ShipmentReportView";

describe("P9-B9 kırılımlı kârlılık sütunları", () => {
  const def = TRIP_REPORTS.find((item) => item.id === "profitTonnage");
  const status = (value: string) => value;

  it("yeni kırılımları ve km başına yakıt sütununu tanımlar", () => {
    expect(def?.groups).toEqual(
      expect.arrayContaining(["TONNAGE_CLASS", "PICKUP_POINT", "DELIVERY_POINT"]),
    );
    expect(def?.columns.map((column) => column.id)).toEqual(
      expect.arrayContaining(["fuelLiters", "fuelKm", "fuelLitersPerKm"]),
    );
  });

  it("L/km'yi üç ondalıkla, boş değeri çizgiyle yazar", () => {
    const column = def!.columns.find((item) => item.id === "fuelLitersPerKm")!;
    expect(cellText(column, 0.3, status)).toBe("0,3");
    expect(cellText(column, 0.3333, status)).toBe("0,333");
    expect(cellText(column, null, status)).toBe("—");
  });
});
