import { describe, expect, it } from "vitest";
import type { AccountBankAccount } from "../../../../pages/finance/types";
import {
  bankAccountsPath,
  compactIban,
  errorInfo,
  filterBankAccounts,
  followUpActions,
  formatIban,
  ibanLooksValid,
  initialInstruction,
  instructionBody,
  instructionErrors,
  itemPath,
  mixedCurrencies,
  needsRate,
  parseRate,
  payBody,
  payErrors,
  singleWorkPlace,
  tabFollowUps,
  totalsByCurrency,
} from "./paymentFlowLogic";
import { makeApproval } from "./paymentApprovalTestUtils";

const all = { approve: true, pay: true };
const none = { approve: false, pay: false };

function account(overrides: Partial<AccountBankAccount> = {}): AccountBankAccount {
  return {
    id: "ba1",
    accountId: "acc1",
    accountCode: "120.01",
    accountName: "Kuzey Lojistik",
    accountType: "SUPPLIER",
    bankName: "Ziraat",
    branchName: "Konak",
    accountNumber: null,
    accountNumberMasked: null,
    iban: "TR330006100519786457841326",
    ibanMasked: "TR33 **** 1326",
    holderName: "Kuzey Lojistik A.Ş.",
    currency: "TRY",
    accountKind: "DEMAND",
    category: "MAIN",
    openedOn: null,
    lastTransactionOn: null,
    description: "Ana hesap",
    active: true,
    createdBy: "x",
    createdAt: "2026-01-01T00:00:00Z",
    updatedBy: "x",
    updatedAt: "2026-01-01T00:00:00Z",
    updateCount: 0,
    ...overrides,
  };
}

describe("talimat/ödeme düğmeleri", () => {
  it("Onaylandı: Talimat Ver (FINANCE_APPROVE) ve Ödemeyi Kaydet (FINANCE_PAYMENT_CREATE)", () => {
    const item = makeApproval({ status: "APPROVED" });
    expect(followUpActions(item, all)).toEqual({ instruct: true, pay: true, detail: false });
    expect(followUpActions(item, { approve: false, pay: true })).toEqual({
      instruct: false,
      pay: true,
      detail: false,
    });
    expect(followUpActions(item, none)).toEqual({ instruct: false, pay: false, detail: false });
  });

  it("Talimat Verildi: ödeme + detay; Tamamlandı yalnız detay; diğerleri hiçbiri", () => {
    expect(followUpActions(makeApproval({ status: "INSTRUCTED" }), all)).toEqual({
      instruct: false,
      pay: true,
      detail: true,
    });
    expect(followUpActions(makeApproval({ status: "COMPLETED" }), none)).toEqual({
      instruct: false,
      pay: false,
      detail: true,
    });
    for (const status of ["PENDING", "AWAITING_APPROVAL", "REJECTED"] as const) {
      expect(followUpActions(makeApproval({ status }), all)).toEqual({
        instruct: false,
        pay: false,
        detail: false,
      });
    }
  });

  it("sekme düğmeleri: Onaylanan → Talimat Ver + Ödemeyi Kaydet; Talimat Verilen → Ödemeyi Kaydet", () => {
    expect(tabFollowUps("approved", all)).toEqual({ instruct: true, pay: true });
    expect(tabFollowUps("ordered", all)).toEqual({ instruct: false, pay: true });
    expect(tabFollowUps("ordered", none)).toEqual({ instruct: false, pay: false });
    expect(tabFollowUps("pending", all)).toEqual({ instruct: false, pay: false });
  });

  it("uç yolu kaynak türü ve kimlikle", () => {
    expect(itemPath(makeApproval({ sourceId: "a/b" }), "pay")).toBe(
      "/finance/approvals/PAYMENT_REQUEST/a%2Fb/pay",
    );
    expect(itemPath(makeApproval({ sourceType: "ADVANCE_REQUEST" }), "instruct")).toBe(
      "/finance/approvals/ADVANCE_REQUEST/p1/instruct",
    );
  });

  it("tek iş yeri kuralı (ZTO tek banka) ve para birimi toplamları", () => {
    const a = makeApproval();
    const b = makeApproval({ sourceId: "p2", amount: "250.50" });
    const c = makeApproval({ sourceId: "p3", branchId: "b2", currency: "EUR", amount: 10 });
    expect(singleWorkPlace([a, b])).toBe(true);
    expect(singleWorkPlace([a, c])).toBe(false);
    expect(singleWorkPlace([])).toBe(true);
    expect(totalsByCurrency([a, b, c])).toEqual([
      { currency: "TRY", amount: 1750.5 },
      { currency: "EUR", amount: 10 },
    ]);
    expect(mixedCurrencies([a, b])).toBe(false);
    expect(mixedCurrencies([a, c])).toBe(true);
  });
});

describe("IBAN", () => {
  it("boşluksuz büyük harf, dörtlü gruplar, ZTO kuralı (TR + en az 26)", () => {
    expect(compactIban(" tr33 0006 1005 1978 6457 8413 26 ")).toBe("TR330006100519786457841326");
    expect(formatIban("TR330006100519786457841326")).toBe("TR33 0006 1005 1978 6457 8413 26");
    expect(ibanLooksValid("TR33 0006 1005 1978 6457 8413 26")).toBe(true);
    expect(ibanLooksValid("DE89370400440532013000")).toBe(false);
    expect(ibanLooksValid("TR3300061005")).toBe(false);
  });

  it("kayıtlı hesap araması: unvan/talep sahibi ve para birimiyle; yerel süzgeç ZTO alanlarında", () => {
    expect(bankAccountsPath("Kuzey Lojistik", "USD")).toBe(
      "/finance/bank-accounts?q=Kuzey+Lojistik&currency=USD&active=true&page=0&size=50",
    );
    expect(bankAccountsPath("", null)).toBe("/finance/bank-accounts?active=true&page=0&size=50");
    const list = [account(), account({ id: "ba2", bankName: "Garanti", iban: "TR12 0006 2000" })];
    expect(filterBankAccounts(list, "garanti").map((a) => a.id)).toEqual(["ba2"]);
    expect(filterBankAccounts(list, "TR33 0006").map((a) => a.id)).toEqual(["ba1"]);
    expect(filterBankAccounts(list, "ana hesap")).toHaveLength(2);
    expect(filterBankAccounts(list, "  ")).toHaveLength(2);
    // Tam IBAN'ı gelmeyen (maskeli) hesap seçilemez.
    expect(filterBankAccounts([account({ iban: null })], "")).toEqual([]);
  });
});

describe("talimat satırı", () => {
  it("başlangıç: kayıtlı listeden seçim, açıklama talepten, tarih bugün", () => {
    expect(initialInstruction(makeApproval(), "2026-11-23")).toEqual({
      mode: "list",
      iban: "",
      holder: "",
      bank: "",
      branch: "",
      date: "2026-11-23",
      note: "Kasım ödemesi",
    });
    expect(initialInstruction(makeApproval({ description: null }), "2026-11-23").note).toBe("");
  });

  it("zorunlu alanlar: IBAN (seçim ya da elle, ZTO kuralı), açıklama, tarih", () => {
    const row = initialInstruction(makeApproval(), "2026-11-23");
    expect(instructionErrors(row)).toEqual({ iban: "required" });
    expect(instructionErrors({ ...row, mode: "manual", iban: "TR12" })).toEqual({
      iban: "invalid",
    });
    expect(
      instructionErrors({ ...row, iban: "TR330006100519786457841326", note: " ", date: "" }),
    ).toEqual({ note: "required", date: "required" });
    expect(instructionErrors({ ...row, iban: "TR330006100519786457841326" })).toEqual({});
  });

  it("istek gövdesi: IBAN boşluksuz, boş alıcı adı gönderilmez", () => {
    const row = {
      ...initialInstruction(makeApproval(), "2026-11-23"),
      mode: "manual" as const,
      iban: "tr33 0006 1005 1978 6457 8413 26",
      note: " EFT ",
    };
    expect(instructionBody(row)).toEqual({
      iban: "TR330006100519786457841326",
      holder: undefined,
      note: "EFT",
      self: false,
    });
    expect(instructionBody({ ...row, holder: "Kuzey" }).holder).toBe("Kuzey");
  });
});

describe("ödeme formu", () => {
  const form = { fundId: "f1", date: "2026-11-23", rate: "", note: "", file: null };

  it("zorunlu: banka/kasa ve tarih; kur girilirse pozitif sayı", () => {
    expect(payErrors({ ...form, fundId: "", date: "" })).toEqual({
      fund: "required",
      date: "required",
    });
    expect(payErrors({ ...form, rate: "abc" })).toEqual({ rate: "invalid" });
    expect(payErrors({ ...form, rate: "-1" })).toEqual({ rate: "invalid" });
    expect(payErrors({ ...form, rate: "36,25" })).toEqual({});
    expect(payErrors(form)).toEqual({});
  });

  it("kur virgüllü yazılabilir; boşsa gönderilmez (günlük kur)", () => {
    expect(parseRate("36,25")).toBe(36.25);
    expect(parseRate("")).toBeNull();
    expect(parseRate("x")).toBeNaN();
    expect(payBody(form)).toEqual({
      fundAccountId: "f1",
      date: "2026-11-23",
      exchangeRate: undefined,
      note: undefined,
    });
    expect(payBody({ ...form, rate: "1,5", note: " dekontlu " })).toEqual({
      fundAccountId: "f1",
      date: "2026-11-23",
      exchangeRate: 1.5,
      note: "dekontlu",
    });
  });

  it("çapraz kur: talep para birimi hesabınkinden farklıysa kur alanı açılır", () => {
    const usd = makeApproval({ currency: "USD" });
    expect(needsRate([usd], { currency: "TRY" })).toBe(true);
    expect(needsRate([makeApproval()], { currency: "TRY" })).toBe(false);
    expect(needsRate([makeApproval({ currency: null })], { currency: "TRY" })).toBe(false);
    expect(needsRate([usd], null)).toBe(false);
  });
});

describe("sunucu hatası", () => {
  it("kod, ileti ve uyarı satırları (details) okunur", () => {
    const error = Object.assign(new Error("Talep onaylanmadan ödenemez."), {
      status: 409,
      body: {
        code: "PAYMENT_APPROVAL_REQUIRED",
        message: "Talep onaylanmadan ödenemez.",
        details: ["Eşik: 1.000,00 ₺"],
      },
    });
    expect(errorInfo(error, "x")).toEqual({
      status: 409,
      code: "PAYMENT_APPROVAL_REQUIRED",
      message: "Talep onaylanmadan ödenemez.",
      details: ["Eşik: 1.000,00 ₺"],
    });
    expect(errorInfo("boom", "Bir hata oluştu!")).toEqual({
      status: 0,
      code: "",
      message: "Bir hata oluştu!",
      details: [],
    });
    expect(errorInfo(new Error("ağ"), "x")).toEqual({
      status: 0,
      code: "",
      message: "ağ",
      details: [],
    });
  });
});
