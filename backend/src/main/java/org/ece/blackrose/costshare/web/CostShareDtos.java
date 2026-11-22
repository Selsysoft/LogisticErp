package org.ece.blackrose.costshare.web;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.costshare.domain.CostShareTypes.Basis;
import org.ece.blackrose.costshare.domain.CostShareTypes.CarrierMode;
import org.ece.blackrose.costshare.domain.CostShareTypes.InvoiceMode;
import org.ece.blackrose.costshare.domain.CostShareTypes.Party;
import org.ece.blackrose.costshare.domain.CostShareTypes.SourceType;
import org.ece.blackrose.costshare.domain.CostShareTypes.Status;

/** Masraf paylaştırma uçlarının istek/yanıtları (P4b-B4). */
public final class CostShareDtos {

  private CostShareDtos() {}

  /**
   * Bir pay. {@code percent} ya da {@code amount}'tan biri; ikisi de boşsa kalan tutar (takımda en
   * çok bir satır). CUSTOMER'da {@code accountId} boşsa seferin müşterisi; DRIVER'da {@code
   * driverId} zorunlu (cari sürücünün carisidir); SUBCONTRACTOR'da {@code accountId} ve {@code
   * carrierMode} zorunlu, DEDUCT'ta {@code offsetCostId} (taşeron gideri) zorunlu.
   */
  public record ShareLine(
      @NotNull Party party,
      UUID accountId,
      UUID driverId,
      @Positive @DecimalMax("100") BigDecimal percent,
      @Positive BigDecimal amount,
      CarrierMode carrierMode,
      UUID offsetCostId) {}

  /**
   * Kaynağın tam pay takımı; boş liste = tamamı bize ait. {@code date} cari ve yansıtma faturası
   * tarihi (boşsa bugün).
   */
  public record SaveCostSharesRequest(
      @NotNull SourceType sourceType,
      @NotNull UUID sourceId,
      LocalDate date,
      @NotNull @Size(max = 20) List<@Valid @NotNull ShareLine> shares) {}

  /** Sefersiz müşteri payının yansıtma faturası; vade boşsa belge tarihi. */
  public record InvoiceShareRequest(
      @NotNull LocalDate date, LocalDate dueDate, @Size(max = 50) String documentNo) {}

  public record CancelShareInvoiceRequest(
      @NotNull LocalDate date, @Size(max = 200) String reason) {}

  public record CostShareResponse(
      UUID id,
      SourceType sourceType,
      UUID sourceId,
      Party party,
      UUID accountId,
      String accountName,
      Basis basis,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal percent,
      Money money,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal tlAmount,
      CarrierMode carrierMode,
      UUID offsetCostId,
      Status status,
      UUID accountDocumentId,
      LocalDate shareDate) {}

  /**
   * Kaynağın geçerli payları. {@code invoiceMode}: müşteri payı sefere bağlıysa navlun faturasına
   * kalem, değilse yansıtma faturası.
   */
  public record CostShareSetResponse(
      SourceType sourceType,
      UUID sourceId,
      UUID companyId,
      UUID branchId,
      UUID shipmentId,
      UUID tripCostId,
      Money money,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal tlAmount,
      InvoiceMode invoiceMode,
      List<CostShareResponse> shares) {}
}
