// @vitest-environment jsdom
import { cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../../i18n";
import { apiError, fakeApi, renderAt, signIn } from "../definitions/definitionTestUtils";
import { FUND_TREE } from "../funds/fundsTestUtils";
import type { ApprovalItem } from "./paymentApprovalLogic";
import { PaymentApprovalPage } from "./PaymentApprovalPage";
import { makeApproval } from "./paymentApprovalTestUtils";

vi.mock("../../../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../../api/client")>()),
  apiGet: (path: string) => fakeApi.request("GET", path),
  apiRequest: (method: string, path: string, body?: unknown) => fakeApi.request(method, path, body),
}));

const excel = vi.hoisted(() => vi.fn(async () => undefined));
vi.mock("../../../export", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../export")>()),
  exportExcel: excel,
}));

const APPROVER = ["FINANCE_VIEW", "FINANCE_APPROVE"];
const PAYER = ["FINANCE_VIEW", "FINANCE_PAYMENT_CREATE"];
const ROUTES = { "odeme-onay": <PaymentApprovalPage /> };

const pageOf = (content: ApprovalItem[], totalElements = content.length, page = 0) => ({
  content,
  page,
  size: 200,
  totalElements,
  totalPages: Math.max(1, Math.ceil(totalElements / 200)),
});

const FACETS = [
  {
    field: "status",
    truncated: false,
    values: [
      { value: "PENDING", label: "PENDING", count: 3 },
      { value: "AWAITING_APPROVAL", label: "AWAITING_APPROVAL", count: 4 },
      { value: "COMPLETED", label: "COMPLETED", count: 9 },
    ],
  },
];

const AWAITING = [
  makeApproval(),
  makeApproval({
    sourceType: "ADVANCE_REQUEST",
    sourceId: "a1",
    referenceNo: "AV-7",
    subjectName: "Mehmet Sürücü",
    amount: 250,
  }),
  makeApproval({
    sourceType: "DRIVER_EXPENSE",
    sourceId: "e1",
    referenceNo: "MS-3",
    branchId: "b2",
    branchName: "Depo",
    requestedAt: "2026-11-16T09:00:00Z",
  }),
];

function api(rows: ApprovalItem[] = AWAITING) {
  fakeApi.on("GET", /^\/organization\/branch-tree\?/, FUND_TREE);
  fakeApi.on("GET", /^\/finance\/approvals\/facets\?/, FACETS);
  fakeApi.on("GET", /^\/finance\/approvals\?/, pageOf(rows));
}

const listCalls = () => fakeApi.log("GET").filter((p) => p.startsWith("/finance/approvals?"));
const posts = () => fakeApi.calls.filter((c) => c.method === "POST");

beforeEach(() => {
  fakeApi.reset();
  excel.mockClear();
});
afterEach(cleanup);

describe("Ödeme Onay panosu — yapı (ZTO PaymentApproval/Index)", () => {
  it("başlık, altı durum kartı sayaçlı, varsayılan sekme Onay Bekliyor ve ZTO sınıfları", async () => {
    signIn(APPROVER);
    api();
    renderAt("/zto-finans/odeme-onay", ROUTES);
    expect(await screen.findByRole("heading", { name: "Ödeme Onay Yönetimi" })).toBeTruthy();
    expect(document.querySelector(".zto-finans.zto-page-payment-approval")).not.toBeNull();
    const cards = Array.from(document.querySelectorAll(".approval-stat-card"));
    expect(cards.map((c) => c.className.replace("approval-stat-card ", ""))).toEqual([
      "card-awaiting",
      "card-pending active",
      "card-approved",
      "card-rejected",
      "card-ordered",
      "card-completed",
    ]);
    await waitFor(() =>
      expect(cards.map((c) => c.querySelector(".approval-stat-value")?.textContent)).toEqual([
        "3",
        "4",
        "0",
        "0",
        "0",
        "9",
      ]),
    );
    expect(screen.getByText("Onay Bekleyen Ödemeler")).toBeTruthy();
    await screen.findByText("OT-1");
    expect(listCalls()[0]).toContain("status=AWAITING_APPROVAL");
    expect(listCalls()[0]).toContain("sort=requestedAt%2Casc");
    // Süzgeç: tarih, şube, iş yeri, kaynak, arama; ZTO filterForm düzeni.
    for (const label of ["Başlangıç", "Bitiş", "Şube", "İş Yeri", "Kaynak", "Ara"]) {
      expect(screen.getByLabelText(label), label).toBeTruthy();
    }
    expect(document.querySelector("#filterForm .erp-btn.erp-btn-primary")?.textContent).toContain(
      "Filtrele",
    );
  });

  it("iş yeri → tarih → talep hiyerarşisi; kayıt tipi yalnız avans/masraf/ödeme talebi (karar 8)", async () => {
    signIn(APPROVER);
    api();
    renderAt("/zto-finans/odeme-onay", ROUTES);
    await screen.findByText("OT-1");
    const groups = document.querySelectorAll(".card.mb-2 > .card-header");
    expect(Array.from(groups, (g) => g.querySelector("h6")?.textContent?.trim())).toEqual([
      "Merkez - Acme",
      "Depo - Acme",
    ]);
    expect(groups[0].textContent).toContain("1.750,00 ₺");
    expect(screen.getByText("14 Kas 2026")).toBeTruthy();
    expect(screen.getByText("16 Kas 2026")).toBeTruthy();
    const headers = Array.from(
      document.querySelector(".date-groups-container table thead")!.querySelectorAll("th"),
      (th) => th.textContent?.trim(),
    );
    expect(headers).toEqual([
      "",
      "Talep Bilgileri",
      "Talep Eden",
      "Alıcı Hesap Adı",
      "IBAN",
      "Ödeme Tutarı",
      "Açıklama",
      "İş Yeri",
      "Durum",
      "Kayıt Tipi",
      "İşlemler",
    ]);
    const types = Array.from(document.querySelectorAll("td .badge.record-type"), (b) => [
      b.textContent,
      b.className.replace("badge record-type ", ""),
    ]);
    expect(types).toEqual([
      ["Ödeme Talebi", "badge-primary"],
      ["Avans", "badge-info"],
      ["Masraf", "badge-warning"],
    ]);
    expect(screen.queryByText(/Ödeme Planı/)).toBeNull();
    expect(screen.getAllByText("Onay Bekliyor", { selector: "td .badge" })).toHaveLength(3);
  });

  it("boş durum ZTO metniyle", async () => {
    signIn(APPROVER);
    api([]);
    renderAt("/zto-finans/odeme-onay?statusFilter=completed", ROUTES);
    expect(await screen.findByText("Tamamlanan ödeme talebi bulunmamaktadır.")).toBeTruthy();
    expect(listCalls()[0]).toContain("status=COMPLETED");
  });

  it("yükleme hatası gösterilir", async () => {
    signIn(APPROVER);
    fakeApi.on("GET", /^\/organization\/branch-tree\?/, FUND_TREE);
    fakeApi.on("GET", /^\/finance\/approvals\/facets\?/, FACETS);
    fakeApi.on("GET", /^\/finance\/approvals\?/, () => {
      throw apiError(500, "X", "boom");
    });
    renderAt("/zto-finans/odeme-onay", ROUTES);
    expect(await screen.findByText("Liste yüklenemedi.")).toBeTruthy();
  });
});

describe("izinler", () => {
  it("onay izni (FINANCE_APPROVE) olmayan kullanıcı Onayla/Reddet düğmelerini görmez", async () => {
    signIn(PAYER);
    api();
    renderAt("/zto-finans/odeme-onay", ROUTES);
    await screen.findByText("OT-1");
    expect(screen.queryByRole("button", { name: /onayla$/i })).toBeNull();
    expect(screen.queryByRole("button", { name: /reddet$/i })).toBeNull();
    expect(screen.queryByRole("button", { name: "Onayla" })).toBeNull();
    // Excel herkes için var.
    expect(screen.getByRole("button", { name: "Excel" })).toBeTruthy();
  });

  it("onaylayıcı satır ve toplu Onayla/Reddet görür; toplu düğmeler seçimle açılır", async () => {
    signIn(APPROVER);
    api();
    renderAt("/zto-finans/odeme-onay", ROUTES);
    await screen.findByText("OT-1");
    expect(screen.getByRole("button", { name: "OT-1 onayla" })).toBeTruthy();
    expect(screen.getByRole("button", { name: "AV-7 reddet" })).toBeTruthy();
    const bulk = screen.getByRole("button", { name: "Onayla" }) as HTMLButtonElement;
    expect(bulk.id).toBe("bulkApproveBtn");
    expect(bulk.disabled).toBe(true);
    fireEvent.click(screen.getByRole("checkbox", { name: "OT-1 talebini seç" }));
    expect(bulk.disabled).toBe(false);
  });

  it("okuma izni olmayan kullanıcı erişim yok görür", async () => {
    signIn(["FINANCE_VIEW"]);
    api();
    renderAt("/zto-finans/odeme-onay", ROUTES);
    expect(await screen.findByText(/yetkiniz|erişim/i)).toBeTruthy();
    expect(listCalls()).toEqual([]);
  });
});

describe("seçim ve toplu işlemler", () => {
  it("iş yeri kutusu altındaki tüm talepleri seçer; kısmi seçimde indeterminate", async () => {
    signIn(APPROVER);
    api();
    renderAt("/zto-finans/odeme-onay", ROUTES);
    await screen.findByText("OT-1");
    const group = screen.getByRole("checkbox", {
      name: "Merkez - Acme grubundaki talepleri seç",
    }) as HTMLInputElement;
    fireEvent.click(group);
    const row1 = screen.getByRole("checkbox", { name: "OT-1 talebini seç" }) as HTMLInputElement;
    const row2 = screen.getByRole("checkbox", { name: "AV-7 talebini seç" }) as HTMLInputElement;
    expect([row1.checked, row2.checked]).toEqual([true, true]);
    const day = screen.getByRole("checkbox", {
      name: "14 Kas 2026 tarihli talepleri seç",
    }) as HTMLInputElement;
    expect(day.checked).toBe(true);
    fireEvent.click(row2);
    expect(group.indeterminate).toBe(true);
    expect(day.indeterminate).toBe(true);
    expect(group.checked).toBe(false);
  });

  it("Beklemede: Seçilenleri Onaya Gönder kaynağın kendi ucuna gider ve Onay Bekliyor sekmesine geçer", async () => {
    signIn([...PAYER, "FLEET_EDIT"]);
    const pending = [
      makeApproval({ status: "PENDING" }),
      makeApproval({
        status: "PENDING",
        sourceType: "ADVANCE_REQUEST",
        sourceId: "a1",
        referenceNo: "AV-7",
      }),
    ];
    api(pending);
    fakeApi.on("POST", /submit$|forward$/, {});
    renderAt("/zto-finans/odeme-onay?statusFilter=awaiting", ROUTES);
    await screen.findByText("OT-1");
    expect(screen.getByText("Beklemede Olan Ödemeler")).toBeTruthy();
    const send = screen.getByRole("button", {
      name: "Seçilenleri Onaya Gönder",
    }) as HTMLButtonElement;
    expect(send.disabled).toBe(true);
    fireEvent.click(
      screen.getByRole("checkbox", { name: "Merkez - Acme grubundaki talepleri seç" }),
    );
    fireEvent.click(send);
    const dialog = await screen.findByRole("dialog");
    expect(
      within(dialog).getByText(
        "2 adet ödeme talebini onaya göndermek istediğinizden emin misiniz?",
      ),
    ).toBeTruthy();
    fireEvent.click(within(dialog).getByRole("button", { name: /Tamam/ }));
    await waitFor(() =>
      expect(posts().map((c) => c.path)).toEqual([
        "/finance/payment-plans/p1/submit",
        "/fleet/advance-requests/a1/forward",
      ]),
    );
    await waitFor(() =>
      expect(screen.getByTestId("where").textContent).toBe(
        "/zto-finans/odeme-onay?statusFilter=pending",
      ),
    );
  });

  it("satır Onayla: not modalı → onay modalı → POST approve (not ile)", async () => {
    signIn(APPROVER);
    api();
    fakeApi.on("POST", /\/approve$/, {});
    renderAt("/zto-finans/odeme-onay", ROUTES);
    await screen.findByText("OT-1");
    fireEvent.click(screen.getByRole("button", { name: "OT-1 onayla" }));
    const notes = await screen.findByRole("dialog");
    expect(within(notes).getByText("Onaylama Notu")).toBeTruthy();
    fireEvent.change(within(notes).getByLabelText("Not (Opsiyonel)"), {
      target: { value: "uygun" },
    });
    fireEvent.click(within(notes).getByRole("button", { name: "Tamam" }));
    const confirm = await screen.findByText(
      "1 adet ödeme talebini onaylamak istediğinizden emin misiniz?",
    );
    fireEvent.click(
      within(confirm.closest(".modal-content") as HTMLElement).getByRole("button", {
        name: /Tamam/,
      }),
    );
    await waitFor(() =>
      expect(posts()).toEqual([
        {
          method: "POST",
          path: "/finance/approvals/PAYMENT_REQUEST/p1/approve",
          body: { note: "uygun" },
          headers: undefined,
        },
      ]),
    );
    await waitFor(() =>
      expect(screen.getByTestId("where").textContent).toBe(
        "/zto-finans/odeme-onay?statusFilter=approved",
      ),
    );
  });

  it("Reddet: gerekçe zorunlu; toplu ret her talebe aynı gerekçe; hata sayılır", async () => {
    signIn(APPROVER);
    api();
    fakeApi.on("POST", /\/reject$/, (call: { path: string }) => {
      if (call.path.includes("a1")) throw apiError(409, "STATE_INVALID", "Durum uygun değil.");
      return {};
    });
    renderAt("/zto-finans/odeme-onay", ROUTES);
    await screen.findByText("OT-1");
    fireEvent.click(screen.getByRole("checkbox", { name: "OT-1 talebini seç" }));
    fireEvent.click(screen.getByRole("checkbox", { name: "AV-7 talebini seç" }));
    fireEvent.click(screen.getByRole("button", { name: "Reddet" }));
    const notes = await screen.findByRole("dialog");
    expect(within(notes).getByText("Reddetme Notu")).toBeTruthy();
    fireEvent.click(within(notes).getByRole("button", { name: "Tamam" }));
    expect(await within(notes).findByText("Ret gerekçesi yazılmalıdır.")).toBeTruthy();
    fireEvent.change(within(notes).getByLabelText("Ret Gerekçesi"), {
      target: { value: "eksik belge" },
    });
    fireEvent.click(within(notes).getByRole("button", { name: "Tamam" }));
    const confirm = await screen.findByText(
      "2 adet ödeme talebini reddetmek istediğinizden emin misiniz?",
    );
    fireEvent.click(
      within(confirm.closest(".modal-content") as HTMLElement).getByRole("button", {
        name: /Tamam/,
      }),
    );
    await waitFor(() =>
      expect(posts().map((c) => [c.path, c.body])).toEqual([
        ["/finance/approvals/PAYMENT_REQUEST/p1/reject", { reason: "eksik belge" }],
        ["/finance/approvals/ADVANCE_REQUEST/a1/reject", { reason: "eksik belge" }],
      ]),
    );
    expect(
      await screen.findByText("1 talep işlendi, 1 talep işlenemedi: Durum uygun değil."),
    ).toBeTruthy();
    // Kısmi hatada sekme değişmez.
    expect(screen.getByTestId("where").textContent).toBe("/zto-finans/odeme-onay");
  });

  it("Excel seçili talepleri ZTO sütunlarıyla dışa aktarır", async () => {
    signIn(APPROVER);
    api();
    renderAt("/zto-finans/odeme-onay", ROUTES);
    await screen.findByText("OT-1");
    const button = screen.getByRole("button", { name: "Excel" }) as HTMLButtonElement;
    expect(button.disabled).toBe(true);
    fireEvent.click(screen.getByRole("checkbox", { name: "MS-3 talebini seç" }));
    fireEvent.click(button);
    await waitFor(() => expect(excel).toHaveBeenCalledTimes(1));
    const options = (excel.mock.calls[0] as unknown[])[0] as {
      headers: string[];
      rows: unknown[][];
      fileName: string;
    };
    expect(options.headers[0]).toBe("Tarih");
    expect(options.headers).toContain("Kayıt Tipi");
    expect(options.rows).toHaveLength(1);
    expect(options.rows[0][1]).toBe("MS-3");
    expect(options.rows[0][10]).toBe("Masraf");
    expect(options.fileName).toMatch(/^Talimat_Detaylari_\d{8}_\d{4}$/);
  });
});

describe("süzgeç ve sekmeler", () => {
  it("durum kartı sekmeyi değiştirir (?statusFilter) ve seçimi temizler; Tümü durum süzmez", async () => {
    signIn(APPROVER);
    api();
    renderAt("/zto-finans/odeme-onay", ROUTES);
    await screen.findByText("OT-1");
    fireEvent.click(screen.getByRole("button", { name: /Tamamlandı/ }));
    await waitFor(() =>
      expect(screen.getByTestId("where").textContent).toBe(
        "/zto-finans/odeme-onay?statusFilter=completed",
      ),
    );
    await waitFor(() => expect(listCalls().some((p) => p.includes("status=COMPLETED"))).toBe(true));
    fireEvent.click(screen.getByRole("link", { name: "Tümü" }));
    await waitFor(() =>
      expect(screen.getByTestId("where").textContent).toBe(
        "/zto-finans/odeme-onay?statusFilter=all",
      ),
    );
    await waitFor(() => expect(listCalls().at(-1)).not.toContain("status="));
  });

  it("Filtrele: şube seçimi iş yerlerini daraltır; kaynak ve arama sorguya gider; Temizle sıfırlar", async () => {
    signIn(APPROVER);
    api();
    renderAt("/zto-finans/odeme-onay", ROUTES);
    await screen.findByText("OT-1");
    const group = screen.getByLabelText("Şube") as HTMLSelectElement;
    await waitFor(() => expect(group.options.length).toBe(3));
    fireEvent.change(group, { target: { value: "g1" } });
    const workPlace = screen.getByLabelText("İş Yeri") as HTMLSelectElement;
    expect(Array.from(workPlace.options, (o) => o.textContent)).toEqual(["Tümü", "Merkez", "Depo"]);
    fireEvent.change(screen.getByLabelText("Kaynak"), { target: { value: "ADVANCE_REQUEST" } });
    fireEvent.change(screen.getByLabelText("Ara"), { target: { value: "AV" } });
    fireEvent.click(screen.getByRole("button", { name: /Filtrele/ }));
    await waitFor(() => {
      const last = listCalls().at(-1)!;
      expect(last).toContain("sourceType=ADVANCE_REQUEST");
      expect(last).toContain("branchId=b1&branchId=b2");
      expect(last).toContain("search=AV");
    });
    fireEvent.click(screen.getByRole("button", { name: /Temizle/ }));
    await waitFor(() => expect(listCalls().at(-1)).not.toContain("sourceType="));
    expect((screen.getByLabelText("Kaynak") as HTMLSelectElement).value).toBe("");
  });

  it("200'den fazla kayıtta Daha Fazla Yükle sonraki sayfayı ekler", async () => {
    signIn(APPROVER);
    fakeApi.on("GET", /^\/organization\/branch-tree\?/, FUND_TREE);
    fakeApi.on("GET", /^\/finance\/approvals\/facets\?/, FACETS);
    fakeApi.on("GET", /^\/finance\/approvals\?/, (call: { path: string }) =>
      call.path.includes("page=1")
        ? pageOf([makeApproval({ sourceId: "p9", referenceNo: "OT-9" })], 201, 1)
        : pageOf([makeApproval()], 201, 0),
    );
    renderAt("/zto-finans/odeme-onay", ROUTES);
    await screen.findByText("OT-1");
    fireEvent.click(screen.getByRole("button", { name: "Daha Fazla Yükle (200 kayıt daha)" }));
    expect(await screen.findByText("OT-9")).toBeTruthy();
    expect(screen.queryByRole("button", { name: /Daha Fazla Yükle/ })).toBeNull();
  });
});
