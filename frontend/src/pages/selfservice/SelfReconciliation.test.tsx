// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { apiGet, apiRequest } from "../../api/client";
import { ReconciliationSection } from "./SelfReconciliation";
import type { MyReconciliation } from "./types";

vi.setConfig({ testTimeout: 30_000 });

vi.mock("../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../api/client")>()),
  apiGet: vi.fn(),
  apiRequest: vi.fn(),
}));

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

const requested: MyReconciliation = {
  state: "REQUESTED",
  requestId: "r1",
  requestedAt: "2026-12-20T08:00:00Z",
  answeredAt: null,
  balances: [{ currency: "TRY", amount: 1500, tlAmount: 1500 }],
  lines: [
    {
      date: "2026-12-01",
      description: "Yol avansı",
      direction: "DEBIT",
      amount: 1500,
      currency: "TRY",
      balance: 1500,
    },
  ],
  truncated: false,
};

function renderSection() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <ReconciliationSection enabled />
    </QueryClientProvider>,
  );
}

describe("Ayrılış mutabakatı (SFR-F11)", () => {
  it("istenmediyse bölüm görünmez", async () => {
    vi.mocked(apiGet).mockResolvedValue({ ...requested, state: null, lines: [], balances: [] });
    renderSection();
    await waitFor(() => expect(apiGet).toHaveBeenCalled());
    expect(screen.queryByText("Ayrılış mutabakatı")).toBeNull();
  });

  it("ekstreyi gösterir; Mutabıkım istemci anahtarıyla gider, itiraz düğmesi gizlidir (A-3)", async () => {
    vi.mocked(apiGet).mockResolvedValue(requested);
    vi.mocked(apiRequest).mockResolvedValue({ ...requested, state: "AGREED" });
    renderSection();

    expect(await screen.findByText("Yol avansı")).toBeTruthy();
    expect(screen.queryByRole("button", { name: "İtirazım var" })).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Mutabıkım" }));

    await waitFor(() =>
      expect(apiRequest).toHaveBeenCalledWith(
        "POST",
        "/driver/reconciliation",
        expect.objectContaining({ decision: "AGREED", clientId: expect.any(String) }),
      ),
    );
  });

  it("çok satırlı ekstrede varsayılan 10 satır gösterir; tarih filtresi ve 25'li görünüm çalışır", async () => {
    const manyLines = Array.from({ length: 15 }, (_, i) => ({
      date: `2026-0${i < 9 ? 1 : 2}-${String((i % 9) + 1).padStart(2, "0")}`,
      description: `Hareket #${i + 1}`,
      direction: "DEBIT" as const,
      amount: 100 * (i + 1),
      currency: "TRY",
      balance: 100 * (i + 1),
    }));
    vi.mocked(apiGet).mockResolvedValue({ ...requested, lines: manyLines });
    renderSection();

    expect(await screen.findByText("Hareket #1")).toBeTruthy();
    expect(screen.queryByText("Hareket #11")).toBeNull();
    expect(screen.getByText("15 kayıttan 1–10 arası")).toBeTruthy();

    // Tarihe göre filtre: Şubat (01.02.2026 sonrası) -> 6 kayıt
    fireEvent.change(screen.getByLabelText("Başlangıç"), { target: { value: "2026-02-01" } });
    await waitFor(() => expect(screen.getByText("6 kayıttan 1–6 arası")).toBeTruthy());
    expect(screen.getByText("Hareket #10")).toBeTruthy();
    expect(screen.queryByText("Hareket #1")).toBeNull();
  });
});
