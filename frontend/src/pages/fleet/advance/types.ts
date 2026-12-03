/**
 * Ofis avans/izin talebi tipleri (P4b-F3a). Ad kuralıyla şemaya bağlanır (`fleet/AdvanceRequest` →
 * `AdvanceRequestResponse` …); tutarlar şemada number olduğu için number.
 */

export const ADVANCE_STATUSES = [
  "SUBMITTED",
  "SENT_TO_FINANCE",
  "APPROVED",
  "PAID",
  "REJECTED",
  "CANCELLED",
] as const;
export type AdvanceRequestStatus = (typeof ADVANCE_STATUSES)[number];

export const LEAVE_STATUSES = ["SUBMITTED", "APPROVED", "REJECTED", "CANCELLED"] as const;
export type LeaveRequestStatus = (typeof LEAVE_STATUSES)[number];

export const LEAVE_TYPES = ["PAID", "UNPAID"] as const;
export type LeaveRequestType = (typeof LEAVE_TYPES)[number];

export type RequestChannel = "DRIVER_WEB" | "DRIVER_PWA" | "OFFICE" | "PHONE";

/** `GET /fleet/advance-requests` ve sürücüye göre liste satırı. */
export interface AdvanceRequest {
  id: string;
  requestNo: string;
  driverId: string;
  driverCode: string | null;
  driverName: string | null;
  companyId: string;
  branchId: string;
  branchName: string | null;
  kind: "TRIP" | "SALARY" | "EXPENSE";
  shipmentId: string | null;
  shipmentNumber: string | null;
  amount: number;
  currency: string;
  reason: string | null;
  status: AdvanceRequestStatus;
  rejectReason: string | null;
  channel: RequestChannel;
  requestedAt: string;
  requestedByName: string | null;
  forwardedAt: string | null;
  forwardedByName: string | null;
  decidedAt: string | null;
  decidedByName: string | null;
  paidAt: string | null;
  paidByName: string | null;
  paymentNote: string | null;
  settlementId: string | null;
}

/** `GET /fleet/advance-requests/{id}/events`. */
export interface AdvanceEvent {
  action:
    "SUBMITTED" | "FORWARDED" | "APPROVED" | "REJECTED" | "CANCELLED" | "PAID" | "PAYMENT_REVERSED";
  fromStatus: AdvanceRequestStatus | null;
  toStatus: AdvanceRequestStatus | null;
  note: string | null;
  userName: string | null;
  at: string;
}

/** `GET /fleet/advance-settings`: şirket başına onaysız doğrudan ödeme eşiği (boş = her zaman onay). */
export interface AdvanceSetting {
  companyId: string;
  companyName: string | null;
  autoLimit: number | null;
  currency: string;
}

/** `GET /fleet/leave-requests` ve sürücüye göre liste satırı. */
export interface LeaveRequest {
  id: string;
  driverId: string;
  driverCode: string | null;
  driverName: string | null;
  companyId: string;
  branchId: string;
  branchName: string | null;
  leaveType: LeaveRequestType;
  startDate: string;
  endDate: string;
  days: number;
  reason: string | null;
  status: LeaveRequestStatus;
  rejectReason: string | null;
  channel: RequestChannel;
  requestedAt: string;
  requestedByName: string | null;
  decidedAt: string | null;
  decidedByName: string | null;
}
