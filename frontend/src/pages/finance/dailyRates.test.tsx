// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let override: number | null = null;

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  const handle = async (call: Call) => {
    calls.push(call);
    return respond(call);
  };
  return {
    ...original,
    apiGet: (path: string) => handle({ method: "GET", path }),
    apiRequest: (method: string, path: string, body?: unknown) => handle({ method, path, body }),
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { DailyRateNotice } from "./DailyRateNotice";
import { DailyRatesPage } from "./DailyRatesPage";
import { parseRate, tryEquivalent } from "./dailyRateApi";
// Sayfa bugünün kurunu yazar; kur notu aynı günü okumalı (sabit tarih gün değişince kırılırdı).
import { today } from "./common";

function daily() {
  return {
    date: "2026-11-22",
    currency: "USD",
    tcmbRate: 34.5,
    tcmbRateDate: "2026-11-21",
    overrideRate: override,
    effectiveRate: override ?? 34.5,
    effectiveSource: override ? "DAILY_OVERRIDE" : "TCMB",
    setBy: override ? "ali@acme.test" : null,
    setAt: override ? "2026-11-22T09:30:00Z" : null,
  };
}

function respond(call: Call): unknown {
  if (call.path === "/finance/currencies") {
    return [
      { code: "TRY", name: "TL" },
      { code: "USD", name: "Dolar" },
    ];
  }
  if (call.method === "PUT") {
    override = Number((call.body as { rate: string }).rate);
    return daily();
  }
  if (call.path.startsWith("/finance/exchange-rates/daily")) return daily();
  return {};
}

function renderWith(permissions: string[], extra?: ReactNode) {
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions,
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
    },
  });
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter>
        <DailyRatesPage />
        {extra}
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  override = null;
});
afterEach(cleanup);

describe("Günlük kur (P5-F3)", { timeout: 30_000 }, () => {
  it("FINANCE_MANAGE yoksa salt okunur: elle kur alanı çizilmez", async () => {
    override = 35;
    renderWith(["FINANCE_VIEW"]);
    await screen.findByText("ali@acme.test");
    expect(screen.queryByLabelText(/Elle kur/)).toBeNull();
    expect(screen.getByText(/finans yönetimi yetkisi/)).toBeTruthy();
  });

  it("elle kur kaydedilince PUT gider ve gider formunun kur notu o kuru önerir", async () => {
    renderWith(
      ["FINANCE_VIEW", "FINANCE_MANAGE"],
      <DailyRateNotice date={today()} currency="USD" amount="100" enteredRate="" />,
    );
    await screen.findByText(/Günün kuru: 34,50/);
    expect(screen.getByText(/100,00 USD × 34,50 = 3\.450,00 TL/)).toBeTruthy();
    fireEvent.change(await screen.findByLabelText("Elle kur USD"), { target: { value: "36,25" } });
    fireEvent.click(screen.getByRole("button", { name: /USD Elle kuru kaydet/ }));
    await waitFor(() =>
      expect(
        calls.some((c) => c.method === "PUT" && (c.body as { rate: string }).rate === "36.25"),
      ).toBe(true),
    );
    await screen.findByText(/Günün kuru: 36,25 \(elle günlük kur\)/);
    expect(screen.getByText(/100,00 USD × 36,25 = 3\.625,00 TL/)).toBeTruthy();
  });

  it("geçersiz kur hata gösterir ve istek göndermez", async () => {
    renderWith(["FINANCE_MANAGE"]);
    fireEvent.change(await screen.findByLabelText("Elle kur USD"), { target: { value: "abc" } });
    await screen.findByText("Kur sıfırdan büyük bir sayı olmalı.");
    fireEvent.click(screen.getByRole("button", { name: /USD Elle kuru kaydet/ }));
    expect(calls.some((c) => c.method === "PUT")).toBe(false);
  });

  it("kur yardımcıları", () => {
    expect(parseRate("1,5")).toBe(1.5);
    expect(parseRate("0")).toBeNull();
    expect(parseRate("")).toBeNull();
    expect(tryEquivalent("10", "TRY", "", null)).toEqual({ rate: 1, tl: 10 });
    expect(tryEquivalent("10", "USD", "30", 34)).toEqual({ rate: 30, tl: 300 });
    expect(tryEquivalent("10", "USD", "", null)).toEqual({ rate: null, tl: null });
  });
});
