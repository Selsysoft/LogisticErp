import { describe, expect, it } from "vitest";
import type { BranchTree } from "../../../branch/branchTree";
import {
  SOURCE_BADGE,
  STATUS_BADGE,
  STATUS_CARDS,
  branchIdsFor,
  checkState,
  dayLabel,
  defaultFilters,
  excelRow,
  facetPath,
  groupOptions,
  groupRows,
  listPath,
  parseTab,
  rowActions,
  rowKey,
  sendPath,
  statusCounts,
  tabActions,
  toggleKeys,
  workPlaceOptions,
} from "./paymentApprovalLogic";
import { makeApproval } from "./paymentApprovalTestUtils";

const TREE: BranchTree = [
  {
    companyId: "c1",
    companyName: "Acme",
    companyActive: true,
    groups: [
      {
        groupId: "g1",
        groupName: "İzmir",
        groupActive: true,
        branches: [
          { id: "b1", code: "IY-1", name: "Merkez", active: true },
          { id: "b2", code: "IY-2", name: "Depo", active: true },
        ],
      },
      {
        groupId: null,
        groupName: "Diğer",
        groupActive: true,
        branches: [{ id: "b9", code: "IY-9", name: "Tekil", active: true }],
      },
    ],
  },
];

describe("durum sekmeleri (ZTO statusFilter)", () => {
  it("altı kart ZTO sırasıyla; ZTO varsayılanı 'pending' = Onay Bekliyor", () => {
    expect(STATUS_CARDS.map((c) => [c.tab, c.status, c.className, c.icon])).toEqual([
      ["awaiting", "PENDING", "card-awaiting", "fa-clock"],
      ["pending", "AWAITING_APPROVAL", "card-pending", "fa-hourglass-half"],
      ["approved", "APPROVED", "card-approved", "fa-check-circle"],
      ["rejected", "REJECTED", "card-rejected", "fa-times-circle"],
      ["ordered", "INSTRUCTED", "card-ordered", "fa-file-invoice-dollar"],
      ["completed", "COMPLETED", "card-completed", "fa-check-double"],
    ]);
    expect(parseTab(null)).toBe("pending");
    expect(parseTab("all")).toBe("all");
    expect(parseTab("ordered")).toBe("ordered");
    expect(parseTab("bilinmeyen")).toBe("pending");
  });

  it("rozet sınıfları ZTO eşlemesi; kayıt tipinde yalnız avans, masraf, ödeme talebi (karar 8)", () => {
    expect(STATUS_BADGE).toEqual({
      PENDING: "badge-secondary",
      AWAITING_APPROVAL: "badge-warning",
      APPROVED: "badge-success",
      REJECTED: "badge-danger",
      INSTRUCTED: "badge-primary",
      COMPLETED: "badge-secondary",
    });
    expect(Object.keys(SOURCE_BADGE)).toEqual([
      "ADVANCE_REQUEST",
      "DRIVER_EXPENSE",
      "PAYMENT_REQUEST",
      "RISK_LIMIT",
    ]);
  });
});

describe("süzgeç", () => {
  it("varsayılan tarih aralığı ZTO gibi bugün −3 ay … +9 ay", () => {
    expect(defaultFilters("2026-11-23")).toEqual({
      from: "2026-08-23",
      to: "2027-08-23",
      groupId: "",
      branchId: "",
      sourceType: "",
      search: "",
    });
  });

  it("şube (grup) → iş yeri basamağı; iş yeri seçimi grubu ezer", () => {
    const base = defaultFilters("2026-11-23");
    expect(groupOptions(TREE)).toEqual([
      { value: "g1", label: "İzmir" },
      { value: "none:c1", label: "Diğer" },
    ]);
    expect(workPlaceOptions(TREE, "").map((o) => o.value)).toEqual(["b1", "b2", "b9"]);
    expect(workPlaceOptions(TREE, "g1").map((o) => o.value)).toEqual(["b1", "b2"]);
    expect(workPlaceOptions(TREE, "none:c1").map((o) => o.value)).toEqual(["b9"]);
    expect(workPlaceOptions(undefined, "g1")).toEqual([]);
    expect(branchIdsFor(TREE, base)).toEqual([]);
    expect(branchIdsFor(TREE, { ...base, groupId: "g1" })).toEqual(["b1", "b2"]);
    expect(branchIdsFor(TREE, { ...base, groupId: "g1", branchId: "b2" })).toEqual(["b2"]);
    expect(branchIdsFor(undefined, { ...base, groupId: "g1" })).toEqual([]);
  });

  it("liste ve sayaç sorguları; 'all' durum süzmez; sayaç kendi durumunu taşımaz", () => {
    const filters = {
      ...defaultFilters("2026-11-23"),
      sourceType: "DRIVER_EXPENSE" as const,
      search: " OT ",
    };
    expect(listPath(filters, ["b1", "b2"], "pending", 1)).toBe(
      "/finance/approvals?status=AWAITING_APPROVAL&sourceType=DRIVER_EXPENSE&branchId=b1" +
        "&branchId=b2&from=2026-08-23&to=2027-08-23&search=OT&page=1&size=200&sort=requestedAt%2Casc",
    );
    expect(listPath({ ...filters, from: "", to: "", search: "" }, [], "all", 0)).toBe(
      "/finance/approvals?sourceType=DRIVER_EXPENSE&page=0&size=200&sort=requestedAt%2Casc",
    );
    expect(facetPath(filters, [])).toBe(
      "/finance/approvals/facets?facet=status&sourceType=DRIVER_EXPENSE&from=2026-08-23" +
        "&to=2027-08-23&search=OT",
    );
    expect(
      statusCounts([
        {
          field: "status",
          truncated: false,
          values: [
            { value: "PENDING", label: "PENDING", count: 2 },
            { value: "COMPLETED", label: "COMPLETED", count: 7 },
          ],
        },
      ]),
    ).toEqual({
      PENDING: 2,
      AWAITING_APPROVAL: 0,
      APPROVED: 0,
      REJECTED: 0,
      INSTRUCTED: 0,
      COMPLETED: 7,
    });
    expect(statusCounts(undefined).PENDING).toBe(0);
  });
});

describe("hiyerarşi: iş yeri → tarih → talep", () => {
  it("iş yeri ve gün gruplar, para birimi başına toplam", () => {
    const rows = [
      makeApproval({ sourceId: "p1", requestedAt: "2026-11-14T09:00:00Z", amount: 100 }),
      makeApproval({
        sourceId: "p2",
        requestedAt: "2026-11-14T11:00:00Z",
        amount: "50.5",
        currency: "EUR",
      }),
      makeApproval({
        sourceType: "ADVANCE_REQUEST",
        sourceId: "a1",
        requestedAt: "2026-11-15T09:00:00Z",
        amount: 20,
      }),
      makeApproval({
        sourceId: "p3",
        branchId: "b2",
        branchName: "Depo",
        requestedAt: "2026-11-14T09:00:00Z",
      }),
      makeApproval({ sourceId: "p4", branchId: null, branchName: null, companyName: null }),
    ];
    const groups = groupRows(rows);
    expect(groups.map((g) => [g.key, g.branchName, g.companyName])).toEqual([
      ["b1", "Merkez", "Acme"],
      ["b2", "Depo", "Acme"],
      ["-", "", ""],
    ]);
    expect(groups[0].dates.map((d) => [d.date, d.rows.map(rowKey)])).toEqual([
      ["2026-11-14", ["PAYMENT_REQUEST:p1", "PAYMENT_REQUEST:p2"]],
      ["2026-11-15", ["ADVANCE_REQUEST:a1"]],
    ]);
    expect(groups[0].totals).toEqual([
      { currency: "TRY", amount: 120 },
      { currency: "EUR", amount: 50.5 },
    ]);
    expect(groups[0].keys).toEqual([
      "PAYMENT_REQUEST:p1",
      "PAYMENT_REQUEST:p2",
      "ADVANCE_REQUEST:a1",
    ]);
    expect(dayLabel("2026-11-14")).toBe("14 Kas 2026");
  });

  it("seçim kutusu durumu ve toplu açma/kapama (ZTO indeterminate)", () => {
    const none = new Set<string>();
    expect(checkState([], none)).toBe("none");
    expect(checkState(["a", "b"], none)).toBe("none");
    const some = toggleKeys(none, ["a"], true);
    expect(none.size).toBe(0);
    expect(checkState(["a", "b"], some)).toBe("some");
    const all = toggleKeys(some, ["a", "b"], true);
    expect(checkState(["a", "b"], all)).toBe("all");
    expect([...toggleKeys(all, ["a"], false)]).toEqual(["b"]);
  });
});

describe("işlemler ve izinler", () => {
  const all = { approve: true, sendPlan: true, sendAdvance: true };
  const viewer = { approve: false, sendPlan: false, sendAdvance: false };

  it("Beklemede: Onaya Gönder kaynağın kendi ucu; masraf hiç beklemede değildir", () => {
    const plan = makeApproval({ status: "PENDING" });
    const advance = makeApproval({
      status: "PENDING",
      sourceType: "ADVANCE_REQUEST",
      sourceId: "a1",
    });
    const expense = makeApproval({ status: "PENDING", sourceType: "DRIVER_EXPENSE" });
    expect(sendPath(plan)).toBe("/finance/payment-plans/p1/submit");
    expect(sendPath(advance)).toBe("/fleet/advance-requests/a1/forward");
    expect(sendPath(expense)).toBeNull();
    expect(sendPath(makeApproval())).toBeNull();
    expect(rowActions(plan, all)).toEqual({ send: true, approve: false, reject: false });
    expect(rowActions(plan, { ...all, sendPlan: false }).send).toBe(false);
    expect(rowActions(advance, { ...all, sendAdvance: false }).send).toBe(false);
    expect(rowActions(advance, all).send).toBe(true);
  });

  it("Onay Bekliyor: Onayla/Reddet yalnız FINANCE_APPROVE ile; diğer durumlarda düğme yok", () => {
    expect(rowActions(makeApproval(), all)).toEqual({ send: false, approve: true, reject: true });
    expect(rowActions(makeApproval(), viewer)).toEqual({
      send: false,
      approve: false,
      reject: false,
    });
    for (const status of ["APPROVED", "REJECTED", "INSTRUCTED", "COMPLETED"] as const) {
      expect(rowActions(makeApproval({ status }), all)).toEqual({
        send: false,
        approve: false,
        reject: false,
      });
    }
  });

  it("sekme düğmeleri: awaiting → toplu gönder, pending → onayla/reddet (izinle)", () => {
    expect(tabActions("awaiting", all)).toEqual({ send: true, approve: false, reject: false });
    expect(tabActions("awaiting", viewer).send).toBe(false);
    expect(tabActions("pending", all)).toEqual({ send: false, approve: true, reject: true });
    expect(tabActions("pending", viewer)).toEqual({ send: false, approve: false, reject: false });
    expect(tabActions("all", all)).toEqual({ send: false, approve: false, reject: false });
  });
});

describe("Excel satırı", () => {
  it("ZTO dışa aktarım sütunları + kayıt tipi ve durum metni", () => {
    const row = excelRow(
      makeApproval({ instructionHolder: "Kuzey A.Ş.", instructionIbanMasked: "TR** 1234" }),
      { status: (s) => `S:${s}`, source: (s) => `K:${s}` },
    );
    expect(row).toEqual([
      "14.11.2026",
      "OT-1",
      "Kuzey Lojistik",
      "Ayşe",
      "Kuzey A.Ş.",
      "TR** 1234",
      1500,
      "TRY",
      "Kasım ödemesi",
      "Merkez",
      "K:PAYMENT_REQUEST",
      "S:AWAITING_APPROVAL",
    ]);
    expect(
      excelRow(
        makeApproval({ description: null, referenceNo: null, subjectName: null, amount: null }),
        { status: String, source: String },
      ).slice(1, 9),
    ).toEqual(["", "", "Ayşe", "", "", null, "TRY", ""]);
  });
});
