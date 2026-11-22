// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const calls: string[] = [];
let respond: (path: string) => unknown = () => undefined;

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push(path);
      return respond(path);
    },
  };
});

import "../../i18n";
import { AuditLogPage } from "./AuditLogPage";

const ACCOUNT = "3842b010-1c2d-4e5f-8a9b-0c1d2e3f4a5b";
const NEW_ID = "9f00aa11-2222-4333-8444-555566667777";

function renderPage(url: string) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[url]}>
        <AuditLogPage />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

const pageOf = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 50,
  totalElements: content.length,
  totalPages: 1,
});

beforeEach(() => {
  calls.length = 0;
});
afterEach(cleanup);

describe("AuditLogPage", () => {
  it("adresteki süzgeç sunucuya gider; olay ve hedef Türkçe, UUID kısaltılmış", async () => {
    respond = (path) => {
      if (path.startsWith("/identity/audit-logs/facets")) {
        return [
          {
            field: "eventType",
            values: [{ value: "ACCOUNT_UPDATED", label: "ACCOUNT_UPDATED", count: 3 }],
            truncated: false,
          },
          {
            field: "actor",
            values: [{ value: "ali@example.com", label: "ali@example.com", count: 3 }],
            truncated: false,
          },
        ];
      }
      return pageOf([
        {
          id: "1",
          eventType: "ACCOUNT_UPDATED",
          actorEmail: "ali@example.com",
          target: `ACCOUNT:${ACCOUNT}`,
          details: `replaces=${NEW_ID}`,
          ipAddress: "10.0.0.1",
          traceId: null,
          createdAt: "2026-11-21T10:00:00Z",
        },
        {
          id: "2",
          eventType: "LOGOUT",
          actorEmail: null,
          target: null,
          details: null,
          ipAddress: null,
          traceId: null,
          createdAt: "2026-11-21T09:00:00Z",
        },
      ]);
    };
    renderPage("/audit?olay=ACCOUNT_UPDATED&baslangic=2026-11-01&ara=limit");

    const link = await screen.findByRole("link", { name: "Cari #3842b010" });
    expect(link.getAttribute("href")).toBe(`/finance/accounts/${ACCOUNT}`);
    expect(screen.getAllByText("Cari güncellendi").length).toBeGreaterThan(0);
    expect(screen.getByText("Çıkış yapıldı")).toBeTruthy();
    expect(screen.getByText("Sistem")).toBeTruthy();
    expect(screen.getByText("replaces=#9f00aa11")).toBeTruthy();
    expect(document.body.textContent).not.toContain(ACCOUNT);
    expect(document.body.textContent).not.toContain("ACCOUNT_UPDATED");

    const list = calls.find((path) => path.startsWith("/identity/audit-logs?"));
    expect(list).toBe(
      "/identity/audit-logs?page=0&size=50&sort=createdAt,desc&eventType=ACCOUNT_UPDATED&from=2026-11-01&search=limit",
    );
    await waitFor(() =>
      expect(calls.some((path) => path.startsWith("/identity/audit-logs/facets?eventType="))).toBe(
        true,
      ),
    );
  });

  it("süzgeçsiz boş günlükte açıklama, süzgeçli boşta 'Süzgeci temizle'", async () => {
    respond = (path) => (path.includes("/facets") ? [] : pageOf([]));
    renderPage("/audit");
    expect(await screen.findByText("Kayıt yok.")).toBeTruthy();
    expect(screen.getByText(/kayıt altına alınır/)).toBeTruthy();
    cleanup();

    renderPage("/audit?ara=yok");
    expect(await screen.findByText("Süzgeçle eşleşen kayıt yok.")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Süzgeci temizle" })).toBeTruthy();
  });
});
