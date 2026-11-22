package org.ece.blackrose.fleet.service;

import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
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

  public ExpenseReceiptGuard(ExpenseReceiptQuery query) {
    this.query = query;
  }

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
