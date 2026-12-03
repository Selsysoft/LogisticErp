package org.ece.blackrose.reporting.subscription;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.util.UUID;
import org.ece.blackrose.reporting.subscription.SubscriptionTypes.ReportFrequency;
import org.ece.blackrose.reporting.subscription.SubscriptionTypes.SubscribedReport;

/** Zamanlanmış rapor e-postası istek/yanıtları (DA R.86). */
public final class ReportSubscriptionDtos {

  private ReportSubscriptionDtos() {}

  /** Rapor süzgeci: şirket, iş yeri (boş = kapsamın tamamı), geriye dönük gün sayısı. */
  @Schema(name = "ReportSubscriptionParams")
  public record Params(UUID companyId, UUID branchId, @Min(1) @Max(366) Integer periodDays) {}

  /**
   * {@code dayOfWeek} 1=Pazartesi…7 (yalnız WEEKLY), {@code dayOfMonth} 1–31 (yalnız MONTHLY; ayın
   * son gününden büyükse son gün), {@code hour} firmanın saatiyle 0–23.
   */
  @Schema(name = "ReportSubscriptionRequest")
  public record SubscriptionRequest(
      @NotNull SubscribedReport reportKey,
      @Valid Params params,
      @NotNull @Pattern(regexp = "xlsx|pdf") String format,
      @NotNull ReportFrequency frequency,
      @Min(1) @Max(7) Integer dayOfWeek,
      @Min(1) @Max(31) Integer dayOfMonth,
      @Min(0) @Max(23) Integer hour,
      Boolean active) {}

  @Schema(name = "ReportSubscriptionResponse")
  public record SubscriptionResponse(
      UUID id,
      SubscribedReport reportKey,
      String reportTitle,
      Params params,
      String format,
      ReportFrequency frequency,
      Integer dayOfWeek,
      Integer dayOfMonth,
      int hour,
      boolean active,
      Instant lastSentAt,
      String deactivatedReason) {

    static SubscriptionResponse of(ReportSubscription s) {
      return new SubscriptionResponse(
          s.getId(),
          s.getReportKey(),
          s.getReportKey().title(),
          new Params(s.getCompanyId(), s.getBranchId(), s.getPeriodDays()),
          s.getFormat(),
          s.getFrequency(),
          s.getDayOfWeek(),
          s.getDayOfMonth(),
          s.getSendHour(),
          s.isActive(),
          s.getLastSentAt(),
          s.getDeactivatedReason());
    }
  }

  /** Abone olunabilecek rapor (kullanıcının izinlerine göre süzülür). */
  @Schema(name = "SubscribableReportResponse")
  public record SubscribableReport(SubscribedReport key, String title, boolean periodic) {}
}
