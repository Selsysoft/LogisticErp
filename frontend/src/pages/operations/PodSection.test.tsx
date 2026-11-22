// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, configure, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

// Paralel koşuda ilk çizim 1 sn varsayılanını aşabilir.
configure({ asyncUtilTimeout: 5000 });

const requests: { method: string; path: string }[] = [];
const uploads: { path: string; file: string }[] = [];
let uploadFails = false;

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async () => undefined,
    apiRequest: async (method: string, path: string) => {
      requests.push({ method, path });
      return {};
    },
    apiUpload: async (path: string, form: FormData) => {
      if (uploadFails) throw new Error("yükleme hatası");
      uploads.push({ path, file: (form.get("file") as File).name });
      return {};
    },
  };
});

import "../../i18n";
import { useAuthStore } from "../../auth/authStore";
import { PodSection } from "./PodSection";
import type { Shipment } from "./types";

const SHIPMENT = { id: "s1", status: "IN_TRANSIT" } as unknown as Shipment;

function renderPod() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const spy = vi.spyOn(client, "invalidateQueries");
  render(
    <QueryClientProvider client={client}>
      <PodSection shipment={SHIPMENT} />
    </QueryClientProvider>,
  );
  return spy;
}

async function openAndFill() {
  const open = (await screen.findAllByRole("button")).find((button) =>
    /Teslim/.test(button.textContent ?? ""),
  );
  fireEvent.click(open!);
  fireEvent.change(await screen.findByLabelText(/Teslim alan/), { target: { value: "Ali" } });
}

beforeEach(() => {
  requests.length = 0;
  uploads.length = 0;
  uploadFails = false;
  useAuthStore.setState({
    me: {
      id: "u1",
      email: "x@y.z",
      fullName: "X",
      tenant: "acme",
      permissions: ["SHIPMENT_VIEW", "SHIPMENT_DISPATCH"],
      roles: [],
      landingPath: "/",
      twoFactorEnabled: false,
      companies: [],
    },
  });
});
afterEach(cleanup);

describe("PodSection teslim belgesi (P5-F4, 1.12)", { timeout: 30_000 }, () => {
  it("belge seçilmeden de teslim kaydedilir; yükleme yapılmaz", async () => {
    const invalidate = renderPod();
    await openAndFill();
    expect(screen.getByText(/Belge yüklemezseniz teslim yine tamamlanır/)).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(invalidate).toHaveBeenCalled());
    expect(requests).toEqual([{ method: "POST", path: "/shipment/shipments/s1/pod" }]);
    expect(uploads).toHaveLength(0);
  });

  it("belge seçilirse teslimden sonra sefere yüklenir", async () => {
    renderPod();
    await openAndFill();
    const input = document.querySelector('input[type="file"]') as HTMLInputElement;
    fireEvent.change(input, {
      target: { files: [new File(["x"], "irsaliye.pdf", { type: "application/pdf" })] },
    });
    expect(screen.getByText("irsaliye.pdf")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(uploads).toHaveLength(1));
    expect(uploads[0]).toEqual({
      path: "/files?ownerType=SHIPMENT&ownerId=s1",
      file: "irsaliye.pdf",
    });
  });

  it("yükleme başarısız olsa da teslim geçerli; uyarı gösterilir", async () => {
    uploadFails = true;
    renderPod();
    await openAndFill();
    const input = document.querySelector('input[type="file"]') as HTMLInputElement;
    fireEvent.change(input, { target: { files: [new File(["x"], "a.pdf")] } });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    expect((await screen.findByRole("alert")).textContent).toContain("belge yüklenemedi");
    expect(requests).toHaveLength(1);
  });
});
