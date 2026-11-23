// @vitest-environment jsdom
import { cleanup, configure, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../../i18n";
import { apiError, fakeApi, renderAt, signIn } from "../definitions/definitionTestUtils";
import { FUND_TREE, makeFund } from "../funds/fundsTestUtils";
import type { ApprovalItem, ApprovalStatus } from "./paymentApprovalLogic";
import { PaymentApprovalPage } from "./PaymentApprovalPage";
import { makeApproval } from "./paymentApprovalTestUtils";

// Uzun akış: tam koşuda (yük altında) ilk çizim 1 sn'yi aşabiliyor.
configure({ asyncUtilTimeout: 5000 });

vi.mock("../../../../api/client", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../../api/client")>()),
  apiGet: (path: string) => fakeApi.request("GET", path),
  apiRequest: (method: string, path: string, body?: unknown) => fakeApi.request(method, path, body),
  apiUpload: (path: string, form: FormData) => fakeApi.request("POST", path, form),
}));

const excel = vi.hoisted(() => vi.fn(async () => undefined));
vi.mock("../../../export", async (importOriginal) => ({
  ...(await importOriginal<typeof import("../../../export")>()),
  exportExcel: excel,
}));

const ALL = ["FINANCE_VIEW", "FINANCE_APPROVE", "FINANCE_PAYMENT_CREATE"];
const ROUTES = { "odeme-onay": <PaymentApprovalPage /> };
const IBAN = "TR330006100519786457841326";

const pageOf = (content: ApprovalItem[]) => ({
  content,
  page: 0,
  size: 200,
  totalElements: content.length,
  totalPages: 1,
});

const ACCOUNT = {
  id: "ba1",
  accountId: "acc1",
  accountCode: "320.01",
  accountName: "Kuzey Lojistik",
  accountType: "SUPPLIER",
  bankName: "Ziraat",
  branchName: "Konak",
  accountNumber: null,
  accountNumberMasked: null,
  iban: IBAN,
  ibanMasked: "TR33 **** 1326",
  holderName: "Kuzey Lojistik A.Ş.",
  currency: "TRY",
  accountKind: "DEMAND",
  category: "MAIN",
  openedOn: null,
  lastTransactionOn: null,
  description: null,
  active: true,
  createdBy: "x",
  createdAt: "2026-01-01T00:00:00Z",
  updatedBy: "x",
  updatedAt: "2026-01-01T00:00:00Z",
  updateCount: 0,
};

/** Durumu POST'larla ilerleyen tek talep (sahte sunucu). */
function statefulApi(initial: Partial<ApprovalItem> = {}) {
  let item = makeApproval({ status: "PENDING", ...initial });
  const set = (patch: Partial<ApprovalItem>) => {
    item = { ...item, ...patch };
    return item;
  };
  fakeApi.on("GET", /^\/organization\/branch-tree\?/, FUND_TREE);
  fakeApi.on("GET", /^\/finance\/approvals\/facets\?/, () => [
    { field: "status", truncated: false, values: [{ value: item.status, label: "", count: 1 }] },
  ]);
  fakeApi.on("GET", /^\/finance\/approvals\?/, (call: { path: string }) => {
    const status = new URLSearchParams(call.path.split("?")[1]).get("status");
    return pageOf(!status || status === item.status ? [item] : []);
  });
  fakeApi.on("POST", /submit$/, () => set({ status: "AWAITING_APPROVAL" }));
  fakeApi.on("POST", /\/approve$/, () =>
    set({ status: "APPROVED", approvedByName: "Patron", approvedAt: "2026-11-20T10:00:00Z" }),
  );
  fakeApi.on("GET", /^\/finance\/bank-accounts\?/, pageOf([ACCOUNT as never]));
  fakeApi.on("POST", /\/instruct$/, () =>
    set({
      status: "INSTRUCTED",
      instructedAt: "2026-11-21T10:00:00Z",
      instructionHolder: "Kuzey Lojistik A.Ş.",
      instructionIbanMasked: "TR33 **** 1326",
      evidenceId: "ev1",
    }),
  );
  fakeApi.on("GET", /^\/finance\/funds\?/, [
    makeFund(),
    makeFund({ id: "k1", kind: "CASH", name: "Merkez Kasa", bankName: null }),
  ]);
  fakeApi.on("POST", /\/pay$/, () =>
    set({ status: "COMPLETED", paidByName: "Ayşe", paidAt: "2026-11-23T10:00:00Z" }),
  );
  fakeApi.on("POST", /^\/files\?/, (call: { path: string }) => {
    set({ hasReceipt: true });
    return { id: "file1", fileName: "dekont.pdf", path: call.path };
  });
  return { current: () => item, set };
}

const posts = () => fakeApi.calls.filter((c) => c.method === "POST");
const where = () => screen.getByTestId("where").textContent;
const dialogTitled = async (name: string) => {
  const title = await screen.findByRole("heading", { name });
  return title.closest(".modal-content") as HTMLElement;
};
const confirmOk = async (text: string) => {
  const message = await screen.findByText(text);
  fireEvent.click(
    within(message.closest(".modal-content") as HTMLElement).getByRole("button", { name: /Tamam/ }),
  );
};

beforeEach(() => {
  fakeApi.reset();
  excel.mockClear();
});
afterEach(cleanup);

describe("Ödeme Onay uçtan uca akış (P6-Z2)", () => {
  it("talep → onaya gönder → onayla → talimat → ödeme + dekont → Tamamlandı", async () => {
    signIn(ALL);
    statefulApi();
    renderAt("/zto-finans/odeme-onay?statusFilter=awaiting", ROUTES);

    // 1) Beklemede → Onaya Gönder
    fireEvent.click(await screen.findByRole("button", { name: "OT-1 onaya gönder" }));
    await confirmOk("1 adet ödeme talebini onaya göndermek istediğinizden emin misiniz?");
    await waitFor(() => expect(where()).toBe("/zto-finans/odeme-onay?statusFilter=pending"));

    // 2) Onay Bekliyor → Onayla
    fireEvent.click(await screen.findByRole("button", { name: "OT-1 onayla" }));
    const notes = await screen.findByRole("dialog");
    fireEvent.click(within(notes).getByRole("button", { name: "Tamam" }));
    await confirmOk("1 adet ödeme talebini onaylamak istediğinizden emin misiniz?");
    await waitFor(() => expect(where()).toBe("/zto-finans/odeme-onay?statusFilter=approved"));
    expect(await screen.findByText("Onaylayan: Patron")).toBeTruthy();

    // 3) Onaylandı → Talimat Ver (kayıtlı IBAN seçimi)
    fireEvent.click(await screen.findByRole("button", { name: "OT-1 talimat ver" }));
    const instruction = await dialogTitled("Banka Talimatı Detayları");
    expect(instruction.closest("#orderDetailModal")).not.toBeNull();
    const option = await within(instruction).findByRole("button", {
      name: /TR33 0006 1005 1978 6457 8413 26/,
    });
    fireEvent.click(option);
    expect(within(instruction).getByText("Kuzey Lojistik A.Ş.")).toBeTruthy();
    expect(within(instruction).getByText("Ziraat")).toBeTruthy();
    fireEvent.click(
      within(instruction).getByRole("button", { name: "Bankaya Talimat Ver ve Excel İndir" }),
    );
    await waitFor(() => expect(where()).toBe("/zto-finans/odeme-onay?statusFilter=ordered"));
    const instruct = posts().find((c) => c.path.endsWith("/instruct"))!;
    expect(instruct.path).toBe("/finance/approvals/PAYMENT_REQUEST/p1/instruct");
    expect(instruct.body).toEqual({
      iban: IBAN,
      holder: "Kuzey Lojistik A.Ş.",
      note: "Kasım ödemesi",
      self: false,
    });
    expect(excel).toHaveBeenCalledTimes(1);
    const sheet = (excel.mock.calls[0] as unknown[])[0] as { headers: string[]; rows: unknown[][] };
    expect(sheet.headers).toEqual([
      "KAYIT TIPI",
      "ODEME TARIHI",
      "ALICI BANKA",
      "ALICI SUBE",
      "ALICIHESAPNO",
      "EFT/HAVALE TUTARI",
      "ACIKLAMA",
      "ALICI ADI/SOYADI",
    ]);
    expect(sheet.rows[0]).toEqual([
      "EFT/Havale",
      expect.stringMatching(/^\d{2}\.\d{2}\.\d{4}$/),
      "Ziraat",
      "Konak",
      "TR33 0006 1005 1978 6457 8413 26",
      1500,
      "Kasım ödemesi",
      "Kuzey Lojistik A.Ş.",
    ]);

    // 4) Talimat Verildi → Ödemeyi Kaydet + dekont
    fireEvent.click(await screen.findByRole("button", { name: "OT-1 ödemeyi kaydet" }));
    const pay = await dialogTitled("Ödemeyi Kaydet");
    const fund = within(pay).getByLabelText(/Banka \/ Kasa/) as HTMLSelectElement;
    await waitFor(() => expect(fund.options.length).toBe(3));
    fireEvent.change(fund, { target: { value: "f1" } });
    expect(within(pay).getByText("0,00 ₺")).toBeTruthy(); // kalan bakiye 1.500 − 1.500
    const receipt = new File(["%PDF"], "dekont.pdf", { type: "application/pdf" });
    fireEvent.change(within(pay).getByLabelText("Dekont"), { target: { files: [receipt] } });
    fireEvent.click(within(pay).getByRole("button", { name: "Ödemeyi Kaydet" }));
    await waitFor(() => expect(where()).toBe("/zto-finans/odeme-onay?statusFilter=completed"));
    const payCall = posts().find((c) => c.path.endsWith("/pay"))!;
    expect(payCall.path).toBe("/finance/approvals/PAYMENT_REQUEST/p1/pay");
    expect(payCall.body).toEqual({
      fundAccountId: "f1",
      date: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/),
      exchangeRate: undefined,
      note: undefined,
    });
    const upload = posts().find((c) => c.path.startsWith("/files?"))!;
    expect(upload.path).toBe("/files?ownerType=PAYMENT_EVIDENCE&ownerId=ev1");
    expect((upload.body as FormData).get("file")).toBe(receipt);

    // 5) Tamamlandı: satırda durum, onaylayan ve ödeyen
    expect(await screen.findByText("Ödeyen: Ayşe")).toBeTruthy();
    expect(screen.getByText("Tamamlandı", { selector: "td .badge" })).toBeTruthy();
    expect(screen.getByText("Onaylayan: Patron")).toBeTruthy();
  }, 20_000);
});

describe("talimat modalı", () => {
  it("zorunlu alanlar ve 'Kendim Girmek İstiyorum' elle IBAN (ZTO kuralı)", async () => {
    signIn(ALL);
    const api = statefulApi({ status: "APPROVED" });
    fakeApi.on("GET", /^\/finance\/bank-accounts\?/, pageOf([]));
    renderAt("/zto-finans/odeme-onay?statusFilter=approved", ROUTES);
    fireEvent.click(await screen.findByRole("button", { name: "OT-1 talimat ver" }));
    const modal = await dialogTitled("Banka Talimatı Detayları");
    expect(await within(modal).findByText(/Kayıtlı banka hesabı bulunamadı/)).toBeTruthy();
    fireEvent.change(within(modal).getByLabelText("OT-1 açıklama"), { target: { value: "" } });
    fireEvent.click(
      within(modal).getByRole("button", { name: "Bankaya Talimat Ver ve Excel İndir" }),
    );
    expect(await within(modal).findByText("Alıcı IBAN seçiniz ya da giriniz.")).toBeTruthy();
    expect(within(modal).getByText("Açıklama zorunludur.")).toBeTruthy();
    expect(
      await screen.findByText("Lütfen tüm zorunlu alanları eksiksiz doldurunuz!"),
    ).toBeTruthy();

    fireEvent.click(within(modal).getByRole("button", { name: /Kendim Girmek İstiyorum/ }));
    const manual = within(modal).getByLabelText("OT-1 alıcı IBAN");
    fireEvent.change(manual, { target: { value: "DE89 3704" } });
    fireEvent.change(within(modal).getByLabelText("OT-1 açıklama"), {
      target: { value: "EFT" },
    });
    fireEvent.click(
      within(modal).getByRole("button", { name: "Bankaya Talimat Ver ve Excel İndir" }),
    );
    expect(
      await within(modal).findByText("Geçerli bir Türkiye IBAN numarası giriniz!"),
    ).toBeTruthy();
    expect(posts()).toEqual([]);

    // İptal (×) kayıtlı hesap listesine döner; yeniden elle giriş.
    fireEvent.click(within(modal).getByRole("button", { name: "OT-1 elle girişi iptal et" }));
    expect(within(modal).queryByLabelText("OT-1 alıcı IBAN")).toBeNull();
    fireEvent.click(within(modal).getByRole("button", { name: /Kendim Girmek İstiyorum/ }));
    fireEvent.change(within(modal).getByLabelText("OT-1 alıcı IBAN"), {
      target: { value: "tr33 0006 1005 1978 6457 8413 26" },
    });
    fireEvent.click(
      within(modal).getByRole("button", { name: "Bankaya Talimat Ver ve Excel İndir" }),
    );
    await waitFor(() => expect(api.current().status).toBe("INSTRUCTED"));
    expect(posts()[0].body).toEqual({
      iban: IBAN,
      holder: "Kuzey Lojistik",
      note: "EFT",
      self: false,
    });
  });

  it("sunucu hatası modalda kalır (IBAN_INVALID); seçimi değiştir ile listeye dönülür", async () => {
    signIn(ALL);
    statefulApi({ status: "APPROVED" });
    fakeApi.on("POST", /\/instruct$/, () => {
      throw apiError(400, "IBAN_INVALID", "IBAN geçersiz.");
    });
    renderAt("/zto-finans/odeme-onay?statusFilter=approved", ROUTES);
    fireEvent.click(await screen.findByRole("button", { name: "OT-1 talimat ver" }));
    const modal = await dialogTitled("Banka Talimatı Detayları");
    fireEvent.click(await within(modal).findByRole("button", { name: /TR33 0006/ }));
    fireEvent.click(within(modal).getByRole("button", { name: /Değiştir/ }));
    expect(within(modal).getByLabelText("OT-1 alıcı hesap ara")).toBeTruthy();
    fireEvent.change(within(modal).getByLabelText("OT-1 alıcı hesap ara"), {
      target: { value: "garanti" },
    });
    expect(within(modal).queryByRole("button", { name: /TR33 0006/ })).toBeNull();
    fireEvent.change(within(modal).getByLabelText("OT-1 alıcı hesap ara"), {
      target: { value: "" },
    });
    fireEvent.click(within(modal).getByRole("button", { name: /TR33 0006/ }));
    fireEvent.click(
      within(modal).getByRole("button", { name: "Bankaya Talimat Ver ve Excel İndir" }),
    );
    expect(await within(modal).findByText("OT-1: IBAN geçersiz.")).toBeTruthy();
    expect(excel).not.toHaveBeenCalled();
    expect(where()).toBe("/zto-finans/odeme-onay?statusFilter=approved");
  });

  it("toplu talimat tek iş yerinden olmalı (ZTO tek banka kuralı)", async () => {
    signIn(ALL);
    fakeApi.on("GET", /^\/organization\/branch-tree\?/, FUND_TREE);
    fakeApi.on("GET", /^\/finance\/approvals\/facets\?/, []);
    fakeApi.on(
      "GET",
      /^\/finance\/approvals\?/,
      pageOf([
        makeApproval({ status: "APPROVED" }),
        makeApproval({ status: "APPROVED", sourceId: "p2", referenceNo: "OT-2", branchId: "b2" }),
      ]),
    );
    renderAt("/zto-finans/odeme-onay?statusFilter=approved", ROUTES);
    await screen.findByText("OT-2");
    fireEvent.click(screen.getByRole("checkbox", { name: "OT-1 talebini seç" }));
    fireEvent.click(screen.getByRole("checkbox", { name: "OT-2 talebini seç" }));
    fireEvent.click(screen.getByRole("button", { name: "Bankaya Talimat Ver" }));
    expect(
      await screen.findByText("Talimat vermek için lütfen tek bir iş yerinden talepleri seçiniz."),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole("button", { name: "Ödemeyi Kaydet" }));
    expect(
      await screen.findByText("Ödeme kaydetmek için lütfen tek bir iş yerinden talepleri seçiniz."),
    ).toBeTruthy();
    expect(screen.queryByRole("heading", { name: "Banka Talimatı Detayları" })).toBeNull();
  });
});

describe("ödeme modalı", () => {
  it("zorunlu banka/kasa; 409 onaysız ödeme ZTO uyarı kutusunda (eşik satırıyla)", async () => {
    signIn(ALL);
    statefulApi({ status: "APPROVED" });
    fakeApi.on("POST", /\/pay$/, () => {
      throw Object.assign(new Error("Talep onaylanmadan ödenemez; tutar eşiğin üstünde."), {
        status: 409,
        body: {
          code: "PAYMENT_APPROVAL_REQUIRED",
          message: "Talep onaylanmadan ödenemez; tutar eşiğin üstünde.",
          details: ["Onaysız ödeme eşiği: 1.000,00 ₺"],
        },
      });
    });
    renderAt("/zto-finans/odeme-onay?statusFilter=approved", ROUTES);
    fireEvent.click(await screen.findByRole("button", { name: "OT-1 ödemeyi kaydet" }));
    const pay = await dialogTitled("Ödemeyi Kaydet");
    fireEvent.click(within(pay).getByRole("button", { name: "Ödemeyi Kaydet" }));
    expect(await within(pay).findByText("Banka veya kasa seçiniz.")).toBeTruthy();
    expect(posts()).toEqual([]);
    const fund = within(pay).getByLabelText(/Banka \/ Kasa/) as HTMLSelectElement;
    await waitFor(() => expect(fund.options.length).toBe(3));
    fireEvent.change(fund, { target: { value: "k1" } });
    expect(within(pay).queryByText("Banka veya kasa seçiniz.")).toBeNull();
    fireEvent.click(within(pay).getByRole("button", { name: "Ödemeyi Kaydet" }));
    const alert = await within(pay).findByRole("alert");
    expect(alert.textContent).toContain("Onay gerekli");
    expect(alert.textContent).toContain("Talep onaylanmadan ödenemez; tutar eşiğin üstünde.");
    expect(within(pay).getByRole("note").textContent).toBe("Onaysız ödeme eşiği: 1.000,00 ₺");
    expect(where()).toBe("/zto-finans/odeme-onay?statusFilter=approved");
  });

  it("çapraz kur: döviz talep TL hesaptan ödenirken kur alanı; geçersiz kur reddedilir; dekont hatası uyarı", async () => {
    signIn(ALL);
    statefulApi({ status: "INSTRUCTED", currency: "USD", amount: 100, evidenceId: "ev9" });
    fakeApi.on("POST", /^\/files\?/, () => {
      throw apiError(413, "FILE_TOO_LARGE", "Dosya çok büyük.");
    });
    renderAt("/zto-finans/odeme-onay?statusFilter=ordered", ROUTES);
    fireEvent.click(await screen.findByRole("button", { name: "OT-1 ödemeyi kaydet" }));
    const pay = await dialogTitled("Ödemeyi Kaydet");
    const fund = within(pay).getByLabelText(/Banka \/ Kasa/) as HTMLSelectElement;
    await waitFor(() => expect(fund.options.length).toBe(3));
    expect(within(pay).queryByLabelText("Döviz Kuru")).toBeNull();
    fireEvent.change(fund, { target: { value: "f1" } });
    expect(within(pay).getByText(/para birimi \(TRY\) talepten farklı/)).toBeTruthy();
    const rate = within(pay).getByLabelText("Döviz Kuru");
    fireEvent.change(rate, { target: { value: "0" } });
    fireEvent.click(within(pay).getByRole("button", { name: "Ödemeyi Kaydet" }));
    expect(await within(pay).findByText("Kur sıfırdan büyük bir sayı olmalıdır.")).toBeTruthy();
    fireEvent.change(rate, { target: { value: "34,5" } });
    fireEvent.change(within(pay).getByLabelText("Açıklama"), { target: { value: " dekontlu " } });
    fireEvent.change(within(pay).getByLabelText("Dekont"), {
      target: { files: [new File(["x"], "d.png", { type: "image/png" })] },
    });
    fireEvent.click(within(pay).getByRole("button", { name: "Ödemeyi Kaydet" }));
    await waitFor(() => expect(where()).toBe("/zto-finans/odeme-onay?statusFilter=completed"));
    expect(posts().find((c) => c.path.endsWith("/pay"))!.body).toMatchObject({
      exchangeRate: 34.5,
      note: "dekontlu",
    });
    expect(
      (
        await screen.findAllByText("Ödeme kaydedildi ancak dekont yüklenemedi: Dosya çok büyük.")
      )[0],
    ).toBeTruthy();
  });
});

describe("talimat detayı", () => {
  it("alıcı, onaylayanlar, ödeyen ve dekont; eksik dekont yüklenir", async () => {
    signIn(ALL);
    const done: Partial<Record<keyof ApprovalItem, unknown>> & { status: ApprovalStatus } = {
      status: "COMPLETED",
      firstApprovedByName: "Müdür",
      approvedByName: "Patron",
      instructionHolder: "Kuzey Lojistik A.Ş.",
      instructionIbanMasked: "TR33 **** 1326",
      instructionNote: "EFT",
      paidByName: "Ayşe",
      evidenceId: "ev1",
    };
    statefulApi(done as Partial<ApprovalItem>);
    let files: unknown[] = [];
    fakeApi.on("GET", /^\/files\?ownerType=PAYMENT_EVIDENCE&ownerId=ev1$/, () => files);
    fakeApi.on("POST", /^\/files\?/, () => {
      files = [
        { id: "file1", fileName: "dekont.pdf", sizeBytes: 3, createdBy: "a", createdAt: "" },
      ];
      return files[0];
    });
    renderAt("/zto-finans/odeme-onay?statusFilter=completed", ROUTES);
    expect(await screen.findByText("1. Onay: Müdür")).toBeTruthy();
    fireEvent.click(await screen.findByRole("button", { name: "OT-1 talimat detayı" }));
    const modal = await dialogTitled("Banka Talimatı Detayları");
    expect(within(modal).getByText("TR33 **** 1326")).toBeTruthy();
    expect(within(modal).getByText("Müdür")).toBeTruthy();
    expect(within(modal).getByText("Patron")).toBeTruthy();
    expect(within(modal).getByText("Ayşe")).toBeTruthy();
    expect(await within(modal).findByText("Dekont eksik")).toBeTruthy();
    fireEvent.change(within(modal).getByLabelText("Dekont Yükle"), {
      target: { files: [new File(["x"], "dekont.pdf", { type: "application/pdf" })] },
    });
    expect(await within(modal).findByRole("button", { name: "dekont.pdf" })).toBeTruthy();
    expect(posts().map((c) => c.path)).toEqual(["/files?ownerType=PAYMENT_EVIDENCE&ownerId=ev1"]);
    fireEvent.click(within(modal).getAllByRole("button", { name: "Kapat" }).at(-1)!);
    await waitFor(() =>
      expect(screen.queryByRole("heading", { name: "Banka Talimatı Detayları" })).toBeNull(),
    );
  });

  it("ödeme yetkisi yoksa ödeme düğmesi ve dekont yükleme yok; talimat 'ödemede girilecek'", async () => {
    signIn(["FINANCE_VIEW", "FINANCE_APPROVE"]);
    statefulApi({ status: "INSTRUCTED", instructionSelf: true, evidenceId: null });
    renderAt("/zto-finans/odeme-onay?statusFilter=ordered", ROUTES);
    fireEvent.click(await screen.findByRole("button", { name: "OT-1 talimat detayı" }));
    expect(screen.queryByRole("button", { name: "OT-1 ödemeyi kaydet" })).toBeNull();
    expect(screen.queryByRole("button", { name: "Ödemeyi Kaydet" })).toBeNull();
    const modal = await dialogTitled("Banka Talimatı Detayları");
    expect(within(modal).getByText("Alıcı bilgisi ödemede girilecek")).toBeTruthy();
    expect(within(modal).getByText("Dekont yüklenmemiş.")).toBeTruthy();
    expect(within(modal).queryByLabelText("Dekont Yükle")).toBeNull();
  });
});
