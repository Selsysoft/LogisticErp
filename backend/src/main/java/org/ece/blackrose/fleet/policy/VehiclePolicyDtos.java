package org.ece.blackrose.fleet.policy;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyStatus;
import org.ece.blackrose.fleet.policy.PolicyTypes.PolicyType;

/** Poliçe, MTV ve aylara dağıtım uçlarının istek/yanıtları (P7-B6). */
public final class VehiclePolicyDtos {

  private VehiclePolicyDtos() {}

  /**
   * Yeni kayıt. Ödeme tarihinde tek araç masrafı yazılır: tedarikçi (sigorta şirketi) carisine borç
   * ya da banka/kasadan ödeme. Trafik sigortası ve kaskoda sigorta şirketi (cari ya da ad)
   * zorunludur.
   */
  @Schema(name = "CreateVehiclePolicyRequest")
  public record CreatePolicyRequest(
      @NotNull PolicyType type,
      @Size(max = 50) String policyNo,
      @Size(max = 150) String insurerName,
      UUID supplierAccountId,
      UUID fundAccountId,
      @NotNull LocalDate startDate,
      @NotNull LocalDate endDate,
      @NotNull @Valid Money money,
      @Positive BigDecimal exchangeRate,
      @NotNull LocalDate paymentDate,
      @NotNull UUID branchId,
      @Size(max = 500) String description) {}

  /** Fesih (araç satıldı/pasife alındı): dağıtım bu günde durur, kalan dönem ayrı gösterilir. */
  @Schema(name = "TerminateVehiclePolicyRequest")
  public record TerminatePolicyRequest(@NotNull LocalDate date) {}

  /** İptal tarihi; boşsa bugün. */
  @Schema(name = "ReverseVehiclePolicyRequest")
  public record ReversePolicyRequest(LocalDate date) {}

  @Schema(name = "VehiclePolicyResponse")
  public record PolicyResponse(
      UUID id,
      PolicyType type,
      UUID vehicleId,
      String plate,
      String policyNo,
      String insurerName,
      UUID supplierAccountId,
      LocalDate startDate,
      LocalDate endDate,
      /** Mali izin (FINANCIAL_VIEW) yoksa boş. */
      Money money,
      BigDecimal tlAmount,
      LocalDate paymentDate,
      String description,
      UUID companyId,
      UUID branchId,
      UUID vehicleExpenseId,
      UUID complianceDocumentId,
      LocalDate terminatedOn,
      PolicyStatus status,
      LocalDate reversedOn) {}

  /** Yılın bir ayına düşen pay (TL). */
  @Schema(name = "PolicyAllocationMonthResponse")
  public record MonthAmount(int month, BigDecimal amount) {}

  /** Bir kaydın yıla düşen payı ve (fesihte) kalan dönemi. */
  @Schema(name = "PolicyAllocationRowResponse")
  public record AllocationRow(
      UUID policyId,
      PolicyType type,
      String policyNo,
      LocalDate startDate,
      LocalDate endDate,
      LocalDate terminatedOn,
      BigDecimal tlAmount,
      BigDecimal allocatedInYear,
      LocalDate remainingFrom,
      LocalDate remainingTo,
      BigDecimal remainingAmount) {}

  /**
   * Aracın yıllık poliçe/MTV giderinin gün oranıyla aylara dağıtımı (sorguda hesaplanır,
   * saklanmaz). {@code remainingTotal}: feshedilen kayıtların bu yıl ya da öncesinde başlayan kalan
   * dönemi. Mali izin yoksa tutarlar boş.
   */
  @Schema(name = "PolicyAllocationResponse")
  public record PolicyAllocationResponse(
      UUID vehicleId,
      int year,
      List<MonthAmount> months,
      BigDecimal total,
      BigDecimal remainingTotal,
      List<AllocationRow> policies) {}
}
