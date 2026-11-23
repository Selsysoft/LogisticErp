package org.ece.blackrose.shipment.web;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.shipment.domain.SubcontractAdvance.Kind;
import org.ece.blackrose.shipment.domain.SubcontractAdvance.Status;

/** Taşeron yakıt/nakit avansı uçlarının istek ve yanıtları (P6-B8). */
public final class SubcontractAdvanceDtos {

  private SubcontractAdvanceDtos() {}

  /**
   * Yeni avans. CASH'te {@code fundAccountId}, FUEL'de {@code stationAccountId} (yakıt veren
   * istasyonun carisi) zorunlu, diğeri boş. Taşeron etabın taşeronudur.
   */
  @Schema(name = "SubcontractAdvanceCreateRequest")
  public record CreateSubcontractAdvanceRequest(
      @NotNull Kind kind,
      @NotNull @Valid Money money,
      UUID fundAccountId,
      UUID stationAccountId,
      @NotNull LocalDate date,
      @Positive BigDecimal exchangeRate,
      @Size(max = 500) String description) {}

  @Schema(name = "SubcontractAdvanceReverseRequest")
  public record ReverseSubcontractAdvanceRequest(
      @NotNull LocalDate date, @NotBlank @Size(max = 500) String reason) {}

  /**
   * Bir avans. Tutar {@code FINANCIAL_VIEW} izni yoksa boş. {@code warning}: avans açık ama etap
   * iptal edilmiş/silinmiş ya da başka taşerona verilmiş (mahsup edilecek hakediş kalmadı).
   */
  @Schema(name = "SubcontractAdvanceResponse")
  public record SubcontractAdvanceResponse(
      UUID id,
      UUID shipmentId,
      UUID legId,
      UUID carrierAccountId,
      String carrierName,
      Kind kind,
      Money money,
      @JsonFormat(shape = JsonFormat.Shape.STRING) @Schema(type = "string", format = "decimal")
          BigDecimal exchangeRate,
      UUID fundAccountId,
      UUID stationAccountId,
      String stationName,
      UUID settlementId,
      LocalDate date,
      String description,
      Status status,
      UUID offsetCostId,
      LocalDate offsetOn,
      LocalDate reversedOn,
      String warning) {}

  /** Etabın avansları ve açıkta kalan avans uyarıları. */
  @Schema(name = "SubcontractAdvanceListResponse")
  public record SubcontractAdvanceListResponse(
      UUID legId, List<SubcontractAdvanceResponse> advances, List<String> warnings) {}
}
