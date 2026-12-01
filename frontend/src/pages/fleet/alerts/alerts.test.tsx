// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

configure({ asyncUtilTimeout: 5000 });

const calls: string[] = [];
let summary = { overdue: 2, critical: 1, missing: 4, upcoming: 7, badgeCount: 3 };

function item(
  key: string,
  severity: string,
  code: string,
  subjectType: string,
  subjectId: string,
  subjectName: string,
  extra: Record<string, unknown>,
) {
  return {
    key,
    category: "VEHICLE_DOCUMENT",
    severity,
    subjectType,
    subjectId,
    subjectName,
    code,
    label: null,
    dueDate: null,
    daysLeft: null,
    dueKm: null,
    kmLeft: null,
    branchId: null,
    ...extra,
  };
}

const GROUPS = [
  {
    subjectType: "VEHICLE",
    subjectId: "v1",
    subjectName: "34ABC01",
    worstSeverity: "OVERDUE",
    items: [
      item("k1", "OVERDUE", "INSPECTION", "VEHICLE", "v1", "34ABC01", { daysLeft: -3 }),
      item("k2", "UPCOMING", "MTV", "VEHICLE", "v1", "34ABC01", { daysLeft: 20 }),
      item("k3", "MISSING", "K_CERTIFICATE", "VEHICLE", "v1", "34ABC01", {}),
    ],
  },
  {
    subjectType: "ASSET",
    subjectId: "a1",
    subjectName: "El telsizi",
    worstSeverity: "CRITICAL",
    items: [item("k4", "CRITICAL", "ASSET_END_DATE", "ASSET", "a1", "El telsizi", { daysLeft: 5 })],
  },
];

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push(path);
      if (path.startsWith("/alerts/summary")) return summary;
      if (path.startsWith("/alerts/facets"))
        return [
          {
            field: "severity",
            values: [{ value: "OVERDUE", label: "OVERDUE", count: 1 }],
            truncated: false,
          },
        ];
      if (path.startsWith("/alerts")) return { groups: GROUPS, itemCount: 4 };
      if (path.startsWith("/organization/branches")) {
        return { content: [], page: 0, size: 20, totalElements: 0, totalPages: 0 };
      }
      throw new Error(`beklenmeyen istek ${path}`);
    },
  };
});

import "../../../i18n";
import { AlertBell } from "./AlertBell";
import { AlertBadge } from "./AlertParts";
import { AlertsPage } from "./AlertsPage";
import { SortIssueToggle, useIssueSort } from "./SortIssueToggle";

function Location() {
  return <div data-testid="adres">{useLocation().search}</div>;
}

function renderAt(ui: ReactNode, url = "/") {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <Routes>
          <Route path="*" element={ui} />
        </Routes>
        <Location />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  summary = { overdue: 2, critical: 1, missing: 4, upcoming: 7, badgeCount: 3 };
});
afterEach(cleanup);

describe("AlertBell", { timeout: 30_000 }, () => {
  it("rozet sayısı badgeCount (eksik ve yaklaşan hariç); aria-label ve canlı bölge", async () => {
    renderAt(<AlertBell />);
    expect(await screen.findByRole("button", { name: "3 gecikmiş/kritik uyarı" })).toBeTruthy();
    await waitFor(() =>
      expect(screen.getByRole("status").textContent).toBe("3 gecikmiş/kritik uyarı"),
    );
  });

  it("0 ise rozet gizli ve etiket nötr", async () => {
    summary = { overdue: 0, critical: 0, missing: 2, upcoming: 1, badgeCount: 0 };
    renderAt(<AlertBell />);
    const bell = await screen.findByRole("button", { name: "Gecikmiş ya da kritik uyarı yok" });
    await waitFor(() => expect(calls.some((c) => c.startsWith("/alerts/summary"))).toBe(true));
    expect(bell.querySelector(".MuiBadge-invisible")).not.toBeNull();
    expect(screen.getByRole("status").textContent).toBe("");
  });

  it("çekmece varlık bazlı gruplar; varsayılan süzgeç yaklaşansız; anahtar hepsini ister", async () => {
    renderAt(<AlertBell />);
    fireEvent.click(await screen.findByRole("button", { name: "3 gecikmiş/kritik uyarı" }));
    expect(await screen.findByText("34ABC01")).toBeTruthy();
    expect(screen.getByText("El telsizi")).toBeTruthy();
    expect(screen.getByText(/3 uyarı/)).toBeTruthy();
    expect(calls).toContain("/alerts?severity=OVERDUE&severity=CRITICAL&severity=MISSING");

    fireEvent.click(screen.getByRole("button", { name: "34ABC01 kalemlerini aç/kapat" }));
    const link = screen.getByRole("link", { name: "Muayene" });
    expect(link.getAttribute("href")).toBe("/fleet/vehicles/v1");

    fireEvent.click(screen.getByRole("checkbox", { name: "Yaklaşanları da göster" }));
    await waitFor(() => expect(calls).toContain("/alerts"));
  });
});

describe("AlertBadge", () => {
  it("seviye metni + adet; aria-label seviye ve adedi söyler; çipte simge var", () => {
    renderAt(<AlertBadge severity="MISSING" count={2} name="34ABC01" detail="K belgesi" />);
    const badge = screen.getByRole("link", { name: "Eksik: 2 uyarı" });
    expect(badge.textContent).toContain("Eksik · 2");
    expect(badge.getAttribute("data-severity")).toBe("MISSING");
    expect(badge.querySelector("svg")).not.toBeNull();
    expect(badge.getAttribute("href")).toBe("/fleet/alerts?ara=34ABC01");
  });
});

function Probe() {
  const { sort } = useIssueSort("plate");
  return <div data-testid="sort">{sort}</div>;
}

describe("SortIssueToggle", () => {
  it("adrese sira=sorun yazar, sort=issue verir, bilgi metni çıkar; tekrar basınca kalkar", () => {
    renderAt(
      <>
        <SortIssueToggle />
        <Probe />
      </>,
    );
    expect(screen.getByTestId("sort").textContent).toBe("plate");
    const button = screen.getByRole("button", { name: "Sorunluları öne getir" });
    fireEvent.click(button);
    expect(screen.getByTestId("adres").textContent).toContain("sira=sorun");
    expect(screen.getByTestId("sort").textContent).toBe("issue");
    expect(button.getAttribute("aria-pressed")).toBe("true");
    expect(screen.getByRole("note")).toBeTruthy();
    fireEvent.click(button);
    expect(screen.getByTestId("adres").textContent).not.toContain("sira");
    expect(screen.queryByRole("note")).toBeNull();
  });
});

describe("AlertsPage", { timeout: 30_000 }, () => {
  it("gruplu liste, süzgeç çubuğu; arama q, seviye süzgeci severity olarak gider", async () => {
    renderAt(<AlertsPage />, "/fleet/alerts?ara=34&seviye=OVERDUE");
    expect(await screen.findByText("34ABC01")).toBeTruthy();
    expect(screen.getByText("4 kalem")).toBeTruthy();
    expect(screen.getByTestId("facet-filter-bar")).toBeTruthy();
    expect(calls).toContain("/alerts?severity=OVERDUE&q=34");
    await waitFor(() => expect(calls.some((c) => c.startsWith("/alerts/facets"))).toBe(true));
  });
});
