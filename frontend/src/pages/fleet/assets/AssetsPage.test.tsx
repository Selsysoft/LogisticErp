// @vitest-environment jsdom
import { cleanup, configure, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { branch, page, pick, renderPage, signIn, vehicle } from "../maintenance/testHelpers";
import { AssetsPage } from "./AssetsPage";
import { AssignmentsListPage } from "./AssignmentsListPage";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let assets: unknown[] = [];
let assignments: unknown[] = [];

const asset = (id: string, name: string, extra: Record<string, unknown> = {}) => ({
  id,
  companyId: "c1",
  branchId: "b1",
  category: "Telsiz",
  code: null,
  name,
  serialNo: null,
  quantity: 5,
  assignedQuantity: 3,
  availableQuantity: 2,
  value: { amount: "100.00", currency: "TRY" },
  endDate: null,
  notes: null,
  status: "ACTIVE",
  ...extra,
});

const assignment = (id: string, extra: Record<string, unknown> = {}) => ({
  id,
  assetId: "a1",
  assetName: "El telsizi",
  assetCategory: "Telsiz",
  serialNo: null,
  companyId: "c1",
  branchId: "b1",
  vehicleId: "v1",
  plate: "34 ABC 123",
  driverId: null,
  driverName: null,
  quantity: 2,
  assignedOn: "2026-06-01",
  closedOn: null,
  closureNote: null,
  notes: null,
  status: "ACTIVE",
  missing: [{ code: "CLOSURE_DOCUMENT_MISSING", severity: "WARNING" }],
  ...extra,
});

const kept = (id: string, extra: Record<string, unknown> = {}) =>
  assignment(id, {
    status: "LOST",
    closedOn: "2026-07-01",
    driverId: "d1",
    driverName: "Ali Yılmaz",
    deduction: { amount: "250.50", currency: "TRY" },
    chargeDriver: true,
    deductionReversedOn: null,
    missing: [],
    ...extra,
  });

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path.startsWith("/fleet/assets/categories")) return ["Telsiz"];
      if (path.startsWith("/finance/currencies")) return [{ code: "TRY", name: "Türk lirası" }];
      if (/^\/fleet\/assets\/a\d/.test(path)) {
        return (assets as { id: string }[]).find((a) => path.endsWith(a.id));
      }
      if (path.startsWith("/fleet/assets")) return page(assets);
      if (path.startsWith("/fleet/asset-assignments")) return page(assignments);
      if (path.startsWith("/fleet/vehicles")) return page([vehicle]);
      if (path.startsWith("/fleet/drivers")) return page([]);
      if (path.startsWith("/organization/branches")) return page([branch]);
      return page([]);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return { id: "new1" };
    },
    apiUpload: async (path: string, form: FormData) => {
      calls.push({ method: "UPLOAD", path, body: (form.get("file") as File).name });
      return {};
    },
  };
});

beforeEach(() => {
  calls.length = 0;
  assets = [
    asset("a1", "El telsizi"),
    asset("a2", "Laptop", {
      serialNo: "SN-77",
      quantity: 1,
      assignedQuantity: 0,
      availableQuantity: 1,
      category: "Bilgisayar",
    }),
    asset("a3", "Yelek", { quantity: 4, assignedQuantity: 4, availableQuantity: 0 }),
  ];
  assignments = [
    assignment("z1"),
    assignment("z2", { status: "RETURNED", closedOn: "2026-07-01" }),
  ];
  signIn(["FLEET_VIEW", "FLEET_EDIT", "FINANCIAL_VIEW"]);
});
afterEach(cleanup);

describe("AssetsPage", () => {
  it("demirbaşları stok (eldeki / toplam) ve seri no ile listeler; süzgeç kartları var", async () => {
    renderPage(<AssetsPage />);
    expect(await screen.findByText("El telsizi")).toBeTruthy();
    expect(screen.getByText("2 / 5")).toBeTruthy();
    expect(screen.getByText("0 / 4")).toBeTruthy();
    expect(screen.getByText("Seri no: SN-77")).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Kategori" })).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Stok" })).toBeTruthy();
  });

  it("aramayı sunucuya gönderir", async () => {
    renderPage(<AssetsPage />);
    await screen.findByText("El telsizi");
    fireEvent.change(screen.getByLabelText("Demirbaşta ara"), { target: { value: "telsiz" } });
    await waitFor(() => expect(calls.some((c) => c.path.includes("search=telsiz"))).toBe(true));
  });

  it("kayıt yokken boş durum ve ekleme düğmesi gösterir", async () => {
    assets = [];
    renderPage(<AssetsPage />);
    expect(await screen.findByText("Henüz demirbaş yok")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Demirbaş ekle" }).length).toBeGreaterThan(0);
  });

  it("izinsiz kullanıcıda ekleme ve zimmet düğmesi yok; değer sütunu yoksa tire", async () => {
    signIn(["FLEET_VIEW"]);
    assets = [asset("a1", "El telsizi", { value: null })];
    renderPage(<AssetsPage />);
    await screen.findByText("El telsizi");
    expect(screen.queryByRole("button", { name: "Demirbaş ekle" })).toBeNull();
    expect(screen.queryByRole("button", { name: /zimmet ver/ })).toBeNull();
  });

  it("seri numaralı kalemde zimmet formunda adet alanı yok; kayıt adet 1 gönderir", async () => {
    renderPage(<AssetsPage />);
    fireEvent.click(await screen.findByRole("button", { name: "Laptop zimmet ver" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).queryByLabelText(/^Adet/)).toBeNull();
    expect(within(dialog).getByText("Seri numaralı kalemde adet 1'dir.")).toBeTruthy();
    await pick(dialog, /^Araç/, "34 ABC 123");
    fireEvent.click(within(dialog).getByRole("button", { name: "Zimmetle" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST")!;
    expect(post.path).toBe("/fleet/assets/a2/assignments");
    expect(post.body).toMatchObject({ vehicleId: "v1", driverId: null, quantity: 1 });
  });

  it("adet eldeki stoku aşınca göndermez; geçerli adet gider", async () => {
    renderPage(<AssetsPage />);
    fireEvent.click(await screen.findByRole("button", { name: "El telsizi zimmet ver" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).getByText("En çok 2 adet verilebilir.")).toBeTruthy();
    await pick(dialog, /^Araç/, "34 ABC 123");
    fireEvent.change(within(dialog).getByLabelText("Adet"), { target: { value: "3" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Zimmetle" }));
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.change(within(dialog).getByLabelText("Adet"), { target: { value: "2" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Zimmetle" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    expect(calls.find((c) => c.method === "POST")!.body).toMatchObject({ quantity: 2 });
  });

  it("tükenen kalemde zimmet düğmesi pasiftir", async () => {
    renderPage(<AssetsPage />);
    const button = await screen.findByRole("button", { name: "Yelek zimmet ver" });
    expect((button as HTMLButtonElement).disabled).toBe(true);
  });

  it("satıra tıklayınca çekmece stok özeti ve zimmetleri gösterir", async () => {
    renderPage(<AssetsPage />);
    fireEvent.click(await screen.findByText("El telsizi"));
    const region = await screen.findByRole("region", { name: "El telsizi" });
    expect(await within(region).findByText("Zimmette: 3")).toBeTruthy();
    expect(within(region).getByText("Eldeki: 2")).toBeTruthy();
    expect((await within(region).findAllByText("34 ABC 123")).length).toBeGreaterThan(0);
  });

  it("yeni demirbaş kaydı: zorunlu alanlar boşken göndermez, doluyken POST eder", async () => {
    renderPage(<AssetsPage />);
    await screen.findByText("El telsizi");
    fireEvent.click(screen.getAllByRole("button", { name: "Demirbaş ekle" })[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.change(document.getElementById("demirbas-ad")!, { target: { value: "Matkap" } });
    fireEvent.change(document.getElementById("demirbas-kategori")!, { target: { value: "Alet" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    expect(calls.find((c) => c.method === "POST")!.path).toBe("/fleet/assets");
    expect(calls.find((c) => c.method === "POST")!.body).toMatchObject({
      name: "Matkap",
      category: "Alet",
      quantity: 1,
      branchId: "b1",
    });
  });
});

describe("AssignmentsListPage", () => {
  it("zimmetleri eksik ikonu ve süzgeçle listeler", async () => {
    renderPage(<AssignmentsListPage />);
    expect(await screen.findAllByText("El telsizi")).toBeTruthy();
    expect(screen.getAllByText("34 ABC 123").length).toBe(2);
    expect(screen.getAllByRole("img", { name: /eksik/i }).length).toBeGreaterThan(0);
    expect(screen.getAllByRole("heading", { name: "Durum" }).length).toBeGreaterThan(0);
  });

  it("kayıt yokken boş durum ve zimmet ver düğmesi gösterir", async () => {
    assignments = [];
    renderPage(<AssignmentsListPage />);
    expect(await screen.findByText("Henüz zimmet kaydı yok")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Zimmet ver" }).length).toBeGreaterThan(0);
  });

  it("kapanış: tür ve açıklamayla kapatır, seçilen dosyayı yükler", async () => {
    renderPage(<AssignmentsListPage />);
    fireEvent.click(await screen.findByRole("button", { name: "El telsizi zimmetini kapat" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByLabelText("Kayıp (stoktan düşer)"));
    fireEvent.change(within(dialog).getByLabelText("Açıklama"), {
      target: { value: "Yolda kayıp" },
    });
    const file = new File(["x"], "tutanak.pdf", { type: "application/pdf" });
    fireEvent.change(within(dialog).getByLabelText(/Görsel \/ doküman/), {
      target: { files: [file] },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Zimmeti kapat" }));
    await waitFor(() => expect(calls.some((c) => c.method === "UPLOAD")).toBe(true));
    const close = calls.find((c) => c.method === "POST")!;
    expect(close.path).toBe("/fleet/asset-assignments/z1/close");
    expect(close.body).toMatchObject({ outcome: "LOST", note: "Yolda kayıp" });
    const upload = calls.find((c) => c.method === "UPLOAD")!;
    expect(upload.path).toBe("/files?ownerType=ASSET_ASSIGNMENT&ownerId=z1");
    expect(upload.body).toBe("tutanak.pdf");
  });

  it("kayıpta kesinti tutarı ve sürücüye yazma seçeneğini gönderir", async () => {
    assignments = [assignment("z1", { driverId: "d1", driverName: "Ali Yılmaz" })];
    renderPage(<AssignmentsListPage />);
    fireEvent.click(await screen.findByRole("button", { name: "El telsizi zimmetini kapat" }));
    const dialog = await screen.findByRole("dialog");
    expect(within(dialog).queryByLabelText("Kesinti tutarı (isteğe bağlı)")).toBeNull();
    fireEvent.click(within(dialog).getByLabelText("Kayıp (stoktan düşer)"));
    fireEvent.change(within(dialog).getByLabelText("Kesinti tutarı (isteğe bağlı)"), {
      target: { value: "250,50" },
    });
    fireEvent.click(within(dialog).getByLabelText("Kesinti tutarını sürücünün carisine borç yaz"));
    fireEvent.click(within(dialog).getByRole("button", { name: "Zimmeti kapat" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const close = calls.find((c) => c.method === "POST")!;
    expect(close.body).toMatchObject({
      outcome: "LOST",
      deduction: { amount: "250.50", currency: "TRY" },
      chargeDriver: true,
    });
  });

  it("geçersiz kesinti tutarında göndermez", async () => {
    renderPage(<AssignmentsListPage />);
    fireEvent.click(await screen.findByRole("button", { name: "El telsizi zimmetini kapat" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByLabelText("Kayıp (stoktan düşer)"));
    fireEvent.change(within(dialog).getByLabelText("Kesinti tutarı (isteğe bağlı)"), {
      target: { value: "0" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Zimmeti kapat" }));
    expect(await within(dialog).findByText("Kesinti sıfırdan büyük bir sayı olmalı.")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("zimmet tarihinden önceki kapanış tarihinde göndermez", async () => {
    renderPage(<AssignmentsListPage />);
    fireEvent.click(await screen.findByRole("button", { name: "El telsizi zimmetini kapat" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.change(within(dialog).getByLabelText(/Kapanış tarihi/), {
      target: { value: "01.01.2026" },
    });
    fireEvent.click(within(dialog).getByRole("button", { name: "Zimmeti kapat" }));
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("kapanmış zimmette kapat düğmesi yok", async () => {
    assignments = [assignment("z2", { status: "RETURNED", closedOn: "2026-07-01", missing: [] })];
    renderPage(<AssignmentsListPage />);
    await screen.findByText("El telsizi");
    expect(screen.queryByRole("button", { name: /zimmetini kapat/ })).toBeNull();
  });

  it("kesintisi yazılmış zimmette iptal: tarih ve gerekçeyle POST eder", async () => {
    assignments = [kept("z1")];
    renderPage(<AssignmentsListPage />);
    fireEvent.click(await screen.findByRole("button", { name: "El telsizi kesintisini iptal et" }));
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kesintiyi iptal et" }));
    expect(await within(dialog).findByText("Gerekçe zorunludur.")).toBeTruthy();
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.change(within(dialog).getByLabelText(/Gerekçe/), { target: { value: "Bulundu" } });
    fireEvent.click(within(dialog).getByRole("button", { name: "Kesintiyi iptal et" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST")!;
    expect(post.path).toBe("/fleet/asset-assignments/z1/deduction/reverse");
    expect(post.body).toMatchObject({ reason: "Bulundu" });
    expect((post.body as { date: string }).date).toMatch(/^\d{4}-\d{2}-\d{2}$/);
  });

  it("iptal edilmiş kesintide düğme yerine etiket; mali izin yoksa düğme görünmez", async () => {
    assignments = [kept("z1", { deductionReversedOn: "2026-07-05" })];
    renderPage(<AssignmentsListPage />);
    expect(await screen.findByText("Kesinti iptal edildi (05.07.2026)")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /kesintisini iptal et/ })).toBeNull();
    cleanup();
    signIn(["FLEET_VIEW", "FLEET_EDIT"]);
    assignments = [kept("z1")];
    renderPage(<AssignmentsListPage />);
    await screen.findByText("El telsizi");
    expect(screen.queryByRole("button", { name: /kesintisini iptal et/ })).toBeNull();
  });
});
