import type { MissingItem } from "../../components/completeness/MissingStatusIcon";
import { Money } from "../finance/types";

export interface Customer {
  id: string;
  /** P5-B5: etkin kurallara göre eksikler. */
  missing?: MissingItem[];
  code: string;
  name: string;
  type: string;
  taxNumber: string | null;
  segment: string | null;
  tags: string[];
  /** P9-B4: işaretli fiyat çarpanı yüzdesi (eksi iskonto, artı zam); `FINANCIAL_VIEW` yoksa boş. */
  priceAdjustmentPercent?: number | null;
}

export interface Contact {
  id: string;
  accountId: string;
  fullName: string;
  title: string | null;
  email: string | null;
  phone: string | null;
  notifyDepartures: boolean;
  notifyDeliveries: boolean;
}

export interface Opportunity {
  id: string;
  accountId: string;
  title: string;
  stage: "LEAD" | "QUALIFIED" | "QUOTE" | "WON" | "LOST";
  money: Money;
  ownerEmail: string;
  expectedCloseDate: string | null;
  lostReason: string | null;
}

export interface Activity {
  id: string;
  accountId: string;
  opportunityId: string | null;
  type: string;
  subject: string;
  dueDate: string | null;
  completedAt: string | null;
  createdBy: string;
  createdAt: string;
}

export interface TaxRate {
  id: string;
  code: string;
  name: string;
  vatPercent: number;
  withholdingNumerator: number;
  withholdingDenominator: number;
}

export interface Tariff {
  id: string;
  code: string;
  name: string;
  currency: string;
  accountId: string | null;
  validFrom: string;
  validTo: string | null;
  active: boolean;
  fuelSurchargePercent: number | null;
  waitingHourlyFee: number | null;
  extraStopFee: number | null;
  adrPercent: number | null;
  insurancePercent: number | null;
  taxRateId: string | null;
}

export interface TariffLine {
  id: string;
  tariffId: string;
  kind: "ROUTE" | "DISTANCE";
  origin: string | null;
  destination: string | null;
  vehicleType: string | null;
  unit: string;
  /** P6-B6: `FINANCIAL_VIEW` yoksa boş. */
  unitPrice: number | null;
  minAmount: number | null;
}

export interface PriceComponent {
  code: string;
  basis: string | null;
  amount: number | null;
}

export interface PriceBreakdown {
  source: string;
  tariffId: string | null;
  tariffCode: string | null;
  contractId: string | null;
  tariffLineId: string | null;
  currency: string;
  components: PriceComponent[];
  /** P6-B6: tutarlar `FINANCIAL_VIEW` yoksa boş. */
  net: number | null;
  vatPercent: number | null;
  vat: number | null;
  withholding: number | null;
  total: number | null;
  /**
   * P9-B4: tarife fiyatı (geçiş ücreti hariç), müşteri çarpanı ve öneri fiyatı (tarife × çarpan).
   * Sözleşmede çarpan 1; elle fiyatta, eski kayıtta ve `FINANCIAL_VIEW` yoksa boş.
   */
  tariffPrice?: number | null;
  priceMultiplier?: number | null;
  suggestedPrice?: number | null;
}

export interface QuoteLine {
  id: string;
  origin: string;
  destination: string;
  vehicleType: string | null;
  weightTon: number | null;
  pallets: number | null;
  distanceKm: number | null;
  description: string | null;
  /** P6-B6: tutarlar ve kırılım `FINANCIAL_VIEW` yoksa boş. */
  net: number | null;
  vat: number | null;
  withholding: number | null;
  total: number | null;
  breakdown: PriceBreakdown | null;
}

export interface Quote {
  id: string;
  number: string;
  version: number;
  accountId: string;
  opportunityId: string | null;
  tariffId: string | null;
  taxRateId: string | null;
  currency: string;
  validUntil: string;
  status: "DRAFT" | "SENT" | "ACCEPTED" | "REJECTED" | "SUPERSEDED";
  /** P6-B6: tutarlar `FINANCIAL_VIEW` yoksa boş. */
  net: Money | null;
  vat: Money | null;
  withholding: Money | null;
  total: Money | null;
  notes: string | null;
  lines: QuoteLine[];
  /** Teklifi veren şirket (12.1a §5.5). */
  companyId: string;
}

export interface Contract {
  id: string;
  number: string;
  accountId: string;
  quoteId: string | null;
  tariffId: string | null;
  startDate: string;
  endDate: string;
  status: "ACTIVE" | "ENDED" | "CANCELLED";
  paymentTermDays: number | null;
  fuelSurchargePercent: number | null;
  waitingHourlyFee: number | null;
  specialTerms: string | null;
  /** Sözleşmenin şirketi (12.1a §5.5). */
  companyId: string;
}

export interface Dashboard {
  funnel: { stage: string; currency: string; count: number; total: string }[];
  winRatePercent: number;
  owners: { ownerEmail: string; open: number; won: number; lost: number }[];
  upcomingActivities: Activity[];
}

export interface StoredFile {
  id: string;
  fileName: string;
  sizeBytes: number;
  createdBy: string;
  createdAt: string;
}

/** DA-1 1.4: teklifin e-postayla gönderim kaydı (alıcı başına bir satır). */
export interface QuoteDelivery {
  id: string;
  recipient: string;
  subject: string;
  fileName: string;
  status: "SENT" | "FAILED";
  sentBy: string;
  sentAt: string;
}

/** DA-1 1.5: tekliften açılan sefer. */
export interface ConvertedShipment {
  id: string;
  number: string;
  quoteLineId: string;
}

/** DA-1 1.5: `POST /crm/quotes/{id}/shipments` yanıtı. */
export interface QuoteConversion {
  quoteId: string;
  shipments: ConvertedShipment[];
}
