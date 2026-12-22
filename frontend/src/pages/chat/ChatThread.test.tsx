// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let messages: Record<string, unknown>[] = [];

vi.mock("../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      return messages;
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return {};
    },
    apiUpload: async (path: string, form: FormData) => {
      calls.push({ method: "UPLOAD", path, body: Object.fromEntries(form.entries()) });
      return {};
    },
  };
});

import "../../i18n";
import { ChatThread } from "./ChatThread";

const BASE = {
  driverId: "d1",
  fromDriver: false,
  mine: false,
  senderName: "Operasyon",
  kind: "MESSAGE",
  shipmentId: null,
  shipmentNumber: null,
  contextType: null,
  contextId: null,
  fileName: null,
  fileType: null,
  createdAt: "2026-12-19T09:00:00Z",
  editedAt: null,
  retracted: false,
  editable: false,
  seen: false,
};

function renderThread() {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  return render(
    <QueryClientProvider client={client}>
      <ChatThread scope={{ side: "driver", contextType: "DRIVER_EXPENSE", contextId: "e1" }} />
    </QueryClientProvider>,
  );
}

beforeEach(() => {
  calls.length = 0;
  messages = [
    { ...BASE, id: "m1", body: "Fişi ekler misin?" },
    { ...BASE, id: "m2", body: null, retracted: true, mine: false },
    {
      ...BASE,
      id: "m3",
      body: "Ekliyorum",
      mine: true,
      fromDriver: true,
      editable: true,
      seen: true,
    },
    { ...BASE, id: "m4", body: "Yarın bakım", kind: "ANNOUNCEMENT" },
  ];
});

afterEach(cleanup);

describe("sohbet akışı (sofor.md §15)", { timeout: 30_000 }, () => {
  it("bağlam süzgeciyle okur, okundu sayar; geri çekilen ve duyuru ayrı görünür", async () => {
    renderThread();
    expect(await screen.findByText("Fişi ekler misin?")).toBeTruthy();
    expect(calls[0].path).toBe("/driver/messages?contextType=DRIVER_EXPENSE&contextId=e1");
    expect(screen.getByText("Bu mesaj geri çekildi.")).toBeTruthy();
    expect(screen.getByText("Duyuru")).toBeTruthy();
    expect(screen.getByText("Okundu")).toBeTruthy();
    await waitFor(() =>
      expect(calls).toContainEqual({
        method: "POST",
        path: "/driver/messages/read",
        body: undefined,
      }),
    );
    // Yalnız kendi düzenlenebilir mesajında düzenle düğmesi.
    expect(screen.getAllByRole("button", { name: "Düzenle" })).toHaveLength(1);
  });

  it("gönderilen mesaj bağlamla ve istemci anahtarıyla gider", async () => {
    renderThread();
    await screen.findByText("Fişi ekler misin?");
    fireEvent.change(screen.getByRole("textbox", { name: "Mesaj yazın" }), {
      target: { value: "Fiş ekte" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Gönder" }));
    await waitFor(() => expect(calls.some((c) => c.method === "UPLOAD")).toBe(true));
    const upload = calls.find((c) => c.method === "UPLOAD")!;
    expect(upload.path).toBe("/driver/messages");
    expect(upload.body).toMatchObject({
      body: "Fiş ekte",
      contextType: "DRIVER_EXPENSE",
      contextId: "e1",
    });
    expect((upload.body as { clientId: string }).clientId).toMatch(/[0-9a-f-]{36}/);
  });

  it("kendi mesajını düzenler ve geri çeker", async () => {
    renderThread();
    await screen.findByText("Ekliyorum");
    fireEvent.click(screen.getByRole("button", { name: "Geri çek" }));
    await waitFor(() =>
      expect(calls).toContainEqual({
        method: "POST",
        path: "/messages/m3/retract",
        body: undefined,
      }),
    );
    fireEvent.click(screen.getByRole("button", { name: "Düzenle" }));
    fireEvent.change(screen.getByRole("textbox", { name: "Mesajı düzenle" }), {
      target: { value: "Ekledim" },
    });
    fireEvent.click(screen.getByRole("button", { name: "Kaydet" }));
    await waitFor(() =>
      expect(calls).toContainEqual({
        method: "PUT",
        path: "/messages/m3",
        body: { body: "Ekledim" },
      }),
    );
  });

  it("mesaj içindeki harita bağlantısını tıklanabilir yapar", async () => {
    messages = [
      {
        ...BASE,
        id: "m5",
        body: "Konum: Gebze Depo\nHarita: https://www.google.com/maps?q=40.8,29.43",
      },
    ];
    renderThread();
    const link = await screen.findByRole("link", {
      name: "https://www.google.com/maps?q=40.8,29.43",
    });
    expect(link.getAttribute("href")).toBe("https://www.google.com/maps?q=40.8,29.43");
    expect(link.getAttribute("target")).toBe("_blank");
    expect(link.getAttribute("rel")).toBe("noopener noreferrer");
  });
});
