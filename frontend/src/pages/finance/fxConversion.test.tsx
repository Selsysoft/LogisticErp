// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown; headers?: Record<string, string> };
const calls: Call[] = [];
const gets: string[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      gets.push(path);
      if (path.startsWith("/finance/exchange-rates/daily")) {
        return {
          effectiveRate: path.includes("currency=USD") ? 34 : null,
          effectiveSource: "TCMB",
        };
      }
      if (path === "/finance/settlements/s1") {
        return {
          item: { money: { amount: "1000.00", currency: "TRY" } },
          allocations: [
            {
              id: "a1",
              active: true,
              targetNumber: "F-1",
              dueDate: "2026-11-01",
              money: { amount: "600.00", currency: "TRY" },
            },
            {
              id: "a2",
              active: false,
              targetNumber: "F-2",
              dueDate: null,
              money: { amount: "50.00", currency: "TRY" },
            },
          ],
        };
      }
      throw new Error(path);
    },
    apiRequest: async (
      method: string,
      path: string,
      body?: unknown,
      headers?: Record<string, string>,
    ) => {
      calls.push({ method, path, body, headers });
      return { id: "fx1" };
    },
  };
});

import "../../i18n";
import { FxConversionDialog } from "./FxConversionDialog";
import {
  conversionPreview,
  convertibleCurrencies,
  createFxConversion,
  defaultConversionAmount,
  fxConversionBody,
  fxConversionCreatePath,
  fxConversionReversePath,
  isFxConversionLine,
  reverseFxConversion,
  suggestConversionRate,
} from "./fxConversionApi";
import { CollectionResultDialog } from "./CollectionResultDialog";
import { settlementCreatePath } from "./settlementApi";
import type { Balance, StatementLine } from "./types";

function balance(currency: string, value: number): Balance {
  return { currency, balance: value } as Balance;
}

beforeEach(() => {
  calls.length = 0;
  gets.length = 0;
});

afterEach(() => cleanup());

describe("fxConversionApi", () => {
  it("yollar ve ekstre satırı tanıma", () => {
    expect(fxConversionCreatePath("a 1")).toBe("/finance/accounts/a%201/fx-conversions");
    expect(fxConversionReversePath("x")).toBe("/finance/fx-conversions/x/reverse");
    const line = { sourceType: "FX_CONVERSION_OUT", reversal: false } as StatementLine;
    expect(isFxConversionLine(line)).toBe(true);
    expect(isFxConversionLine({ ...line, reversal: true })).toBe(false);
    expect(isFxConversionLine({ ...line, sourceType: "MANUAL" })).toBe(false);
  });

  it("çevrilebilir dövizler ve varsayılan tutar", () => {
    const balances = [balance("USD", 1000), balance("TRY", 0), balance("EUR", -250.456)];
    expect(convertibleCurrencies(balances)).toEqual(["EUR", "USD"]);
    expect(convertibleCurrencies(undefined)).toEqual([]);
    expect(defaultConversionAmount(balances, "EUR")).toBe("250.46");
    expect(defaultConversionAmount(balances, "TRY")).toBe("");
    expect(defaultConversionAmount(undefined, "USD")).toBe("");
  });

  it("gövde boş isteğe bağlı alanları null yapar; istekler anahtarla gider", async () => {
    const values = {
      branchId: "b1",
      date: "2026-11-26",
      fromCurrency: "USD",
      toCurrency: "TRY",
      amount: "1000",
      rate: "34",
      tlRate: "",
      description: "",
    };
    expect(fxConversionBody(values)).toMatchObject({ tlRate: null, description: null });
    await createFxConversion("a1", values, "K1");
    await reverseFxConversion("fx1", { date: "2026-11-26" });
    expect(calls[0]).toMatchObject({
      method: "POST",
      path: "/finance/accounts/a1/fx-conversions",
      headers: { "Idempotency-Key": "K1" },
    });
    expect(calls[1]).toMatchObject({
      path: "/finance/fx-conversions/fx1/reverse",
      body: { date: "2026-11-26", reason: null },
    });
  });

  it("carili tahsilat otomatik eşleştirmeyle gönderilir", () => {
    expect(settlementCreatePath("COLLECTION", "a1")).toBe("/finance/collections?autoAllocate=true");
    expect(settlementCreatePath("COLLECTION", null)).toBe("/finance/collections");
    expect(settlementCreatePath("PAYMENT", "a1")).toBe("/finance/payments");
  });
});

describe("FxConversionDialog", () => {
  it("döviz bakiyesini önerir ve kurla gönderir", async () => {
    const onSaved = vi.fn();
    render(
      <QueryClientProvider client={new QueryClient()}>
        <FxConversionDialog
          accountId="a1"
          balances={[balance("USD", 1000)]}
          idempotencyKey="K9"
          branchOptions={[{ value: "b1", label: "Merkez" }]}
          defaultBranchId="b1"
          currencies={["TRY", "USD"]}
          onClose={() => undefined}
          onSaved={onSaved}
        />
      </QueryClientProvider>,
    );
    expect(await screen.findByRole("dialog", { name: "Döviz bakiyesi çevir" })).toBeTruthy();
    expect((screen.getByLabelText(/Çevrilecek tutar/) as HTMLInputElement).value).toBe("1000");
    fireEvent.change(screen.getByLabelText(/^Kur/), { target: { value: "34" } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(onSaved).toHaveBeenCalled());
    expect(calls[0]).toMatchObject({
      path: "/finance/accounts/a1/fx-conversions",
      headers: { "Idempotency-Key": "K9" },
      body: { branchId: "b1", fromCurrency: "USD", toCurrency: "TRY", amount: "1000", rate: "34" },
    });
  });
});

describe("kur önerisi ve önizleme", () => {
  it("günlük kurlardan çapraz kur türetir", () => {
    expect(suggestConversionRate("USD", "TRY", 34, null)).toBe(34);
    expect(suggestConversionRate("TRY", "USD", null, 34)).toBeCloseTo(0.029412, 6);
    expect(suggestConversionRate("USD", "EUR", 34, 40)).toBe(0.85);
    expect(suggestConversionRate("USD", "EUR", 34, null)).toBeNull();
    expect(suggestConversionRate("USD", "USD", 34, 34)).toBeNull();
    expect(suggestConversionRate("", "TRY", 1, 1)).toBeNull();
  });

  it("alacak ve borç bakiyesi için eski/yeni bakiye", () => {
    const rec = [balance("USD", 1000), balance("TRY", 500)];
    expect(conversionPreview(rec, "USD", "TRY", "400", "34")).toEqual({
      fromOld: 1000,
      fromNew: 600,
      toOld: 500,
      toNew: 14100,
    });
    const debt = [balance("USD", -1000)];
    expect(conversionPreview(debt, "USD", "TRY", "1000", "34")).toMatchObject({
      fromNew: 0,
      toNew: -34000,
    });
    expect(conversionPreview(rec, "USD", "TRY", "", "34")).toBeNull();
    expect(conversionPreview(rec, "USD", "TRY", "400", "0")).toBeNull();
  });

  it("binlik ayraçlı ve virgüllü girişte önizleme kaybolmaz", () => {
    const rec = [balance("USD", 5000), balance("TRY", 0)];
    expect(conversionPreview(rec, "USD", "TRY", "1.234,56", "34,5")).toMatchObject({
      fromNew: 3765.44,
    });
  });
});

describe("FxConversionDialog öneri", () => {
  it("günlük kuru kura yazar, önizleme gösterir; elle kur korunur", async () => {
    render(
      <QueryClientProvider
        client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
      >
        <FxConversionDialog
          accountId="a1"
          balances={[balance("USD", 1000)]}
          idempotencyKey="K1"
          branchOptions={[{ value: "b1", label: "Merkez" }]}
          defaultBranchId="b1"
          currencies={["TRY", "USD"]}
          onClose={() => undefined}
          onSaved={() => undefined}
        />
      </QueryClientProvider>,
    );
    const rate = (await screen.findByLabelText(/^Kur/)) as HTMLInputElement;
    await waitFor(() => expect(rate.value).toBe("34"));
    expect((await screen.findByTestId("fx-preview")).textContent).toContain("TRY bakiyesi");
    expect(screen.getByText(/Günlük kurdan önerilen kur/)).toBeTruthy();
    fireEvent.change(rate, { target: { value: "35" } });
    await waitFor(() => expect(screen.getByTestId("fx-preview").textContent).toContain("35.000"));
    expect(rate.value).toBe("35");
  });
});

describe("CollectionResultDialog", () => {
  it("geçerli eşleşmeleri ve dağıtılmayan kalanı gösterir", async () => {
    const onClose = vi.fn();
    render(
      <QueryClientProvider
        client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
      >
        <CollectionResultDialog settlementId="s1" onClose={onClose} />
      </QueryClientProvider>,
    );
    expect(await screen.findByText("F-1")).toBeTruthy();
    expect(screen.queryByText("F-2")).toBeNull();
    expect(screen.getByText(/Faturaya dağıtılmayan kalan: 400/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Tamam" }));
    expect(onClose).toHaveBeenCalled();
  });
});
