package org.ece.blackrose.finance.web;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Müşteri Alacakları (P9-Z1; ZTO AccountCredits/Index) yanıtları. */
public final class CustomerReceivableDtos {

  private CustomerReceivableDtos() {}

  /**
   * Müşteri carisi × para birimi: canlı alacak kaydı sayısı, alacak ve tahsilat toplamı, net alacak
   * (alacak − tahsilat), ilk ve son alacak tarihi.
   */
  @Schema(name = "CustomerReceivableRowResponse")
  public record CustomerReceivableRowResponse(
      UUID accountId,
      String accountCode,
      String accountName,
      String currency,
      long recordCount,
      BigDecimal receivableTotal,
      BigDecimal collectionTotal,
      BigDecimal netAmount,
      LocalDate firstDate,
      LocalDate lastDate) {}
}
