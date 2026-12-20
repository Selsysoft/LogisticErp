package org.ece.blackrose.driverapp.reconciliation;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.driverapp.chat.DriverMessage;
import org.ece.blackrose.driverapp.chat.DriverMessage.ContextType;
import org.ece.blackrose.driverapp.chat.DriverMessageService;
import org.ece.blackrose.driverapp.reconciliation.ReconciliationEvent.Kind;
import org.ece.blackrose.finance.repository.FinanceRepositories.AccountTransactionRepository;
import org.ece.blackrose.finance.repository.FinanceRepositories.BalanceRow;
import org.ece.blackrose.finance.repository.FinanceRepositories.StatementRow;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.service.CurrentDriver;
import org.ece.blackrose.fleet.web.DriverAdvanceDtos.DriverBalanceLine;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.notification.push.AppNotification;
import org.ece.blackrose.notification.push.AppNotifier;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ayrılışta cari mutabakat (sofor.md §13, SFR-023 c, SFR-F11-001/002; A-3 kararı 2026-12-20). Ofis
 * (FLEET_EDIT) ister; şoför carisinin ekstresini defterden görür ve "Mutabıkım" ya da gerekçeli
 * "İtirazım var" der. İtiraz ofis sohbetine bağlamlı sistem mesajı olarak düşer; ofis düzeltmeyi
 * ters kayıtla yapar ve yeniden ister. Kayıt ekleme-yalnız, bakiye saklanmaz. İtiraz yolu sunucuda
 * ve ofiste tamdır; şoför ekranında düğmesi kullanıcı kararıyla gizlidir.
 */
@Service
public class ReconciliationService {

  /** Şoföre gösterilen en çok ekstre satırı. */
  static final int MAX_LINES = 2000;

  private static final LocalDate BEGINNING = LocalDate.of(1, 1, 1);
  private static final List<UUID> ALL_BRANCHES = List.of(BranchFilter.NONE);

  public interface ReconciliationEventRepository extends JpaRepository<ReconciliationEvent, UUID> {
    Optional<ReconciliationEvent> findByClientId(UUID clientId);

    List<ReconciliationEvent> findByDriverIdOrderByCreatedAtAscIdAsc(UUID driverId);

    Optional<ReconciliationEvent> findFirstByDriverIdOrderByCreatedAtDescIdDesc(UUID driverId);

    /** Her şoförün son olayı; açık olanlar (istendi ya da itiraz) ofis kuyruğudur. */
    @Query(
        value =
            "select distinct on (driver_id) * from driver_reconciliation_event"
                + " order by driver_id, created_at desc, id desc",
        nativeQuery = true)
    List<ReconciliationEvent> latestPerDriver();
  }

  @Schema(name = "DriverReconciliationLine")
  public record Line(
      LocalDate date,
      String description,
      String direction,
      BigDecimal amount,
      String currency,
      BigDecimal balance) {}

  /** Şoförün gördüğü mutabakat: durum ve canlı defterden ekstre. */
  @Schema(name = "MyReconciliation")
  public record Mine(
      Kind state,
      UUID requestId,
      Instant requestedAt,
      Instant answeredAt,
      List<DriverBalanceLine> balances,
      List<Line> lines,
      boolean truncated) {}

  @Schema(name = "ReconciliationAnswer")
  public record AnswerBody(
      @NotNull UUID clientId, @NotNull Kind decision, @Size(max = 1000) String note) {}

  @Schema(name = "DriverReconciliationEvent")
  public record EventRow(Kind kind, String note, String userName, Instant at) {}

  @Schema(name = "DriverReconciliation")
  public record OfficeView(
      UUID driverId,
      String driverName,
      Kind state,
      Instant at,
      String note,
      List<DriverBalanceLine> balances,
      List<EventRow> events) {}

  private final ReconciliationEventRepository events;
  private final DriverRepository drivers;
  private final CurrentDriver currentDriver;
  private final AccountTransactionRepository transactions;
  private final DriverMessageService chat;
  private final AppNotifier notifier;
  private final UserAccountRepository users;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public ReconciliationService(
      ReconciliationEventRepository events,
      DriverRepository drivers,
      CurrentDriver currentDriver,
      AccountTransactionRepository transactions,
      DriverMessageService chat,
      AppNotifier notifier,
      UserAccountRepository users,
      TenantClock clock) {
    this.events = events;
    this.drivers = drivers;
    this.currentDriver = currentDriver;
    this.transactions = transactions;
    this.chat = chat;
    this.notifier = notifier;
    this.users = users;
    this.clock = clock;
  }

  // --- şoför

  /** Mutabakat hiç istenmediyse durum boş, ekstre yok. */
  @Transactional(readOnly = true)
  public Mine mine() {
    Driver driver = currentDriver.require();
    List<ReconciliationEvent> history =
        events.findByDriverIdOrderByCreatedAtAscIdAsc(driver.getId());
    if (history.isEmpty()) {
      return new Mine(null, null, null, null, List.of(), List.of(), false);
    }
    ReconciliationEvent last = history.get(history.size() - 1);
    ReconciliationEvent request = lastRequest(history);
    List<Line> lines = lines(driver);
    return new Mine(
        last.getKind(),
        request.getId(),
        request.getCreatedAt(),
        last.getKind() == Kind.REQUESTED ? null : last.getCreatedAt(),
        balances(driver),
        lines.size() > MAX_LINES ? lines.subList(lines.size() - MAX_LINES, lines.size()) : lines,
        lines.size() > MAX_LINES);
  }

  /** Aynı istemci anahtarıyla ikinci istek yeni kayıt açmaz. Yalnız açık istek yanıtlanır. */
  @Transactional
  public Mine answer(AnswerBody body) {
    Driver driver = currentDriver.require();
    Optional<ReconciliationEvent> existing = events.findByClientId(body.clientId());
    if (existing.isPresent()) {
      if (!existing.get().getDriverId().equals(driver.getId())) {
        throw notFound();
      }
      return mine();
    }
    if (body.decision() == Kind.REQUESTED) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "RECONCILIATION_DECISION", "Mutabık ya da itiraz seçilmeli.");
    }
    String note = trim(body.note());
    if (body.decision() == Kind.DISPUTED && note == null) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "RECONCILIATION_REASON", "İtiraz gerekçesi yazılmalı.");
    }
    drivers.findForUpdate(driver.getId());
    ReconciliationEvent last =
        events.findFirstByDriverIdOrderByCreatedAtDescIdDesc(driver.getId()).orElse(null);
    if (last == null || last.getKind() != Kind.REQUESTED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "RECONCILIATION_NOT_OPEN", "Yanıt bekleyen mutabakat yok.");
    }
    events.saveAndFlush(
        new ReconciliationEvent(
            body.clientId(), driver.getId(), body.decision(), note, me(), Instant.now()));
    String text =
        body.decision() == Kind.AGREED
            ? "Ayrılış mutabakatı: Mutabıkım."
            : "Ayrılış mutabakatı: İtirazım var — " + note;
    chat.system(
        driver,
        driver.getUserId(),
        true,
        DriverMessage.Kind.SYSTEM,
        text,
        null,
        ContextType.DRIVER_RECONCILIATION,
        last.getId());
    return mine();
  }

  // --- ofis

  /** Ofis mutabakat ister; açık istek varken ikinci istek açılmaz. */
  @Transactional
  public OfficeView request(UUID driverId, String rawNote) {
    Driver driver = drivers.findForUpdate(driverId).orElseThrow(ReconciliationService::notFound);
    if (driver.getUserId() == null) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "DRIVER_NOT_LINKED",
          "Şoförün uygulama hesabı yok; mutabakat şoföre ulaşamaz.");
    }
    ReconciliationEvent last =
        events.findFirstByDriverIdOrderByCreatedAtDescIdDesc(driverId).orElse(null);
    if (last != null && last.getKind() == Kind.REQUESTED) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "RECONCILIATION_OPEN", "Şoförden yanıt bekleniyor.");
    }
    String note = trim(rawNote);
    ReconciliationEvent request =
        events.saveAndFlush(
            new ReconciliationEvent(null, driverId, Kind.REQUESTED, note, me(), Instant.now()));
    String text =
        "Ayrılış mutabakatı için cari ekstrenizi kontrol edin: Hesabım › Özet."
            + (note == null ? "" : " Not: " + note);
    chat.system(
        driver,
        me(),
        false,
        DriverMessage.Kind.SYSTEM,
        text,
        null,
        ContextType.DRIVER_RECONCILIATION,
        request.getId());
    notifier.notify(
        new AppNotifier.Notice(
            driver.getUserId(),
            AppNotification.Kind.RECONCILIATION_REQUEST,
            "Cari mutabakat",
            "Ayrılış mutabakatı için cari ekstrenizi kontrol edin.",
            "/hesabim",
            "DRIVER_RECONCILIATION",
            request.getId(),
            false));
    return view(driver);
  }

  @Transactional(readOnly = true)
  public OfficeView forDriver(UUID driverId) {
    return view(drivers.findById(driverId).orElseThrow(ReconciliationService::notFound));
  }

  /** Açık mutabakatlar (yanıt bekleyen ya da itiraz edilen), en eskisi önce. */
  @Transactional(readOnly = true)
  public List<OfficeView> open() {
    List<ReconciliationEvent> latest =
        events.latestPerDriver().stream()
            .filter(event -> event.getKind() != Kind.AGREED)
            .sorted(Comparator.comparing(ReconciliationEvent::getCreatedAt))
            .toList();
    Map<UUID, Driver> byId =
        drivers.findAllById(latest.stream().map(ReconciliationEvent::getDriverId).toList()).stream()
            .collect(Collectors.toMap(Driver::getId, Function.identity()));
    List<OfficeView> rows = new ArrayList<>();
    for (ReconciliationEvent event : latest) {
      Driver driver = byId.get(event.getDriverId());
      rows.add(
          new OfficeView(
              driver.getId(),
              driver.getFullName(),
              event.getKind(),
              event.getCreatedAt(),
              event.getNote(),
              List.of(),
              List.of()));
    }
    return rows;
  }

  private OfficeView view(Driver driver) {
    List<ReconciliationEvent> history =
        events.findByDriverIdOrderByCreatedAtAscIdAsc(driver.getId());
    Map<UUID, String> names = names(history.stream().map(ReconciliationEvent::getUserId).toList());
    List<EventRow> rows =
        history.stream()
            .map(
                event ->
                    new EventRow(
                        event.getKind(),
                        event.getNote(),
                        names.get(event.getUserId()),
                        event.getCreatedAt()))
            .toList();
    ReconciliationEvent last = history.isEmpty() ? null : history.get(history.size() - 1);
    return new OfficeView(
        driver.getId(),
        driver.getFullName(),
        last == null ? null : last.getKind(),
        last == null ? null : last.getCreatedAt(),
        last == null ? null : last.getNote(),
        balances(driver),
        rows);
  }

  // --- defter (saklanmaz)

  private List<DriverBalanceLine> balances(Driver driver) {
    if (driver.getAccountId() == null) {
      return List.of();
    }
    List<DriverBalanceLine> lines = new ArrayList<>();
    for (BalanceRow row :
        transactions.balances(List.of(driver.getAccountId()), true, null, true, ALL_BRANCHES)) {
      lines.add(
          new DriverBalanceLine(
              row.getCurrency(), row.getDebit().subtract(row.getCredit()), row.getTlBalance()));
    }
    return lines;
  }

  private List<Line> lines(Driver driver) {
    if (driver.getAccountId() == null) {
      return List.of();
    }
    List<StatementRow> rows =
        transactions.statementRows(
            driver.getAccountId(),
            "",
            BEGINNING,
            clock.today(),
            false,
            true,
            BranchFilter.NONE,
            true,
            ALL_BRANCHES,
            MAX_LINES + 1,
            0);
    return rows.stream()
        .map(
            row ->
                new Line(
                    row.getTransactionDate(),
                    row.getDescription(),
                    row.getDirection(),
                    row.getAmount(),
                    row.getCurrency(),
                    row.getRunningBalance()))
        .toList();
  }

  private static ReconciliationEvent lastRequest(List<ReconciliationEvent> history) {
    for (int i = history.size() - 1; i >= 0; i--) {
      if (history.get(i).getKind() == Kind.REQUESTED) {
        return history.get(i);
      }
    }
    throw new IllegalStateException("Mutabakat isteği olmadan yanıt olamaz.");
  }

  private Map<UUID, String> names(Collection<UUID> ids) {
    Map<UUID, String> names = new LinkedHashMap<>();
    for (UserAccount user : users.findAllById(ids.stream().distinct().toList())) {
      names.put(user.getId(), user.getFullName());
    }
    return names;
  }

  private static String trim(String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    String value = text.strip();
    return value.length() > 1000 ? value.substring(0, 1000) : value;
  }

  private static UUID me() {
    return AuthenticatedUser.require().id();
  }

  private static BusinessException notFound() {
    return new BusinessException(HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı.");
  }
}
