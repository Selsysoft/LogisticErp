// @vitest-environment jsdom
import { cleanup, configure, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import "../../../i18n";
import { branch, page, pick, renderPage, signIn } from "../maintenance/testHelpers";
import { VehiclePolicySection } from "./VehiclePolicySection";

configure({ asyncUtilTimeout: 5000 });

type Call = { method: string; path: string; body?: unknown };
const calls: Call[] = [];
let policies: unknown[] = [];

const policy = (extra: Record<string, unknown> = {}) => ({
  id: "p1",
  companyId: "c1",
  branchId: "b1",
  vehicleId: "v1",
  plate: "34 ABC 123",
  type: "TRAFFIC_INSURANCE",
  policyNo: "TR-100",
  insurerName: "Anadolu",
  supplierAccountId: null,
  startDate: "2026-03-01",
  endDate: "2027-02-28",
  money: { amount: "12000.00", currency: "TRY" },
  tlAmount: 12000,
  paymentDate: "2026-03-01",
  description: null,
  status: "ACTIVE",
  terminatedOn: null,
  reversedOn: null,
  vehicleExpenseId: "e1",
  complianceDocumentId: "d1",
  ...extra,
});

const allocation = {
  vehicleId: "v1",
  year: 2026,
  months: Array.from({ length: 12 }, (_, i) => ({
    month: i + 1,
    amount: i >= 2 ? 1000 : 0,
  })),
  policies: [
    {
      policyId: "p1",
      policyNo: "TR-100",
      type: "TRAFFIC_INSURANCE",
      startDate: "2026-03-01",
      endDate: "2027-02-28",
      terminatedOn: null,
      tlAmount: 12000,
      allocatedInYear: 10000,
      remainingAmount: 2000,
      remainingFrom: "2027-01-01",
      remainingTo: "2027-02-28",
    },
  ],
  total: 10000,
  remainingTotal: 2000,
};

vi.mock("../../../api/client", async (importOriginal) => {
  const original = await importOriginal<typeof import("../../../api/client")>();
  return {
    ...original,
    apiGet: async (path: string) => {
      calls.push({ method: "GET", path });
      if (path.includes("/policy-allocation")) return allocation;
      if (path.endsWith("/policies")) return policies;
      if (path.startsWith("/organization/branches")) return page([branch]);
      if (path === "/fleet/options") {
        return { suppliers: [{ id: "sup1", label: "Sigorta A.Ş." }], funds: [] };
      }
      if (path.startsWith("/finance/currencies")) return [{ code: "TRY", name: "Türk lirası" }];
      return page([]);
    },
    apiRequest: async (method: string, path: string, body?: unknown) => {
      calls.push({ method, path, body });
      return { id: "new1" };
    },
  };
});

beforeEach(() => {
  calls.length = 0;
  policies = [policy()];
  signIn(["FLEET_VIEW", "FLEET_EDIT", "FINANCIAL_VIEW"]);
});
afterEach(cleanup);

describe("VehiclePolicySection", () => {
  it("poliçeyi ve 12 aylık dağıtım tablosunu (toplam, kalan) gösterir", async () => {
    renderPage(<VehiclePolicySection vehicleId="v1" branchId="b1" />);
    expect(await screen.findByText("TR-100")).toBeTruthy();
    const table = await screen.findByRole("table", { name: "Aylık dağıtım" });
    expect(within(table).getAllByRole("row").length).toBe(1 + 12 + 2);
    expect(within(table).getByText("10.000,00")).toBeTruthy();
    expect(within(table).getByText("2.000,00")).toBeTruthy();
    expect(calls.some((c) => c.path.includes("policy-allocation?year="))).toBe(true);
  });

  it("mali izin yoksa tutarlar tire gelir", async () => {
    signIn(["FLEET_VIEW"]);
    policies = [policy({ money: null, tlAmount: null })];
    renderPage(<VehiclePolicySection vehicleId="v1" branchId="b1" />);
    await screen.findByText("TR-100");
    expect(screen.queryByText(/12\.000/)).toBeNull();
    expect(screen.queryByRole("button", { name: "Poliçe ekle" })).toBeNull();
  });

  it("kayıt yokken boş durum ve ekleme düğmesi gösterir", async () => {
    policies = [];
    renderPage(<VehiclePolicySection vehicleId="v1" branchId="b1" />);
    expect(await screen.findByText("Bu araç için poliçe kaydı yok")).toBeTruthy();
    expect(screen.getAllByRole("button", { name: "Poliçe ekle" }).length).toBeGreaterThan(0);
  });

  it("feshi onaydan sonra gönderir; iptal edilmiş kayıtta eylem yok", async () => {
    renderPage(<VehiclePolicySection vehicleId="v1" branchId="b1" />);
    fireEvent.click(await screen.findByRole("button", { name: "TR-100 poliçesini feshet" }));
    const confirm = await screen.findByRole("dialog");
    fireEvent.click(within(confirm).getByRole("button", { name: "Feshet" }));
    await waitFor(() =>
      expect(
        calls.some((c) => c.method === "POST" && c.path === "/fleet/policies/p1/terminate"),
      ).toBe(true),
    );
    cleanup();
    policies = [policy({ status: "REVERSED", reversedOn: "2026-04-01" })];
    renderPage(<VehiclePolicySection vehicleId="v1" branchId="b1" />);
    await screen.findByText("TR-100");
    expect(screen.queryByRole("button", { name: /iptal et/ })).toBeNull();
  });

  it("iptali onaydan sonra gönderir", async () => {
    renderPage(<VehiclePolicySection vehicleId="v1" branchId="b1" />);
    fireEvent.click(await screen.findByRole("button", { name: "TR-100 poliçesini iptal et" }));
    const confirm = await screen.findByRole("dialog");
    fireEvent.click(within(confirm).getByRole("button", { name: "İptal et" }));
    await waitFor(() =>
      expect(
        calls.some((c) => c.method === "POST" && c.path === "/fleet/policies/p1/reverse"),
      ).toBe(true),
    );
  });

  it("ekleme: bitiş tarihi boşken göndermez; doluyken cariye yazan kaydı gönderir", async () => {
    policies = [];
    renderPage(<VehiclePolicySection vehicleId="v1" branchId="b1" />);
    fireEvent.click((await screen.findAllByRole("button", { name: "Poliçe ekle" }))[0]);
    const dialog = await screen.findByRole("dialog");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    expect(calls.some((c) => c.method === "POST")).toBe(false);
    fireEvent.change(document.getElementById("police-bitis")!, { target: { value: "28.02.2027" } });
    fireEvent.change(document.getElementById("police-tutar")!, { target: { value: "12000" } });
    await pick(dialog, /^Sigorta şirketi \(cari\)/, "Sigorta A.Ş.");
    fireEvent.click(within(dialog).getByRole("button", { name: "Kaydet" }));
    await waitFor(() => expect(calls.some((c) => c.method === "POST")).toBe(true));
    const post = calls.find((c) => c.method === "POST")!;
    expect(post.path).toBe("/fleet/vehicles/v1/policies");
    expect(post.body).toMatchObject({
      type: "TRAFFIC_INSURANCE",
      branchId: "b1",
      endDate: "2027-02-28",
      supplierAccountId: "sup1",
      fundAccountId: null,
      money: { amount: "12000", currency: "TRY" },
    });
  });
});
