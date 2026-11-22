import { describe, expect, it } from "vitest";
import { driverStates, isMonth, monthLabel, recentMonths } from "./driverList";
import { Driver } from "./types";

const base = {
  id: "d1",
  code: "S1",
  fullName: "Ali",
  phone: null,
  licenseClass: null,
  status: "ACTIVE",
  accountId: "a1",
  branchId: "b1",
  hireDate: null,
  nationality: null,
  nationalIdMasked: null,
  hasAddress: false,
  missingDocumentTypes: [],
} satisfies Driver;

describe("driverStates (P4b-F2 çipleri)", () => {
  it("durum ve işaretler birlikte; ayrılmış sürücüde durum yok", () => {
    expect(driverStates({ ...base, activity: "AVAILABLE" })).toEqual(["AVAILABLE"]);
    expect(
      driverStates({
        ...base,
        activity: "ON_TRIP",
        missingDocumentTypes: ["SGK"],
        pendingLeaveRequests: 1,
      }),
    ).toEqual(["ON_TRIP", "DOCS_MISSING", "PENDING"]);
    expect(driverStates({ ...base, status: "LEFT", activity: null })).toEqual([]);
  });

  it("uyum belgesi sorunu da belge eksik sayılır; her talep türü bekleyen sayılır", () => {
    expect(driverStates({ ...base, activity: "ON_LEAVE" }, ["EXPIRED:SRC"])).toEqual([
      "ON_LEAVE",
      "DOCS_MISSING",
    ]);
    expect(driverStates({ ...base, pendingAdvanceRequests: 2 })).toEqual(["PENDING"]);
    expect(driverStates({ ...base, pendingExpenseApprovals: 1 })).toEqual(["PENDING"]);
  });
});

describe("ay seçimi", () => {
  it("geçerli ay biçimi", () => {
    expect(isMonth("2026-11")).toBe(true);
    expect(isMonth("2026-13")).toBe(false);
    expect(isMonth("2026-1")).toBe(false);
    expect(isMonth(null)).toBe(false);
  });

  it("geriye 12 ay, yıl geçişiyle", () => {
    const months = recentMonths("2026-02", 4);
    expect(months).toEqual(["2026-02", "2026-01", "2025-12", "2025-11"]);
    expect(recentMonths("2026-11")).toHaveLength(12);
  });

  it("Türkçe ay adı", () => {
    expect(monthLabel("2026-11")).toBe("Kasım 2026");
    expect(monthLabel("2026-08")).toBe("Ağustos 2026");
  });
});
