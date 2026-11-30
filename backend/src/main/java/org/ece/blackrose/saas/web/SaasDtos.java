package org.ece.blackrose.saas.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.saas.domain.SaasTypes.LimitedResource;
import org.ece.blackrose.saas.domain.SaasTypes.SaasInvoiceStatus;
import org.ece.blackrose.saas.domain.SaasTypes.SubscriptionStatus;
import org.ece.blackrose.saas.domain.SaasTypes.SuspendReason;
import org.ece.blackrose.saas.service.DependencyHealth.Dependency;
import org.ece.blackrose.saas.service.PresenceTracker.Presence;
import org.ece.blackrose.tenant.domain.TenantStatus;
import org.ece.blackrose.tenant.domain.TenantType;

public final class SaasDtos {

  private SaasDtos() {}

  public enum HealthStatus {
    OK,
    DEGRADED,
    CRITICAL
  }

  public record Usage(
      int users, int vehicles, int shipmentsMonth, int companies, int branches, int driverSeats) {}

  /**
   * {@code limit} etkin sınırdır (kiracı sınırı varsa o, yoksa planınki; boş = sınırsız); {@code
   * planLimit} ve {@code tenantLimit} kaynağı gösterir (DA 3.15).
   */
  public record LimitUsage(
      LimitedResource resource,
      int used,
      Integer limit,
      boolean warning,
      boolean reached,
      Integer planLimit,
      Integer tenantLimit) {}

  /** Kiracıya özel sınırlar; boş değer planın değerine döner (DA 3.15). */
  public record TenantLimitsRequest(
      @Min(1) Integer maxUsers,
      @Min(1) Integer maxVehicles,
      @Min(1) Integer maxShipmentsMonth,
      @Min(1) Integer maxCompanies,
      @Min(1) Integer maxBranches,
      @Min(1) Integer maxDriverSeats) {}

  public record TenantLimitsResponse(
      UUID tenantId,
      Integer maxUsers,
      Integer maxVehicles,
      Integer maxShipmentsMonth,
      Integer maxCompanies,
      Integer maxBranches,
      Integer maxDriverSeats) {}

  public record SavePlanRequest(
      @NotBlank @Pattern(regexp = "^[A-Z0-9_-]{2,32}$") String code,
      @NotBlank @Size(max = 100) String name,
      @NotNull @DecimalMin("0") BigDecimal monthlyPrice,
      @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
      @Min(1) Integer maxUsers,
      @Min(1) Integer maxVehicles,
      @Min(1) Integer maxShipmentsMonth,
      @Min(1) Integer maxCompanies,
      @Min(1) Integer maxBranches,
      @Min(1) Integer maxDriverSeats,
      boolean active) {}

  @Schema(name = "SaasPlanResponse")
  public record PlanResponse(
      UUID id,
      String code,
      String name,
      BigDecimal monthlyPrice,
      String currency,
      Integer maxUsers,
      Integer maxVehicles,
      Integer maxShipmentsMonth,
      Integer maxCompanies,
      Integer maxBranches,
      Integer maxDriverSeats,
      boolean active) {}

  /** Kiracı için elle girilen son ödeme (P12-B2); ödeme sağlayıcısı ve SaaS faturası değildir. */
  @Schema(name = "RecordTenantPaymentRequest")
  public record RecordTenantPaymentRequest(
      @NotNull LocalDate paidOn,
      @NotNull @DecimalMin(value = "0", inclusive = false) BigDecimal amount,
      @NotBlank @Pattern(regexp = "^[A-Z]{3}$") String currency,
      @Size(max = 500) String note) {}

  @Schema(name = "TenantPaymentResponse")
  public record TenantPaymentResponse(
      UUID id,
      UUID tenantId,
      LocalDate paidOn,
      BigDecimal amount,
      String currency,
      String note,
      String recordedBy) {}

  public record ChangePlanRequest(@NotNull UUID planId) {}

  /** Kiracı türü değişikliği (P9-B6); REAL seçilince ön yüzde demo ibareleri gizlenir. */
  @Schema(name = "ChangeTenantTypeRequest")
  public record ChangeTenantTypeRequest(@NotNull TenantType tenantType) {}

  @Schema(name = "TenantTypeResponse")
  public record TenantTypeResponse(UUID id, TenantType tenantType) {}

  public record ExtendTrialRequest(@NotNull LocalDate until) {}

  public record CloseTenantRequest(@NotBlank String confirmCode) {}

  public record MarkPaidRequest(
      @NotNull LocalDate date, @NotBlank @Size(max = 200) String reference) {}

  @Schema(name = "SaasInvoiceResponse")
  public record InvoiceResponse(
      UUID id,
      UUID tenantId,
      String tenantCode,
      String number,
      String planName,
      LocalDate periodStart,
      LocalDate periodEnd,
      BigDecimal amount,
      String currency,
      SaasInvoiceStatus status,
      LocalDate issuedOn,
      LocalDate dueOn,
      LocalDate paidOn,
      String paymentRef,
      int failedAttempts,
      int reminderCount) {}

  public record TenantOverview(
      UUID id,
      String code,
      String name,
      TenantStatus status,
      TenantType tenantType,
      UUID planId,
      String planName,
      SubscriptionStatus subscriptionStatus,
      SuspendReason suspendReason,
      LocalDate trialEndsOn,
      LocalDate nextBillingOn,
      List<LimitUsage> limits,
      Presence online,
      long openInvoices) {}

  public record SlowEndpoint(String endpoint, long count, long meanMillis, long maxMillis) {}

  /** İstek sayıları uygulama açıldığından beri birikir. */
  public record HealthResponse(
      HealthStatus status,
      List<String> issues,
      boolean databaseUp,
      long databaseMillis,
      int connectionsActive,
      int connectionsIdle,
      int connectionsWaiting,
      long requests,
      long serverErrors,
      List<SlowEndpoint> slowestEndpoints,
      Map<TenantStatus, Long> tenantsByStatus,
      long onlineActive,
      long onlineIdle,
      long overdueInvoices,
      List<Dependency> dependencies) {}

  /** Firmanın kendi aboneliği. */
  public record MySubscriptionResponse(
      String planName,
      BigDecimal monthlyPrice,
      String currency,
      SubscriptionStatus status,
      LocalDate trialEndsOn,
      LocalDate nextBillingOn,
      List<LimitUsage> limits,
      List<InvoiceResponse> invoices) {}
}
