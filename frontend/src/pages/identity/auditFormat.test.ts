import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import audit from "../../locales/tr/audit";
import { auditTargetRoute, describeTarget, maskIds, shortId } from "./auditFormat";

const UUID = "3842b010-1c2d-4e5f-8a9b-0c1d2e3f4a5b";

describe("describeTarget", () => {
  it("TÜR:uuid → tür + kısa kimlik", () => {
    expect(describeTarget(`ACCOUNT:${UUID}`, "ACCOUNT_UPDATED")).toEqual({
      type: "ACCOUNT",
      id: UUID,
      text: null,
    });
  });

  it("çıplak uuid → türü olay adından çıkarır (yoksa tür yok)", () => {
    expect(describeTarget(UUID, "SHIPMENT_STATUS_CHANGED")).toEqual({
      type: "SHIPMENT",
      id: UUID,
      text: null,
    });
    expect(describeTarget(UUID, "BRANCH_GROUP_UPDATED").type).toBe("BRANCH_GROUP");
    expect(describeTarget(UUID, "LOGIN_SUCCESS")).toEqual({ type: null, id: UUID, text: null });
  });

  it("tek başına tür kodu (FLEET_SETTINGS) tür olarak okunur", () => {
    expect(describeTarget("FLEET_SETTINGS", "FLEET_SETTINGS_UPDATED")).toEqual({
      type: "FLEET_SETTINGS",
      id: null,
      text: null,
    });
  });

  it("e-posta, yol ve kimliksiz önek düz metin kalır", () => {
    expect(describeTarget("ali@example.com", "PASSWORD_RESET_REQUESTED").text).toBe(
      "ali@example.com",
    );
    expect(describeTarget("/api/v1/finance/funds", "ACCESS_DENIED").text).toBe(
      "/api/v1/finance/funds",
    );
    expect(describeTarget("LIMITED:2", "USER_BRANCH_SCOPE_CHANGED").text).toBe("LIMITED:2");
    expect(describeTarget(null, "LOGOUT")).toEqual({ type: null, id: null, text: null });
  });
});

describe("maskIds", () => {
  it("UUID'leri kısa kimliğe çevirir, diğer metne dokunmaz", () => {
    expect(maskIds(`new=${UUID}, date=2026-11-21`)).toBe("new=#3842b010, date=2026-11-21");
    expect(maskIds(null)).toBe("");
    expect(shortId(UUID)).toBe("#3842b010");
  });
});

describe("auditTargetRoute", () => {
  it("cari ve banka/kasa hedefleri kendi sayfasına gider", () => {
    expect(auditTargetRoute("ACCOUNT", UUID)).toBe(`/finance/accounts/${UUID}`);
    expect(auditTargetRoute("FUND", UUID)).toBe(`/finance/funds/${UUID}`);
    expect(auditTargetRoute("SETTLEMENT", UUID)).toBeNull();
    expect(auditTargetRoute(null, UUID)).toBeNull();
  });
});

describe("denetim olayı çevirileri", () => {
  it("sunucudaki her AuditEvent için Türkçe etiket var", () => {
    const source = readFileSync(
      resolve(
        __dirname,
        "../../../../backend/src/main/java/org/ece/blackrose/identity/domain/AuditEvent.java",
      ),
      "utf-8",
    );
    const body = source.slice(source.indexOf("{") + 1, source.lastIndexOf("}"));
    const names = body
      .replace(/\/\*\*[\s\S]*?\*\//g, "")
      .split(/[,\s]+/)
      .filter((word) => /^[A-Z][A-Z0-9_]+$/.test(word));
    expect(names.length).toBeGreaterThan(100);
    const missing = names.filter((name) => !(name in audit.events));
    expect(missing).toEqual([]);
  });
});
