package org.ece.blackrose.costshare.domain;

/** Masraf paylaştırma (P4b-B4) sözlüğü. */
public final class CostShareTypes {

  private CostShareTypes() {}

  /** Paylaştırılan masrafın kaynağı ({@code cost_share.source_type}). */
  public enum SourceType {
    VEHICLE_EXPENSE,
    TRIP_COST,
    EXPENSE,
    DRIVER_EXPENSE
  }

  /** Payın sahibi. */
  public enum Party {
    CUSTOMER,
    SUBCONTRACTOR,
    DRIVER,
    OURS
  }

  /** Pay tutar mı yüzde mi girildi (yüzde sunucuda tutara çevrilir). */
  public enum Basis {
    AMOUNT,
    PERCENT
  }

  /**
   * Taşeron payının mahsup kipi (4b kararı 2): DEDUCT = taşeron giderinin ödeme planından düşülür,
   * SEPARATE = ekstrede ayrı açık kalem. İki kipte de yansıtma faturası kesilir.
   */
  public enum CarrierMode {
    DEDUCT,
    SEPARATE
  }

  /**
   * OPEN: faturalanacak (müşteri payı); POSTED: cariye yazıldı ya da etkisiz (sürücü, bize ait);
   * INVOICED: navlun ya da yansıtma faturasında; REVERSED: değişiklikle kapandı.
   */
  public enum Status {
    OPEN,
    POSTED,
    INVOICED,
    REVERSED
  }

  /** Müşteri payının faturalanma yolu. */
  public enum InvoiceMode {
    FREIGHT_INVOICE,
    REFLECTION_INVOICE
  }
}
