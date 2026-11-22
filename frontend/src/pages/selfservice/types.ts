/**
 * Sürücü "Hesabım" (P4b-F3b) yanıt tipleri. Hepsi `DriverSelfDtos`, `DriverAdvanceDtos` ve
 * `DriverLeaveDtos` kayıtlarıyla ad kuralıyla eşleşir (api/contract.test.ts). Fiyat, cari, fon ve
 * düz kişisel veri bu yanıtlarda bilerek yoktur.
 */

export type DriverStatus = "ACTIVE" | "ON_LEAVE" | "LEFT";
export type SelfTripStatus =
  | "QUOTED"
  | "PLANNED"
  | "LOADED"
  | "IN_TRANSIT"
  | "DELIVERED"
  | "INVOICED"
  | "CLOSED"
  | "CANCELLED";
export type TripScope = "UPCOMING" | "PAST";
export type AdvanceKind = "TRIP" | "SALARY";
export type AdvanceStatus =
  "SUBMITTED" | "SENT_TO_FINANCE" | "APPROVED" | "PAID" | "REJECTED" | "CANCELLED";
export type RequestChannel = "DRIVER_WEB" | "DRIVER_PWA" | "OFFICE" | "PHONE";
export type LeaveType = "PAID" | "UNPAID";
export type LeaveStatus = "SUBMITTED" | "APPROVED" | "REJECTED" | "CANCELLED";

/** Şema `DriverSelfDocument`: uygunluk belgesinde `code` belge türü, `name` boş. */
export interface DriverSelfDocument {
  code: string;
  name: string | null;
  expiresOn: string | null;
}

/** Şema `DriverSelfResponse` (`GET /driver/me`). */
export interface DriverSelf {
  id: string;
  code: string;
  fullName: string;
  phone: string | null;
  licenseClass: string | null;
  status: DriverStatus;
  branchId: string | null;
  branchName: string | null;
  companyId: string | null;
  companyName: string | null;
  nationalIdMasked: string | null;
  hasAddress: boolean;
  currentVehiclePlate: string | null;
  documents: DriverSelfDocument[];
}

/** Şema `DriverTripListItem` (`GET /driver/trips/list`). */
export interface DriverTripListItem {
  id: string;
  number: string;
  status: SelfTripStatus;
  /** false: teklif aşamasında, kesinleşmedi. */
  confirmed: boolean;
  origin: string;
  destination: string;
  plannedPickup: string | null;
  plannedDelivery: string | null;
  vehiclePlate: string | null;
}

/** Şema `TripLeg`. */
export interface TripLeg {
  sequenceNo: number;
  origin: string;
  destination: string;
  plannedStart: string | null;
  plannedEnd: string | null;
  plate: string | null;
}

/** Şema `TripCargo`. */
export interface TripCargo {
  description: string;
  weightKg: number | null;
}

/** Şema `DriverTripStop`: irtibat yalnız gelecek seferde dolu. */
export interface DriverTripStop {
  sequenceNo: number;
  kind: "PICKUP" | "DELIVERY";
  status: "PENDING" | "ARRIVED" | "COMPLETED" | "SKIPPED";
  name: string | null;
  address: string | null;
  city: string | null;
  district: string | null;
  latitude: number | null;
  longitude: number | null;
  plannedAt: string | null;
  contactName: string | null;
  contactPhone: string | null;
}

/** Şema `DriverTripDetailResponse` (`GET /driver/trips/{id}/detail`). */
export interface DriverTripDetail {
  id: string;
  number: string;
  status: SelfTripStatus;
  confirmed: boolean;
  origin: string;
  destination: string;
  plannedPickup: string | null;
  plannedDelivery: string | null;
  shipperName: string | null;
  consigneeName: string | null;
  legs: TripLeg[];
  cargo: TripCargo[];
  stops: DriverTripStop[];
}

/** Şema `MyAdvanceRequestResponse`. */
export interface MyAdvanceRequest {
  id: string;
  requestNo: string;
  kind: AdvanceKind;
  shipmentId: string | null;
  shipmentNumber: string | null;
  amount: number;
  currency: string;
  reason: string | null;
  status: AdvanceStatus;
  rejectReason: string | null;
  channel: RequestChannel;
  requestedAt: string;
  decidedAt: string | null;
  paidAt: string | null;
}

/** Şema `DriverBalanceLine`: artı = sürücünün borcu (açık avans). */
export interface DriverBalanceLine {
  currency: string;
  amount: number;
}

/** Şema `DriverAccountSummaryResponse` (`GET /driver/account-summary`). */
export interface DriverAccountSummary {
  balances: DriverBalanceLine[];
  openRequests: number;
  recentRequests: MyAdvanceRequest[];
}

/** Şema `MyLeaveRequestResponse`. */
export interface MyLeaveRequest {
  id: string;
  leaveType: LeaveType;
  startDate: string;
  endDate: string;
  days: number;
  reason: string | null;
  status: LeaveStatus;
  rejectReason: string | null;
  channel: RequestChannel;
  requestedAt: string;
  decidedAt: string | null;
}
