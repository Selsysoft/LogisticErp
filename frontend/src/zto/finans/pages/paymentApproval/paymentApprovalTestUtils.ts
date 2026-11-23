import type { ApprovalItem } from "./paymentApprovalLogic";

/** Ödeme Onay panosu testlerinin sahte satırı (yalnız testler içe aktarır). */
export function makeApproval(overrides: Partial<ApprovalItem> = {}): ApprovalItem {
  return {
    sourceType: "PAYMENT_REQUEST",
    sourceId: "p1",
    referenceNo: "OT-1",
    status: "AWAITING_APPROVAL",
    companyId: "c1",
    companyName: "Acme",
    branchId: "b1",
    branchName: "Merkez",
    requestedAt: "2026-11-14T09:00:00Z",
    amount: 1500,
    currency: "TRY",
    requesterName: "Ayşe",
    subjectName: "Kuzey Lojistik",
    description: "Kasım ödemesi",
    firstApprovedByName: null,
    approvedByName: null,
    approvedAt: null,
    instructedAt: null,
    instructionSelf: false,
    instructionIbanMasked: null,
    instructionHolder: null,
    instructionNote: null,
    paidByName: null,
    paidAt: null,
    settlementId: null,
    evidenceId: null,
    hasReceipt: false,
    missing: [],
    ...overrides,
  };
}
