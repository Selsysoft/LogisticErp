/*
 * Ödeme / tahsilat modallarının ortak giriş noktası (12.2a_TASARIM §5.7–§5.10). Prop tipleri FE-0'da
 * DONMUŞTUR: FE-1 sayfaları (`settlements/**`) ve FE-3 (`FundTransactionsPage`) modalları yalnız bu
 * dosyadan içe aktarır. Gövde FE-2'nindir: bileşenler ayrı `.tsx` dosyalarına yazılıp buradan yeniden
 * dışa aktarılır; aşağıdaki `return null` saplamaları o zamana dek derlemeyi ve paralel çalışmayı
 * sağlar. Arayüz (interface) dışa aktarılmaz (ZTO sayfa kuralı; sözleşme testi taramaz).
 * FE-2 teslimi: saplamalar gerçek bileşenlerle değiştirildi (dosyanın sonundaki yeniden dışa aktarımlar).
 */

// Tipler `types.ts`'tedir (klasör içi dosyalar oradan içe aktarır; döngü olmasın diye).
export type {
  PaymentModalProps,
  CollectionModalProps,
  PostPaymentPlanningModalProps,
  FundSelectProps,
  CounterpartyBankSelectProps,
  RemainingDebtPanelProps,
  RemainingCreditPanelProps,
  IssuedCheckMode,
  ReceivedCheckStatus,
  CheckFieldsValue,
  CheckLeafGuardResult,
  FieldErrors,
  CheckFieldsProps,
  NoteFieldsValue,
  NoteFieldsProps,
  InvoiceAllocationTableProps,
} from "./types";

// ---------------------------------------------------------------------------------------------
// Bileşenler (FE-2): her biri kendi `.tsx` dosyasında; tüketiciler yalnız bu dosyadan içe aktarır.
// ---------------------------------------------------------------------------------------------

export { PaymentModal } from "./PaymentModal";
export { CollectionModal } from "./CollectionModal";
export { PostPaymentPlanningModal } from "./PostPaymentPlanningModal";
export { FundSelect } from "./FundSelect";
export { CounterpartyBankSelect } from "./CounterpartyBankSelect";
export { RemainingDebtPanel } from "./RemainingDebtPanel";
export { RemainingCreditPanel } from "./RemainingCreditPanel";
export { CheckFields } from "./CheckFields";
export { NoteFields } from "./NoteFields";
export { InvoiceAllocationTable } from "./InvoiceAllocationTable";
