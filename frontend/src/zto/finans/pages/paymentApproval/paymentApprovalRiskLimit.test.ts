import { describe, expect, it } from "vitest";
import {
  SOURCES,
  SOURCE_BADGE,
  rowActions,
  type ApprovalItem,
  type ApprovalStatus,
} from "./paymentApprovalLogic";
import { followUpActions } from "./paymentFlowLogic";

function riskItem(status: ApprovalStatus): ApprovalItem {
  return {
    sourceType: "RISK_LIMIT",
    sourceId: "r1",
    referenceNo: "RSK-1",
    status,
    companyId: "co1",
    companyName: "Şirket",
    branchId: "b1",
    branchName: "Merkez",
    requestedAt: "2026-12-01T09:00:00Z",
    amount: 400,
    currency: "TRY",
    requesterName: null,
    subjectName: "Müşteri AŞ",
    description: "Risk limiti aşımı",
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
    missing: null,
  };
}

const perms = { approve: true, sendPlan: true, sendAdvance: true };
const flow = { approve: true, pay: true };

describe("Onay kutusu RISK_LIMIT türü (K7)", () => {
  it("tür süzgeç değerleri ve rozetinde yer alır", () => {
    expect(SOURCES).toContain("RISK_LIMIT");
    expect(SOURCE_BADGE.RISK_LIMIT).toBe("badge-danger");
  });

  it("Onay Bekliyor satırında yalnız onay ve ret düğmesi vardır", () => {
    expect(rowActions(riskItem("AWAITING_APPROVAL"), perms)).toEqual({
      send: false,
      approve: true,
      reject: true,
    });
    expect(rowActions(riskItem("AWAITING_APPROVAL"), { ...perms, approve: false }).approve).toBe(
      false,
    );
  });

  it.each<ApprovalStatus>(["AWAITING_APPROVAL", "APPROVED", "INSTRUCTED", "COMPLETED", "REJECTED"])(
    "%s durumunda talimat, ödeme ve talimat detayı düğmeleri gizlidir",
    (status) => {
      expect(followUpActions(riskItem(status), flow)).toEqual({
        instruct: false,
        pay: false,
        detail: false,
      });
    },
  );
});
