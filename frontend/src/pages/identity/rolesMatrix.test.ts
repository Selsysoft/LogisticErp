import { describe, expect, it } from "vitest";
import { groupPermissions } from "./RolesPage";

const PERMISSIONS = [
  { code: "USER_VIEW", module: "identity" },
  { code: "FINANCE_VIEW", module: "finance" },
  { code: "AUDIT_VIEW", module: "identity" },
  { code: "FLEET_VIEW", module: "fleet" },
];
const LABELS: Record<string, string> = {
  USER_VIEW: "Kullanıcıları görme",
  FINANCE_VIEW: "Finansı görme",
  AUDIT_VIEW: "Denetim günlüğü",
  FLEET_VIEW: "Filoyu görme",
};
const MODULES: Record<string, string> = { identity: "Kullanıcı", finance: "Finans", fleet: "Filo" };
const group = (term: string) =>
  groupPermissions(
    PERMISSIONS,
    (p) => LABELS[p.code],
    (m) => MODULES[m],
    term,
  ).map((g) => [g.module, g.permissions.map((p) => p.code)]);

describe("groupPermissions", () => {
  it("modül sırası ilk görünüşe göre, izinler modül altında", () => {
    expect(group("")).toEqual([
      ["identity", ["USER_VIEW", "AUDIT_VIEW"]],
      ["finance", ["FINANCE_VIEW"]],
      ["fleet", ["FLEET_VIEW"]],
    ]);
  });

  it("arama izin adı, kodu ve modül adında; Türkçe harf duyarsız; boş grup çıkmaz", () => {
    expect(group("DENETİM")).toEqual([["identity", ["AUDIT_VIEW"]]]);
    expect(group("filo")).toEqual([["fleet", ["FLEET_VIEW"]]]);
    expect(group("finance_view")).toEqual([["finance", ["FINANCE_VIEW"]]]);
    expect(group("yok")).toEqual([]);
  });
});
