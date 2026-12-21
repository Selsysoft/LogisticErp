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
export type AdvanceKind = "TRIP" | "SALARY" | "EXPENSE";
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
  destinationStop?: DriverTripDestination | null;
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
  /** Kendi sefer ücreti tahakkukları (sofor.md SFR-014); eski sunucuda yok. */
  myFees?: { amount: string; currency: string }[];
  myExpenses?: {
    kind: string;
    amount: string;
    currency: string;
    status: "PENDING" | "APPROVED" | "REJECTED";
    expenseDate: string;
  }[];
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
  /** Finans carisiyle aynı "TL karşılığı" (işlem günü kurlarıyla). */
  tlAmount?: number | null;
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

/** Şema `DriverTripDestination`: liste kartında teslim adresi. */
export interface DriverTripDestination {
  name: string | null;
  address: string | null;
  city: string | null;
  district: string | null;
  latitude: number | null;
  longitude: number | null;
}

/** Şema `DriverEarningsLine`: para birimi başına dönem kazanç satırı. */
export interface DriverEarningsLine {
  currency: string;
  officialSalary: number;
  cashSalary: number;
  perDiem: number;
  bonus: number;
  other: number;
  deductions: number;
  advancesPaid: number;
  openAdvance: number;
  openDebt: number;
  paid: number;
  remaining: number;
  /** `remaining`'in TL karşılığı (işlem günü kurlarıyla). */
  tlRemaining?: number | null;
  /** DA-20b P4: sefer ücreti, şirket adına masraf, şahsi kesinti, aylık hak ediş. */
  tripFee?: number | null;
  expenses?: number | null;
  charges?: number | null;
  earned?: number | null;
}

/** Şema `DriverEarningsResponse` (`GET /driver/earnings`, `GET /fleet/drivers/{id}/summary`). */
export interface DriverEarnings {
  driverId: string;
  driverName: string;
  from: string;
  to: string;
  lines: DriverEarningsLine[];
}

/** Şema `DriverOwnAsset` (`GET /driver/assets`). */
export interface DriverOwnAsset {
  id: string;
  assetName: string;
  assetCategory: string | null;
  serialNo: string | null;
  quantity: number;
  assignedOn: string;
  closedOn: string | null;
  status: "ACTIVE" | "RETURNED" | "LOST" | "SCRAPPED";
  notes: string | null;
  /** "Teslim aldım" onayı (SFR-F07-001); yoksa null. */
  receivedAt: string | null;
}

export type AssetRequestKind = "RETURN" | "DAMAGE" | "LOSS";
export type AssetRequestStatus = "PENDING" | "QUOTED" | "APPROVED" | "REJECTED";

/** Şema `AssetRequestResponse` (`GET /driver/asset-requests`, `/fleet/asset-requests`). */
export interface AssetRequestResponse {
  id: string;
  assignmentId: string;
  assetName: string | null;
  driverId: string;
  driverName: string | null;
  kind: AssetRequestKind;
  note: string | null;
  fileId: string | null;
  status: AssetRequestStatus;
  /** Ofiste FINANCIAL_VIEW yoksa null; şoför kendi kesintisini görür. */
  deduction: { amount: string; currency: string } | null;
  chargeDriver: boolean;
  outcome: DriverOwnAsset["status"] | null;
  decisionNote: string | null;
  createdAt: string;
  quotedAt: string | null;
  decidedAt: string | null;
}

export type AdvanceAction =
  "SUBMITTED" | "FORWARDED" | "APPROVED" | "REJECTED" | "CANCELLED" | "PAID" | "PAYMENT_REVERSED";

/** Şema `MyAdvanceEventResponse`: işlemi yapanın adı yok. */
export interface MyAdvanceEvent {
  action: AdvanceAction;
  toStatus: AdvanceStatus | null;
  note: string | null;
  at: string;
}

export type DocumentSource = "COMPLIANCE" | "PERSONNEL";
export type DocumentExpiryState = "VALID" | "EXPIRING" | "EXPIRED" | "NO_EXPIRY" | "MISSING";
export type DocumentSubmissionStatus = "SUBMITTED" | "APPROVED" | "REJECTED";

/** Şema `DocumentSubmissionResponse` (şoför başvurusu; Şoför Masası kuyruğu). */
export interface DocumentSubmissionResponse {
  id: string;
  driverId: string;
  driverName: string | null;
  source: DocumentSource;
  /** Uygunluk belgesinde tür kodu (LICENSE…), personel evrakında tür kodu. */
  code: string | null;
  /** Personel evrakında tür adı; uygunluk belgesinde null. */
  name: string | null;
  /** Bitiş tarihi zorunlu mu (süresiz belgelerde false). */
  hasExpiry?: boolean;
  number: string | null;
  issuedOn: string | null;
  expiresOn: string | null;
  note: string | null;
  status: DocumentSubmissionStatus;
  decisionNote: string | null;
  createdAt: string;
  decidedAt: string | null;
  fileIds: string[];
}

/** Şema `MyDocumentRow` (`GET /driver/documents`): tür başına geçerli belge ve son başvuru. */
export interface MyDocumentRow {
  source: DocumentSource;
  code: string;
  name: string | null;
  personnelTypeId: string | null;
  hasExpiry: boolean;
  required: boolean;
  warningDays: number;
  documentId: string | null;
  number: string | null;
  issuedOn: string | null;
  expiresOn: string | null;
  state: DocumentExpiryState;
  latest: DocumentSubmissionResponse | null;
}

/** Ayrılış mutabakatı durumu (sofor.md SFR-F11). */
export type ReconciliationState = "REQUESTED" | "AGREED" | "DISPUTED";

/** Şema `DriverReconciliationLine`: cari ekstre satırı, bakiye yürüyen ve para birimi başına. */
export interface DriverReconciliationLine {
  date: string;
  description: string | null;
  direction: string;
  amount: number;
  currency: string;
  balance: number;
}

/** Şema `MyReconciliation`: hiç istenmediyse `state` boş. */
export interface MyReconciliation {
  state: ReconciliationState | null;
  requestId: string | null;
  requestedAt: string | null;
  answeredAt: string | null;
  balances: DriverBalanceLine[];
  lines: DriverReconciliationLine[];
  truncated: boolean;
}

/** Şema `DriverReconciliationEvent`. */
export interface DriverReconciliationEvent {
  kind: ReconciliationState;
  note: string | null;
  userName: string | null;
  at: string;
}

/** Şema `DriverReconciliation` (ofis görünümü). */
export interface DriverReconciliation {
  driverId: string;
  driverName: string;
  state: ReconciliationState | null;
  at: string | null;
  note: string | null;
  balances: DriverBalanceLine[];
  events: DriverReconciliationEvent[];
}
