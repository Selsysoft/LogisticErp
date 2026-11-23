package org.ece.blackrose.fleet.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.fuel.FuelRepositories.FuelLineRepository;
import org.ece.blackrose.fleet.repository.ExpenseReceiptQuery;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Aynı fişin PWA, araç masrafı ve ofis sürücü masrafı yollarından iki kez girilmesini önler
 * (P4b-B3): (şirket, fiş no, tarih, tedarikçi/istasyon) eşleşirse 409 {@code DUPLICATE_RECEIPT};
 * kullanıcı {@code allowDuplicate=true} ile bilerek aşar. Fiş no boşsa denetim yoktur.
 */
@Component
public class ExpenseReceiptGuard {

  private final ExpenseReceiptQuery query;
  private final FuelLineRepository fuelLines;

  public ExpenseReceiptGuard(ExpenseReceiptQuery query, FuelLineRepository fuelLines) {
    this.query = query;
    this.fuelLines = fuelLines;
  }

  /**
   * Yakıt ekstresi satırı daha önce girildi mi (P7-B1): aynı istasyonda aynı araç + tarih + litre +
   * tutar, ya da aynı istasyon fiş no (her tarihte); fiş no verilmişse aynı gün aynı şirkette
   * istasyon carisine (ya da carisiz) girilmiş araç/sürücü masrafı fişi de sayılır.
   */
  public boolean fuelLineExists(FuelLineKey key) {
    if (key.receiptNo() != null && !key.receiptNo().isBlank()) {
      String receipt = key.receiptNo().trim();
      if (fuelLines.receiptUsed(key.stationId(), receipt)
          || query.exists(
              key.companyId(),
              receipt.toLowerCase(Locale.ROOT),
              key.date(),
              key.accountId() == null ? "" : key.accountId().toString())) {
        return true;
      }
    }
    return fuelLines.lineExists(
        key.stationId(), key.vehicleId(), key.date(), key.liters(), key.amount());
  }

  /**
   * Ekstre satırıyla aynı araç ve günde istasyona (ya da istasyon carisine) tekil girilmiş yakıt
   * gideri var mı; tutar/litre farklı olabilir, karar kullanıcınındır (uyarı).
   */
  public boolean possibleSingleFuelDuplicate(FuelLineKey key) {
    return fuelLines.singleFuelSameDay(
        key.stationId(), key.accountId(), key.vehicleId(), key.date());
  }

  /** Ekstre satırının mükerrer anahtarı. */
  @Schema(name = "ExpenseReceiptGuardFuelLineKey")
  public record FuelLineKey(
      UUID companyId,
      UUID stationId,
      UUID accountId,
      UUID vehicleId,
      LocalDate date,
      BigDecimal liters,
      BigDecimal amount,
      String receiptNo) {}

  /** Karşı taraf: tedarikçi carisi, yoksa istasyon adı; ikisi de yoksa {@code null}. */
  public static String party(UUID supplierAccountId, String station) {
    if (supplierAccountId != null) {
      return supplierAccountId.toString();
    }
    return station == null || station.isBlank() ? null : station.trim().toLowerCase(Locale.ROOT);
  }

  /**
   * Sürücü uygulamasından gelen fiş: uygulamada mükerrer onayı olmadığından ileti sürücüyü ofise
   * yönlendirir (işlem kuyruktan kaldırılabilir; aynı fiş iki kez ödenmez).
   */
  public void requireUniqueFromDriver(UUID companyId, String receiptNo, LocalDate date) {
    if (receiptNo == null || receiptNo.isBlank()) {
      return;
    }
    if (query.exists(companyId, receiptNo.trim().toLowerCase(Locale.ROOT), date, "")) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "DUPLICATE_RECEIPT",
          "Bu fiş ("
              + receiptNo.trim()
              + ") aynı tarihte ofisten zaten girilmiş; iki kez ödenmemesi için gönderilmedi."
              + " Farklı bir fişse ofisle görüşün.");
    }
  }

  public void requireUnique(
      UUID companyId, String receiptNo, LocalDate date, String party, Boolean allowDuplicate) {
    if (receiptNo == null || receiptNo.isBlank() || Boolean.TRUE.equals(allowDuplicate)) {
      return;
    }
    String receipt = receiptNo.trim().toLowerCase(Locale.ROOT);
    if (query.exists(companyId, receipt, date, party == null ? "" : party)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "DUPLICATE_RECEIPT",
          "Bu fiş ("
              + receiptNo.trim()
              + ") aynı tarihte zaten girilmiş. Yine de kaydetmek için"
              + " mükerrer onayını işaretleyin.");
    }
  }
}
