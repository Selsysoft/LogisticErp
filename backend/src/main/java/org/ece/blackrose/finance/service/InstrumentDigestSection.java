package org.ece.blackrose.finance.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.finance.domain.Account;
import org.ece.blackrose.finance.domain.FinanceTypes.AccountType;
import org.ece.blackrose.finance.domain.FinanceTypes.InstrumentDirection;
import org.ece.blackrose.finance.domain.FinanceTypes.InstrumentKind;
import org.ece.blackrose.finance.domain.FinanceTypes.InstrumentStatus;
import org.ece.blackrose.finance.domain.Instrument;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountRepository;
import org.ece.blackrose.notification.DigestLines;
import org.ece.blackrose.notification.DigestSection;
import org.ece.blackrose.notification.NotificationTopic;
import org.ece.blackrose.organization.BranchFilter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Günlük özette çek/senet vadesi (11.34): vadesi önümüzdeki {@value #WINDOW_DAYS} gün içinde ya da
 * geçmiş olup hâlâ açık olan çek/senetler. Açık = alınan ve portföyde/bankada (tahsil edilecek) ya
 * da verilen ve ödenmemiş. Ciro edilen, tahsil edilen, iade/iptal ve teminattaki senet girmez.
 */
@Component
public class InstrumentDigestSection implements DigestSection {

  static final int WINDOW_DAYS = 7;
  private static final String OPEN =
      """
      ((i.direction = :received and i.status in :receivedOpen)
        or (i.direction = :issued and i.status in :issuedOpen))
        and (:companyId is null or i.companyId = :companyId)
        and (:allBranches = true or i.branchId in :branchIds)
      """;
  private static final List<InstrumentStatus> RECEIVED_OPEN =
      List.of(InstrumentStatus.PORTFOLIO, InstrumentStatus.AT_BANK);
  private static final List<InstrumentStatus> ISSUED_OPEN = List.of(InstrumentStatus.ISSUED);

  /** Özetin okuduğu çek/senet sorguları (iş yeri kapsamıyla). */
  public interface DueInstrumentRepository extends Repository<Instrument, UUID> {

    @Query("select i from Instrument i where i.dueDate < :before and " + OPEN)
    Page<Instrument> dueBefore(
        @Param("before") LocalDate before,
        @Param("received") InstrumentDirection received,
        @Param("issued") InstrumentDirection issued,
        @Param("receivedOpen") Collection<InstrumentStatus> receivedOpen,
        @Param("issuedOpen") Collection<InstrumentStatus> issuedOpen,
        @Param("companyId") UUID companyId,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds,
        Pageable pageable);

    @Query("select count(i) from Instrument i where i.dueDate < :before and " + OPEN)
    long countDueBefore(
        @Param("before") LocalDate before,
        @Param("received") InstrumentDirection received,
        @Param("issued") InstrumentDirection issued,
        @Param("receivedOpen") Collection<InstrumentStatus> receivedOpen,
        @Param("issuedOpen") Collection<InstrumentStatus> issuedOpen,
        @Param("companyId") UUID companyId,
        @Param("allBranches") boolean allBranches,
        @Param("branchIds") Collection<UUID> branchIds);
  }

  private final DueInstrumentRepository instruments;
  private final AccountRepository accounts;

  public InstrumentDigestSection(DueInstrumentRepository instruments, AccountRepository accounts) {
    this.instruments = instruments;
    this.accounts = accounts;
  }

  @Override
  public NotificationTopic topic() {
    return NotificationTopic.INSTRUMENT_DUE;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Content> build(LocalDate today, BranchFilter filter) {
    return build(today, filter, true);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Content> build(LocalDate today, BranchFilter filter, boolean employeeVisible) {
    Page<Instrument> due =
        instruments.dueBefore(
            today.plusDays(WINDOW_DAYS + 1L),
            InstrumentDirection.RECEIVED,
            InstrumentDirection.ISSUED,
            RECEIVED_OPEN,
            ISSUED_OPEN,
            filter.companyId(),
            filter.allBranches(),
            filter.branchIds(),
            PageRequest.of(0, DigestLines.MAX_LINES, Sort.by("dueDate", "id")));
    if (due.isEmpty()) {
      return Optional.empty();
    }
    long overdue =
        instruments.countDueBefore(
            today,
            InstrumentDirection.RECEIVED,
            InstrumentDirection.ISSUED,
            RECEIVED_OPEN,
            ISSUED_OPEN,
            filter.companyId(),
            filter.allBranches(),
            filter.branchIds());
    String title =
        overdue > 0
            ? "Vadesi yaklaşan çek/senet: %d, %d tanesi gecikmiş"
                .formatted(due.getTotalElements(), overdue)
            : "Vadesi yaklaşan çek/senet: %d".formatted(due.getTotalElements());
    return Optional.of(
        new Content(
            title,
            DigestLines.limited(
                lines(due.getContent(), today, employeeVisible), due.getTotalElements()),
            "/finance/instruments"));
  }

  /** Personel carisi izni olmayan alıcıya personel carisinin adı yerine "Cari" yazılır. */
  private List<String> lines(List<Instrument> shown, LocalDate today, boolean employeeVisible) {
    Map<UUID, String> names =
        accounts
            .findAllById(shown.stream().map(Instrument::getAccountId).distinct().toList())
            .stream()
            .filter(account -> employeeVisible || account.getType() != AccountType.EMPLOYEE)
            .collect(Collectors.toMap(Account::getId, Account::getName, (a, b) -> a));
    return shown.stream()
        .map(
            instrument ->
                label(instrument.getKind(), instrument.getDirection())
                    + " "
                    + instrument.getNumber()
                    + " — "
                    + names.getOrDefault(instrument.getAccountId(), "Cari")
                    + " — "
                    + DigestLines.money(
                        instrument.getMoney().amount(), instrument.getMoney().currency())
                    + ", vade "
                    + DigestLines.date(instrument.getDueDate())
                    + (instrument.getDueDate().isBefore(today) ? " (GECİKMİŞ)" : ""))
        .toList();
  }

  static String label(InstrumentKind kind, InstrumentDirection direction) {
    String which = direction == InstrumentDirection.RECEIVED ? "Alınan" : "Verilen";
    return which + (kind == InstrumentKind.CHECK ? " çek" : " senet");
  }
}
