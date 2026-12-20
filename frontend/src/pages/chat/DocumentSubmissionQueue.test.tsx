// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import "../../i18n";
import { apiGet, apiRequest } from "../../api/client";
import { useAuthStore } from "../../auth/authStore";
import type { DocumentSubmissionResponse } from "../selfservice/types";
import { DocumentSubmissionQueue } from "./DocumentSubmissionQueue";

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

function login(permissions: string[]) {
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
      companies: [],
    },
  });
}

const license: DocumentSubmissionResponse = {
  id: "s1",
  driverId: "d1",
  driverName: "Ali Şoför",
  source: "COMPLIANCE",
  code: "LICENSE",
  name: null,
  number: "E-9",
  issuedOn: "2020-01-01",
  expiresOn: "2030-01-01",
  note: null,
  status: "SUBMITTED",
  decisionNote: null,
  createdAt: "2026-12-01T08:00:00Z",
  decidedAt: null,
  fileIds: ["f1", "f2"],
};

function renderQueue() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <DocumentSubmissionQueue />
    </QueryClientProvider>,
  );
}

describe("DocumentSubmissionQueue", () => {
  it("FLEET_VIEW yoksa sorgu atmaz", () => {
    login(["DRIVER_APP"]);
    const { container } = renderQueue();
    expect(container.textContent).toBe("");
    expect(vi.mocked(apiGet)).not.toHaveBeenCalled();
  });

  it("dosya düğmeleri ve onay; onay gerekçesiz gider", async () => {
    vi.mocked(apiGet).mockResolvedValue([license]);
    vi.mocked(apiRequest).mockResolvedValue({});
    login(["FLEET_VIEW", "FLEET_EDIT"]);
    renderQueue();
    expect(await screen.findByText("Ali Şoför · Ehliyet")).toBeTruthy();
    expect(screen.getByRole("button", { name: "Dosya 2" })).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Onayla" }));
    const buttons = screen.getAllByRole("button", { name: "Onayla" });
    fireEvent.click(buttons[buttons.length - 1]);
    await waitFor(() =>
      expect(vi.mocked(apiRequest)).toHaveBeenCalledWith(
        "POST",
        "/fleet/document-submissions/s1/approve",
        { note: null },
      ),
    );
  });
});
