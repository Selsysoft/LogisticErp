// @vitest-environment jsdom
import { cleanup, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import "../../i18n";
import { RiskLimitNotice } from "./RiskLimitNotice";
import { exceededCheck, hasRiskNotice, riskPath, type RiskLimitSummary } from "./riskLimitApi";

afterEach(cleanup);

const base: RiskLimitSummary = {
  accountId: "a1",
  companyId: "co1",
  currency: "TRY",
  amount: 500,
  limited: true,
  exceeded: false,
  rateMissing: false,
  missingCurrencies: [],
  checks: [],
  approvalId: null,
};

const exceededCheckRow = {
  scope: "TOTAL" as const,
  companyId: null,
  limit: 1000,
  currentBalance: 900,
  projected: 1400,
  excess: 400,
  exceeded: true,
};

describe("Risk limiti uyarısı (K7)", () => {
  it("limit yoksa hiçbir şey çizmez", () => {
    const { container } = render(<RiskLimitNotice summary={{ ...base, limited: false }} />);
    expect(container.firstChild).toBeNull();
  });

  it("limit var ama aşım ve kur sorunu yoksa hiçbir şey çizmez", () => {
    const { container } = render(<RiskLimitNotice summary={base} />);
    expect(container.firstChild).toBeNull();
    expect(render(<RiskLimitNotice summary={null} />).container.firstChild).toBeNull();
  });

  it("aşımda limit, bakiye ve aşım tutarıyla uyarı gösterir", () => {
    render(<RiskLimitNotice summary={{ ...base, exceeded: true, checks: [exceededCheckRow] }} />);
    const alert = screen.getByRole("alert");
    expect(alert.textContent).toContain("Risk limiti aşılıyor");
    expect(alert.textContent).toContain("1.000,00 TRY");
    expect(alert.textContent).toContain("1.400,00 TRY");
    expect(alert.textContent).toContain("400,00 TRY");
    expect(alert.textContent).toContain("yönetici onayına düşer");
  });

  it("tutarlar gizliyse (FINANCIAL_VIEW yok) tutarsız metne düşer", () => {
    render(
      <RiskLimitNotice
        summary={{
          ...base,
          amount: null,
          exceeded: true,
          checks: [
            {
              ...exceededCheckRow,
              limit: null,
              projected: null,
              excess: null,
              currentBalance: null,
            },
          ],
        }}
      />,
    );
    expect(screen.getByRole("alert").textContent).toBe(
      "Risk limiti aşılıyor — kayıt yapılır, yönetici onayına düşer.",
    );
  });

  it("kur yoksa bilgi kutusu gösterir", () => {
    render(
      <RiskLimitNotice summary={{ ...base, rateMissing: true, missingCurrencies: ["USD"] }} />,
    );
    expect(screen.queryByRole("alert")).toBeNull();
    expect(screen.getByRole("status").textContent).toContain("USD");
  });

  it("yardımcılar: aşım kapsamı seçimi, uyarı var mı ve istek yolu", () => {
    const company = { ...exceededCheckRow, scope: "COMPANY" as const, companyId: "co1" };
    expect(
      exceededCheck({ ...base, exceeded: true, checks: [exceededCheckRow, company] })?.scope,
    ).toBe("COMPANY");
    expect(hasRiskNotice(null)).toBe(false);
    expect(hasRiskNotice({ ...base, exceeded: true })).toBe(true);
    expect(hasRiskNotice({ ...base, limited: false, exceeded: true })).toBe(false);
    expect(riskPath("a 1", "co1", "250.5", "EUR")).toBe(
      "/finance/accounts/a%201/risk?companyId=co1&amount=250.5&currency=EUR",
    );
    expect(riskPath("a1", null, "", null)).toBe("/finance/accounts/a1/risk");
  });
});
