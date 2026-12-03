package org.ece.blackrose.finance.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.ece.blackrose.finance.domain.RateOrigin;
import org.ece.blackrose.finance.service.DailyRateService;
import org.ece.blackrose.finance.service.DailyRateService.DailyRate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Günlük elle kur (P5-B2, DA 1.21): bir gün ve döviz için TCMB kuru, elle kur, set eden ve zaman.
 * Kur kiracı geneldir (iş yeri kapsamı yok); elle kuru yalnız {@code FINANCE_MANAGE} yazar.
 */
@RestController
@RequestMapping("/api/v1/finance/exchange-rates/daily")
public class DailyRateController {

  @Schema(name = "DailyRateResponse")
  public record DailyRateResponse(
      LocalDate date,
      String currency,
      BigDecimal tcmbRate,
      BigDecimal tcmbSellingRate,
      LocalDate tcmbRateDate,
      BigDecimal overrideRate,
      String setBy,
      Instant setAt,
      BigDecimal effectiveRate,
      RateOrigin effectiveSource) {

    static DailyRateResponse of(DailyRate r) {
      return new DailyRateResponse(
          r.date(),
          r.currency(),
          r.tcmbRate(),
          r.tcmbSellingRate(),
          r.tcmbRateDate(),
          r.overrideRate(),
          r.setBy(),
          r.setAt(),
          r.effectiveRate(),
          r.effectiveSource());
    }
  }

  @Schema(name = "SetDailyRateRequest")
  public record SetDailyRateRequest(
      @NotNull LocalDate date,
      @NotBlank @Size(min = 3, max = 3) String currency,
      @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 13, fraction = 6)
          BigDecimal rate) {}

  private final DailyRateService daily;

  public DailyRateController(DailyRateService daily) {
    this.daily = daily;
  }

  @GetMapping
  @PreAuthorize("hasAuthority('FINANCE_VIEW')")
  DailyRateResponse getDailyRate(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
      @RequestParam String currency) {
    return DailyRateResponse.of(daily.get(date, currency));
  }

  @PutMapping
  @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
  DailyRateResponse setDailyRate(@Valid @RequestBody SetDailyRateRequest request) {
    return DailyRateResponse.of(daily.set(request.date(), request.currency(), request.rate()));
  }
}
