package org.ece.blackrose.personnel.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.finance.domain.FinanceTypes.Direction;
import org.ece.blackrose.finance.service.LedgerDescriptions;
import org.ece.blackrose.finance.service.LedgerService;
import org.ece.blackrose.finance.service.LedgerService.Posting;
import org.ece.blackrose.finance.service.SettlementReversedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Çapraz kurlu personel ödemesinin cari çevrim çifti (P8 düzeltme, maaş ve harcırah). Settlement
 * cariyi kasa/banka parasında borçlandırır; hak ediş başka paradaysa cari iki para biriminde açık
 * kalırdı (hak ediş parasında alacak, kasa parasında borç). Çift, hak ediş parasında BORÇ ({@link
 * #SOURCE_OUT}) ve kasa parasında ALACAK ({@link #SOURCE_IN}) yazar; ikisinin kaynağı settlement
 * kimliğidir, böylece her ödeme denemesi kendi çiftini taşır. Settlement ters çevrilince çift aynı
 * tarihle ters çevrilir. Yazım yalnız {@link LedgerService} ile.
 */
@Component
public class PaymentFxPair {

  /** Hak ediş parasında kapanış (BORÇ). */
  public static final String SOURCE_OUT = "PAYMENT_FX_OUT";

  /** Kasa/banka parasında karşılık (ALACAK); settlement borcunu dengeler. */
  public static final String SOURCE_IN = "PAYMENT_FX_IN";

  private final LedgerService ledger;

  public PaymentFxPair(LedgerService ledger) {
    this.ledger = ledger;
  }

  /**
   * Para birimleri aynıysa bir şey yazmaz. {@code obligationRate}/{@code paidRate}: satırların TL
   * kuru (boşsa günlük kur); ödenen bacağın kuru settlement'ınkiyle aynı verilir ki TL karşılıkları
   * birbirini kapatsın.
   */
  @SuppressWarnings("java:S107")
  public void post(
      UUID accountId,
      UUID branchId,
      Money obligation,
      BigDecimal obligationRate,
      Money paid,
      BigDecimal paidRate,
      LocalDate date,
      String description,
      UUID settlementId) {
    if (obligation.currency().equals(paid.currency())) {
      return;
    }
    String text = LedgerDescriptions.fit("Kur çevrimi · " + description);
    ledger.post(
        new Posting(
            accountId,
            branchId,
            Direction.DEBIT,
            obligation,
            date,
            text,
            SOURCE_OUT,
            settlementId,
            obligationRate));
    ledger.post(
        new Posting(
            accountId,
            branchId,
            Direction.CREDIT,
            paid,
            date,
            text,
            SOURCE_IN,
            settlementId,
            paidRate));
  }

  /** Ödemenin settlement'ı ters çevrildi: varsa çevrim çifti de ters çevrilir. */
  @EventListener
  public void onSettlementReversed(SettlementReversedEvent event) {
    String text = LedgerDescriptions.fit("Kur çevrimi iptali");
    ledger.reverseSource(SOURCE_OUT, event.settlementId(), event.date(), text);
    ledger.reverseSource(SOURCE_IN, event.settlementId(), event.date(), text);
  }
}
