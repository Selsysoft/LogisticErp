package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.fleet.web.LedgerDtos.LedgerEntryResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

/** Araç ve sürücü dökümünün ortak adımları: dönem, toplama, sıralama, sayfalama (P7-B3). */
final class LedgerSupport {

  /** Dönem boşsa son 12 ay; yakıt paylaştırmasıyla (P7-B2) aynı varsayılan. */
  static final int DEFAULT_DAYS = 365;

  record Period(LocalDate from, LocalDate to) {}

  private LedgerSupport() {}

  static Period period(LocalDate from, LocalDate to, LocalDate today) {
    LocalDate end = to != null ? to : today;
    LocalDate start = from != null ? from : end.minusDays(DEFAULT_DAYS);
    if (end.isBefore(start)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    return new Period(start, end);
  }

  /** Tüm kaynaklardan {@code wanted} türlerindeki satırlar; ilgisiz kaynak sorgulanmaz. */
  static List<LedgerEntry> collect(
      List<LedgerEntrySource> sources,
      Set<LedgerEntryType> wanted,
      Function<LedgerEntrySource, List<LedgerEntry>> read) {
    List<LedgerEntry> all = new ArrayList<>();
    for (LedgerEntrySource source : sources) {
      if (source.types().stream().anyMatch(wanted::contains)) {
        read.apply(source).stream().filter(e -> wanted.contains(e.type())).forEach(all::add);
      }
    }
    return all;
  }

  /** En yeni önce; aynı günde tür ve kimlikle kararlı. */
  static final Comparator<LedgerEntry> NEWEST_FIRST =
      Comparator.comparing(LedgerEntry::date)
          .reversed()
          .thenComparing(e -> e.type().ordinal())
          .thenComparing(e -> e.id().toString());

  static Page<LedgerEntryResponse> page(List<LedgerEntry> entries, Pageable pageable) {
    List<LedgerEntry> sorted = entries.stream().sorted(NEWEST_FIRST).toList();
    int from = (int) Math.min(pageable.getOffset(), sorted.size());
    int to = Math.min(from + pageable.getPageSize(), sorted.size());
    List<LedgerEntryResponse> content =
        sorted.subList(from, to).stream().map(LedgerSupport::response).toList();
    return new PageImpl<>(content, pageable, sorted.size());
  }

  static LedgerEntryResponse response(LedgerEntry e) {
    return new LedgerEntryResponse(
        e.date(),
        e.type(),
        e.type().isExpense(),
        e.id(),
        e.reference(),
        e.description(),
        e.shipmentId(),
        e.vehicleId(),
        e.plate(),
        e.driverId(),
        e.driverName(),
        e.km(),
        e.liters(),
        FinancialMask.value(e.amountTl()),
        e.status());
  }

  /** Gider türündeki satırların TL toplamı (tutarı olmayan atlanır). */
  static BigDecimal expenseTotal(List<LedgerEntry> entries) {
    return entries.stream()
        .filter(e -> e.type().isExpense() && e.amountTl() != null)
        .map(LedgerEntry::amountTl)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }
}
