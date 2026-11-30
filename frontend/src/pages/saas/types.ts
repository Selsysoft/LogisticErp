export type TenantStatus = "PROVISIONING" | "ACTIVE" | "SUSPENDED" | "CLOSED" | "FAILED";
export type SubscriptionStatus = "TRIAL" | "ACTIVE" | "PAST_DUE" | "SUSPENDED" | "CANCELLED";
export type SuspendReason = "TRIAL_ENDED" | "PAYMENT" | "MANUAL";
export type LimitedResource =
  "USERS" | "VEHICLES" | "SHIPMENTS_MONTH" | "COMPANIES" | "BRANCHES" | "DRIVER_SEATS";

export interface LimitUsage {
  resource: LimitedResource;
  used: number;
  limit: number | null;
  warning: boolean;
  reached: boolean;
  /** DA 3.15: planın değeri ve kiracıya özel değer; `limit` etkin sınırdır (kiracı değeri planı ezer). */
  planLimit: number | null;
  tenantLimit: number | null;
}

/** Kiracıya özel sınırlar (DA 3.15); null = planın değeri geçerli. */
export interface TenantLimits {
  tenantId: string;
  maxUsers: number | null;
  maxVehicles: number | null;
  maxShipmentsMonth: number | null;
  maxCompanies: number | null;
  maxBranches: number | null;
  /** P12-B2: sürücü uygulaması hesabı sınırı (araç sınırından bağımsız). */
  maxDriverSeats: number | null;
}

export interface TenantOverview {
  id: string;
  code: string;
  name: string;
  status: TenantStatus;
  planId: string | null;
  planName: string | null;
  subscriptionStatus: SubscriptionStatus | null;
  suspendReason: SuspendReason | null;
  trialEndsOn: string | null;
  nextBillingOn: string | null;
  limits: LimitUsage[];
  online: { active: number; idle: number; disconnected: number };
  openInvoices: number;
}

export interface Plan {
  id: string;
  code: string;
  name: string;
  monthlyPrice: number;
  currency: string;
  maxUsers: number | null;
  maxVehicles: number | null;
  maxShipmentsMonth: number | null;
  /** 12.1a (D20): en çok aktif şirket / iş yeri; null = sınırsız. */
  maxCompanies: number | null;
  maxBranches: number | null;
  maxDriverSeats: number | null;
  active: boolean;
}

/** Kiracı kartında elle girilen son ödeme (P12-B2); ödeme sağlayıcısı değildir. */
export interface TenantPayment {
  id: string;
  tenantId: string;
  paidOn: string;
  amount: number;
  currency: string;
  note: string | null;
  recordedBy: string;
}

export interface SaasInvoice {
  id: string;
  tenantCode: string | null;
  number: string;
  planName: string;
  periodStart: string;
  periodEnd: string;
  amount: number;
  currency: string;
  status: "ISSUED" | "PAID" | "VOID";
  issuedOn: string;
  dueOn: string;
  paidOn: string | null;
  paymentRef: string | null;
  failedAttempts: number;
  reminderCount: number;
}

export interface Health {
  status: "OK" | "DEGRADED" | "CRITICAL";
  issues: string[];
  databaseUp: boolean;
  databaseMillis: number;
  connectionsActive: number;
  connectionsIdle: number;
  connectionsWaiting: number;
  requests: number;
  serverErrors: number;
  slowestEndpoints: { endpoint: string; count: number; meanMillis: number; maxMillis: number }[];
  tenantsByStatus: Partial<Record<TenantStatus, number>>;
  onlineActive: number;
  onlineIdle: number;
  overdueInvoices: number;
  dependencies: Dependency[];
}

export interface Dependency {
  key: string;
  name: string;
  state: "UP" | "DOWN" | "WARNING" | "NOT_CONFIGURED";
  detail: string;
  millis: number;
  essential: boolean;
}

/** BulkMail webhook'undan gelen teslim sorunu. */
export interface MailEventRow {
  type: "BOUNCED" | "COMPLAINED" | "FAILED";
  recipient: string;
  tenantCode: string | null;
  kind: string | null;
  subject: string | null;
  detail: string | null;
  occurredAt: string;
}

export interface AuditRow {
  id: string;
  eventType: string;
  actorEmail: string | null;
  target: string | null;
  details: string | null;
  ipAddress: string | null;
  createdAt: string;
}

export interface MySubscription {
  planName: string;
  monthlyPrice: number;
  currency: string;
  status: SubscriptionStatus;
  trialEndsOn: string | null;
  nextBillingOn: string | null;
  limits: LimitUsage[];
  invoices: SaasInvoice[];
}
