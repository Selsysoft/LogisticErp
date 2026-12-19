// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter, Route, Routes } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string };
const calls: Call[] = [];
let items: { id: string; readAt: string | null; [k: string]: unknown }[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path.startsWith("/notifications/inbox?"))
        return { content: items, totalElements: items.length };
      if (path === "/notifications/push/config") return { enabled: false, publicKey: null };
      throw new Error(`yanıt yok ${path}`);
    },
    apiRequest: async (method: string, path: string) => {
      calls.push({ method, path });
      if (path.endsWith("/read-all"))
        items = items.map((i) => ({ ...i, readAt: "2026-12-19T10:00:00Z" }));
      return undefined;
    },
  };
});

import "../../i18n";
import { DriverNotificationsPage } from "./DriverNotificationsPage";

const BASE = {
  kind: "ADVANCE_DECISION",
  body: "Ret gerekçesi: Belge eksik",
  refType: "DRIVER_ADVANCE",
  refId: "r1",
  urgent: false,
  createdAt: "2026-12-19T09:00:00Z",
};

function renderPage() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={["/driver/notifications"]}>
        <Routes>
          <Route path="/driver/notifications" element={<DriverNotificationsPage />} />
          <Route path="/hesabim/avanslar" element={<p>Avanslarım ekranı</p>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  items = [
    {
      ...BASE,
      id: "n1",
      title: "Avans talebiniz reddedildi: AV-1",
      link: "/hesabim/avanslar",
      readAt: null,
    },
    {
      ...BASE,
      id: "n2",
      title: "Avansınız ödendi: AV-0",
      link: null,
      body: null,
      readAt: "2026-12-18T09:00:00Z",
    },
  ];
});

afterEach(cleanup);

describe("Bildirimler ekranı (SFR-F02-006)", { timeout: 30_000 }, () => {
  it("dokunulan bildirim okunur ve bağlantısına gider", async () => {
    renderPage();
    fireEvent.click(await screen.findByText("Avans talebiniz reddedildi: AV-1"));
    await waitFor(() =>
      expect(calls).toContainEqual({ method: "POST", path: "/notifications/inbox/n1/read" }),
    );
    expect(await screen.findByText("Avanslarım ekranı")).toBeTruthy();
  });

  it("tümünü okundu sayar; push sunucuda kapalıysa aç düğmesi görünmez", async () => {
    renderPage();
    fireEvent.click(await screen.findByRole("button", { name: "Tümünü okundu say" }));
    await waitFor(() =>
      expect(calls).toContainEqual({ method: "POST", path: "/notifications/inbox/read-all" }),
    );
    await waitFor(() =>
      expect(screen.queryByRole("button", { name: "Tümünü okundu say" })).toBeNull(),
    );
    expect(screen.queryByRole("button", { name: "Bildirimleri aç" })).toBeNull();
  });
});
