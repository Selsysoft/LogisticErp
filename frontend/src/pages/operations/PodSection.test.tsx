// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import {
  cleanup,
  configure,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

// Paralel koşuda ilk çizim 1 sn varsayılanını aşabilir.
configure({ asyncUtilTimeout: 5000 });

const requests: { method: string; path: string; body?: unknown }[] = [];
let podResponse: unknown;
let requestError: Error | null = null;
const uploads: { path: string; file: string }[] = [];
let uploadFails = false;

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      if (path.endsWith("/file-types?activeOnly=true")) {
        return [{ id: "t-hasar", code: "DAMAGE_PHOTO", name: "Hasar fotoğrafı", builtin: true }];
      }
      return podResponse;
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      if (requestError) throw requestError;
      requests.push({ method, path, body });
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
import { ApiError } from "../../api/client";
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
  podResponse = undefined;
  requestError = null;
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
    expect(requests).toHaveLength(1);
    expect(requests[0]).toMatchObject({ method: "POST", path: "/shipment/shipments/s1/pod" });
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

describe("PodSection eksik/hasarlı teslim (P16, 1.33)", { timeout: 30_000 }, () => {
  const WITH_CARGO = {
    id: "s1",
    status: "DELIVERED",
    cargo: [{ id: "c1", description: "Demir", quantity: 10 }],
  } as unknown as Shipment;

  function renderWith(shipment: Shipment) {
    const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={client}>
        <PodSection shipment={shipment} />
      </QueryClientProvider>,
    );
  }

  it("teslim edilmiş seferde de girilir; hasar kapalıyken damaged=false her zaman gönderilir", async () => {
    renderWith(WITH_CARGO);
    await openAndFill();
    expect(screen.getByText("Yük miktarı: 10")).toBeTruthy();
    fireEvent.change(screen.getByLabelText("Teslim edilen miktar"), { target: { value: "8,5" } });
    fireEvent.change(screen.getByLabelText("Eksik miktar"), { target: { value: "1.5" } });
    fireEvent.change(screen.getByLabelText("Teslim kantar ağırlığı (kg)"), {
      target: { value: "1200" },
    });
    expect(screen.queryByLabelText("Hasar notu")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0].body).toMatchObject({
      recipientName: "Ali",
      deliveredQuantity: 8.5,
      missingQuantity: 1.5,
      deliveredWeightKg: 1200,
      damaged: false,
      damageNote: null,
    });
  });

  it("Hasar var açılınca not alanı çıkar ve damaged=true, not birlikte gider", async () => {
    renderWith(WITH_CARGO);
    await openAndFill();
    fireEvent.click(screen.getByLabelText("Hasar var"));
    fireEvent.change(await screen.findByLabelText("Hasar notu"), {
      target: { value: "Paletler ezik" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(requests).toHaveLength(1));
    expect(requests[0].body).toMatchObject({ damaged: true, damageNote: "Paletler ezik" });
  });

  it("eksik miktar yükü aşarsa istemcide uyarı çıkar", async () => {
    renderWith(WITH_CARGO);
    await openAndFill();
    fireEvent.change(screen.getByLabelText("Eksik miktar"), { target: { value: "11" } });
    expect(await screen.findByText(/Eksik miktar yük miktarını \(10\) aşamaz/)).toBeTruthy();
  });

  it("sunucu 422 POD_QUANTITY_INVALID mesajı formda gösterilir", async () => {
    requestError = new ApiError(422, {
      code: "POD_QUANTITY_INVALID",
      message: "Eksik miktar yük miktarını aşamaz.",
    } as ConstructorParameters<typeof ApiError>[1]);
    renderWith(WITH_CARGO);
    await openAndFill();
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    expect(await screen.findByText(/Eksik miktar yük miktarını aşamaz\./)).toBeTruthy();
  });

  it("kayıtlı teslimde rozet, miktar özeti, hasar notu ve fotoğraf kısayolu (DAMAGE_PHOTO)", async () => {
    podResponse = {
      id: "p1",
      recipientName: "Veli",
      deliveredAt: "2026-11-22T08:00:00Z",
      note: null,
      createdBy: "u1",
      deliveredQuantity: 8,
      missingQuantity: 2,
      deliveredWeightKg: 950,
      damaged: true,
      damageNote: "Islak koli",
      deliveryIssue: "SHORT_AND_DAMAGED",
    };
    renderWith(WITH_CARGO);
    expect((await screen.findByTestId("delivery-issue-chip")).textContent).toBe("Eksik ve hasarlı");
    expect(screen.getByTestId("delivery-summary").textContent).toBe("Yük 10 · Teslim 8 · Eksik 2");
    expect(screen.getByText("Islak koli")).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Hasar fotoğrafı ekle" }));
    await waitFor(() =>
      expect(within(screen.getByRole("dialog")).getByRole("combobox").textContent).toBe(
        "Hasar fotoğrafı",
      ),
    );
  });

  it("sorunsuz teslimde rozet çizilmez", async () => {
    podResponse = {
      id: "p1",
      recipientName: "Veli",
      deliveredAt: "2026-11-22T08:00:00Z",
      note: null,
      createdBy: "u1",
      damaged: false,
      deliveryIssue: "NONE",
    };
    renderWith(WITH_CARGO);
    await screen.findByText(/Veli/);
    expect(screen.queryByTestId("delivery-issue-chip")).toBeNull();
  });
});
