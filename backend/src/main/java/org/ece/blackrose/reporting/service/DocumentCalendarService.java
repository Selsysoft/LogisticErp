package org.ece.blackrose.reporting.service;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.sql.Date;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.repository.FleetRepositories.FleetSettingsRepository;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.reporting.service.TableExporter.Table;
import org.ece.blackrose.reporting.web.DocumentCalendarDtos.DocumentCalendarEmptySubjectResponse;
import org.ece.blackrose.reporting.web.DocumentCalendarDtos.DocumentCalendarResponse;
import org.ece.blackrose.reporting.web.DocumentCalendarDtos.DocumentCalendarRowResponse;
import org.ece.blackrose.reporting.web.DocumentCalendarDtos.Status;
import org.ece.blackrose.reporting.web.DocumentCalendarDtos.Subject;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * R.63 belge takvimi (P8-B8): araç ve sürücü belgelerinin bitiş tarihleri. Her araç/sürücü ve belge
 * türünün yalnız güncel (en geç bitişli) kaydı listelenir; yenilenen belgenin eski kaydı çıkmaz.
 * Süresiz belge (ruhsat) ve bitişsiz sürücü belgesi takvimde yoktur. İş yeri/şirket kapsamı
 * sunucudadır; sorguya yalnız sabit kolon adları birleşir, değerler bağlı parametredir.
 */
@Service
@Transactional(readOnly = true)
public class DocumentCalendarService {

  /** Süzgeç; boş alan süzmez. {@code to} boşsa bugün + {@value #DEFAULT_DAYS} gün. */
  @Schema(name = "DocumentCalendarFilter")
  public record Filter(
      LocalDate from,
      LocalDate to,
      Subject subject,
      UUID companyId,
      UUID branchId,
      String search) {}

  static final int DEFAULT_DAYS = 60;
  private static final int WARNING_DAYS = 30;

  @PersistenceContext private EntityManager em;

  private final BranchScopeService scope;
  private final TenantClock clock;
  private final FleetSettingsRepository settings;

  public DocumentCalendarService(
      BranchScopeService scope, TenantClock clock, FleetSettingsRepository settings) {
    this.scope = scope;
    this.clock = clock;
    this.settings = settings;
  }

  /**
   * {@code includeEmpty}: süzgece uyan (kapsam, tür, arama) ama pencerede satırı olmayan araç ve
   * sürücüler {@code emptySubjects} listesine girer; hiç belgesi olmayan araç çizelgede görünür.
   * {@code onlyIssues} (P13-B2, belge çizelgesindeki "yalnız sorunlular"): yalnız süresi geçmiş ya
   * da yaklaşan belgesi olan veya filo ayarındaki zorunlu belgelerinden biri takvimde olmayan
   * araç/sürücünün satırları ve belgesiz kayıtları kalır; sayaçlar kalan satırlardandır.
   */
  public DocumentCalendarResponse calendar(
      Filter filter, boolean includeEmpty, boolean onlyIssues) {
    LocalDate today = clock.today();
    LocalDate to = filter.to() == null ? today.plusDays(DEFAULT_DAYS) : filter.to();
    if (filter.from() != null && filter.from().isAfter(to)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "PERIOD_INVALID", "Başlangıç tarihi bitişten sonra olamaz.");
    }
    BranchFilter branch =
        scope.filter(
            filter.companyId(), filter.branchId() == null ? null : List.of(filter.branchId()));
    List<DocumentCalendarRowResponse> rows = new ArrayList<>();
    String needle = filter.search() == null ? "" : filter.search().trim().toLowerCase(Locale.ROOT);
    for (Object[] r : fixedDocuments(filter, to, branch)) {
      String code = (String) r[2];
      rows.add(
          row(
              Subject.valueOf(r[0].toString()),
              uuid(r[1]),
              (String) r[5],
              code,
              label(code),
              (String) r[3],
              r[4],
              WARNING_DAYS,
              today));
    }
    for (Object[] r : customDocuments(filter, to, branch)) {
      rows.add(
          row(
              Subject.DRIVER,
              uuid(r[0]),
              (String) r[4],
              (String) r[1],
              (String) r[2],
              (String) r[3],
              r[5],
              ((Number) r[6]).intValue(),
              today));
    }
    List<DocumentCalendarRowResponse> shown =
        rows.stream()
            .filter(row -> needle.isEmpty() || matches(row, needle))
            .sorted(
                Comparator.comparing(DocumentCalendarRowResponse::expiresOn)
                    .thenComparing(DocumentCalendarRowResponse::subjectLabel)
                    .thenComparing(DocumentCalendarRowResponse::docType))
            .toList();
    List<DocumentCalendarEmptySubjectResponse> empty =
        includeEmpty ? emptySubjects(filter, branch, needle, shown) : List.of();
    Set<UUID> trailers = filter.subject() == Subject.DRIVER ? Set.of() : trailerIds();
    if (onlyIssues) {
      Required required = requiredDocuments(trailers);
      Set<UUID> issues = new HashSet<>();
      documentsBySubject(shown)
          .forEach(
              (id, held) -> {
                if (held.issue || !missing(required, held).isEmpty()) {
                  issues.add(id);
                }
              });
      shown = shown.stream().filter(row -> issues.contains(row.subjectId())).toList();
      empty =
          empty.stream()
              .filter(e -> !required.of(e.subjectType(), e.subjectId()).isEmpty())
              .toList();
    }
    int expired = (int) shown.stream().filter(row -> row.status() == Status.EXPIRED).count();
    int dueSoon = (int) shown.stream().filter(row -> row.status() == Status.DUE_SOON).count();
    Set<UUID> listed = new HashSet<>();
    shown.forEach(row -> listed.add(row.subjectId()));
    empty.forEach(e -> listed.add(e.subjectId()));
    List<UUID> listedTrailers = trailers.stream().filter(listed::contains).sorted().toList();
    return new DocumentCalendarResponse(
        filter.from(), to, shown.size(), expired, dueSoon, shown, empty, listedTrailers);
  }

  @SuppressWarnings("unchecked")
  private List<DocumentCalendarEmptySubjectResponse> emptySubjects(
      Filter filter, BranchFilter branch, String needle, List<DocumentCalendarRowResponse> shown) {
    Set<UUID> withRows = new HashSet<>();
    shown.forEach(row -> withRows.add(row.subjectId()));
    List<DocumentCalendarEmptySubjectResponse> result = new ArrayList<>();
    for (Subject subject : Subject.values()) {
      if (filter.subject() != null && filter.subject() != subject) {
        continue;
      }
      boolean vehicle = subject == Subject.VEHICLE;
      Map<String, Object> params = new HashMap<>();
      String clause = scopeClause(filter, branch, "x.branch_id", params);
      var query =
          em.createNativeQuery(
              ("select x.id, %s from %s x left join branch b on b.id = x.branch_id"
                      + " where x.deleted = false %s order by 2, 1")
                  .formatted(
                      vehicle ? "x.plate" : "x.full_name", vehicle ? "vehicle" : "driver", clause));
      params.forEach(query::setParameter);
      for (Object[] r : (List<Object[]>) query.getResultList()) {
        UUID id = uuid(r[0]);
        String label = (String) r[1];
        if (!withRows.contains(id)
            && (needle.isEmpty() || label.toLowerCase(Locale.ROOT).contains(needle))) {
          result.add(new DocumentCalendarEmptySubjectResponse(subject, id, label));
        }
      }
    }
    return result;
  }

  /**
   * Dışa aktarım tablosu; ekran ucuyla aynı {@link #calendar(Filter, boolean, boolean)} sonucundan.
   * {@code includeEmpty} ile çizelgedeki gibi takvimde olmayan zorunlu belge "Yok", belgesiz ve
   * zorunlu belgesi tanımsız araç/sürücü "Belge yok" satırı olur. En çok {@value
   * TableDownload#MAX_ROWS} satır (fazlası 422).
   */
  public Table table(Filter filter, boolean includeEmpty, boolean onlyIssues) {
    DocumentCalendarResponse report = calendar(filter, includeEmpty, onlyIssues);
    List<List<Object>> rows = new ArrayList<>();
    for (DocumentCalendarRowResponse r : report.rows()) {
      rows.add(
          line(
              r.subjectType(),
              r.subjectLabel(),
              r.docTypeName(),
              r.number() == null ? "" : r.number(),
              r.expiresOn().toString(),
              Long.valueOf(r.daysLeft()),
              statusText(r.status())));
    }
    if (includeEmpty) {
      rows.addAll(missingLines(report));
    }
    TableDownload.requireWithinLimit(rows.size());
    String from = report.from() == null ? "başlangıçsız" : report.from().toString();
    return new Table(
        "Belge takvimi",
        from + " - " + report.to(),
        List.of("Tür", "Araç / Sürücü", "Belge", "Belge no", "Bitiş", "Kalan gün", "Durum"),
        rows);
  }

  /** Takvimde olmayan zorunlu belgeler ("Yok") ve belgesiz kayıtlar ("Belge yok"), ada göre. */
  private List<List<Object>> missingLines(DocumentCalendarResponse report) {
    Required required = requiredDocuments(new HashSet<>(report.trailerIds()));
    Map<UUID, Held> held = documentsBySubject(report.rows());
    for (DocumentCalendarEmptySubjectResponse e : report.emptySubjects()) {
      held.putIfAbsent(e.subjectId(), new Held(e.subjectId(), e.subjectType(), e.label()));
    }
    List<Held> subjects =
        held.values().stream()
            .sorted(Comparator.comparing((Held h) -> h.subject).thenComparing(h -> h.label))
            .toList();
    List<List<Object>> lines = new ArrayList<>();
    for (Held h : subjects) {
      List<String> absent = missing(required, h);
      for (String code : absent) {
        lines.add(line(h.subject, h.label, label(code), "", "", null, "Yok"));
      }
      if (absent.isEmpty() && h.codes.isEmpty()) {
        lines.add(line(h.subject, h.label, "", "", "", null, "Belge yok"));
      }
    }
    return lines;
  }

  @SuppressWarnings("java:S107")
  private static List<Object> line(
      Subject subject,
      String label,
      String document,
      String number,
      String expires,
      Long daysLeft,
      String status) {
    List<Object> line = new ArrayList<>();
    line.add(subject == Subject.VEHICLE ? "Araç" : "Sürücü");
    line.add(label);
    line.add(document);
    line.add(number);
    line.add(expires);
    line.add(daysLeft);
    line.add(status);
    return line;
  }

  /**
   * Bir araç/sürücünün takvimdeki belge türleri ve sorunlu (geçmiş/yaklaşan) belgesi olup olmadığı.
   */
  private static final class Held {
    private final UUID id;
    private final Subject subject;
    private final String label;
    private final Set<String> codes = new HashSet<>();
    private boolean issue;

    private Held(UUID id, Subject subject, String label) {
      this.id = id;
      this.subject = subject;
      this.label = label;
    }
  }

  private static Map<UUID, Held> documentsBySubject(List<DocumentCalendarRowResponse> rows) {
    Map<UUID, Held> result = new LinkedHashMap<>();
    for (DocumentCalendarRowResponse row : rows) {
      Held h =
          result.computeIfAbsent(
              row.subjectId(), id -> new Held(id, row.subjectType(), row.subjectLabel()));
      h.codes.add(row.docType());
      h.issue |= row.status() != Status.VALID;
    }
    return result;
  }

  /** Filo ayarındaki zorunlu belge türlerinden takvimde olmayanlar (tür sırasıyla). */
  private static List<String> missing(Required required, Held held) {
    return required.of(held.subject, held.id).stream()
        .filter(code -> !held.codes.contains(code))
        .toList();
  }

  /** Silinmemiş dorselerin kimlikleri (dorse zorunlu belge kümesi ayrıdır, Paket 15 K3). */
  @SuppressWarnings("unchecked")
  private Set<UUID> trailerIds() {
    Set<UUID> trailers = new HashSet<>();
    ((List<Object>)
            em.createNativeQuery(
                    "select id from vehicle where kind = 'TRAILER' and deleted = false")
                .getResultList())
        .forEach(id -> trailers.add(uuid(id)));
    return trailers;
  }

  /**
   * Zorunlu belge kodları: araç, dorse (Paket 15 K3, kendi kümesi) ve sürücü; {@code trailers}
   * dorse kimlikleri.
   */
  private record Required(
      Set<String> vehicle, Set<String> trailer, Set<String> driver, Set<UUID> trailers) {
    Set<String> of(Subject subject, UUID id) {
      if (subject == Subject.DRIVER) {
        return driver;
      }
      return trailers.contains(id) ? trailer : vehicle;
    }
  }

  /** Konu türüne göre zorunlu belge kodları (filo ayarı; ayar satırı yoksa boş). */
  private Required requiredDocuments(Set<UUID> trailers) {
    FleetSettings fleet = settings.findById(FleetSettings.SINGLETON_ID).orElse(null);
    return new Required(
        codes(fleet == null ? null : fleet.getRequiredVehicleDocuments()),
        codes(fleet == null ? null : fleet.getRequiredTrailerDocuments()),
        codes(fleet == null ? null : fleet.getRequiredDriverDocuments()),
        trailers);
  }

  private static Set<String> codes(Set<DocumentType> types) {
    Set<String> result = new LinkedHashSet<>();
    if (types != null) {
      types.stream().sorted().forEach(type -> result.add(type.name()));
    }
    return result;
  }

  static String statusText(Status status) {
    return switch (status) {
      case EXPIRED -> "Süresi geçmiş";
      case DUE_SOON -> "Yaklaşıyor";
      case VALID -> "Geçerli";
    };
  }

  /** Sabit belge türlerinin Türkçe adı; bilinmeyen kod olduğu gibi gösterilir. */
  static String label(String code) {
    return switch (code) {
      case "INSPECTION" -> "Muayene";
      case "TRAFFIC_INSURANCE" -> "Trafik sigortası";
      case "KASKO" -> "Kasko";
      case "K_CERTIFICATE" -> "K belgesi";
      case "U_ETT" -> "U-ETT";
      case "EXHAUST" -> "Egzoz";
      case "VEHICLE_ADR" -> "Araç ADR";
      case "LICENSE" -> "Ehliyet";
      case "SRC" -> "SRC";
      case "PSYCHOTECHNIC" -> "Psikoteknik";
      case "DRIVER_ADR" -> "Sürücü ADR";
      case "HEALTH" -> "Sağlık raporu";
      case "CMR_INSURANCE" -> "CMR sigortası";
      default -> code;
    };
  }

  private static boolean matches(DocumentCalendarRowResponse row, String needle) {
    String text =
        row.subjectLabel() + " " + row.docTypeName() + " " + row.docType() + " " + row.number();
    return text.toLowerCase(Locale.ROOT).contains(needle);
  }

  private static DocumentCalendarRowResponse row(
      Subject subject,
      UUID subjectId,
      String subjectLabel,
      String code,
      String name,
      String number,
      Object expires,
      int warningDays,
      LocalDate today) {
    LocalDate expiresOn = ((Date) expires).toLocalDate();
    int daysLeft = (int) ChronoUnit.DAYS.between(today, expiresOn);
    Status status =
        daysLeft < 0 ? Status.EXPIRED : daysLeft <= warningDays ? Status.DUE_SOON : Status.VALID;
    return new DocumentCalendarRowResponse(
        subject, subjectId, subjectLabel, code, name, number, expiresOn, daysLeft, status);
  }

  @SuppressWarnings("unchecked")
  private List<Object[]> fixedDocuments(Filter filter, LocalDate to, BranchFilter branch) {
    Map<String, Object> params = new HashMap<>();
    String clause = window("c.expires_on", filter, to, params);
    clause += scopeClause(filter, branch, "coalesce(v.branch_id, d.branch_id)", params);
    if (filter.subject() != null) {
      clause += " and c.subject_type = :subject";
      params.put("subject", filter.subject().name());
    }
    params.put("openEnded", Date.valueOf(ComplianceDocument.OPEN_ENDED));
    var query =
        em.createNativeQuery(
            """
            select c.subject_type, c.subject_id, c.doc_type, c.number, c.expires_on,
                   case when c.subject_type = 'VEHICLE' then v.plate else d.full_name end
            from (
              select distinct on (subject_type, subject_id, doc_type) *
              from compliance_document
              where deleted = false
              order by subject_type, subject_id, doc_type, expires_on desc
            ) c
              left join vehicle v on c.subject_type = 'VEHICLE' and v.id = c.subject_id
                   and v.deleted = false
              left join driver d on c.subject_type = 'DRIVER' and d.id = c.subject_id
                   and d.deleted = false
              left join branch b on b.id = coalesce(v.branch_id, d.branch_id)
            where (v.id is not null or d.id is not null)
              and c.expires_on < :openEnded %s
            order by c.expires_on, c.subject_id
            """
                .formatted(clause));
    params.forEach(query::setParameter);
    query.setMaxResults(TableDownload.MAX_ROWS + 1);
    return query.getResultList();
  }

  @SuppressWarnings("unchecked")
  private List<Object[]> customDocuments(Filter filter, LocalDate to, BranchFilter branch) {
    if (filter.subject() == Subject.VEHICLE) {
      return List.of();
    }
    Map<String, Object> params = new HashMap<>();
    String clause = window("dd.expires_on", filter, to, params);
    clause += scopeClause(filter, branch, "d.branch_id", params);
    var query =
        em.createNativeQuery(
            """
            select dd.driver_id, t.code, t.name, dd.number, d.full_name, dd.expires_on,
                   t.warning_days
            from (
              select distinct on (driver_id, document_type_id) *
              from driver_document
              where deleted = false and expires_on is not null
              order by driver_id, document_type_id, expires_on desc
            ) dd
              join driver d on d.id = dd.driver_id and d.deleted = false
              join personnel_document_type t on t.id = dd.document_type_id
              left join branch b on b.id = d.branch_id
            where true %s
            order by dd.expires_on, dd.driver_id
            """
                .formatted(clause));
    params.forEach(query::setParameter);
    query.setMaxResults(TableDownload.MAX_ROWS + 1);
    return query.getResultList();
  }

  private static String window(
      String column, Filter filter, LocalDate to, Map<String, Object> params) {
    StringBuilder clause = new StringBuilder(" and " + column + " <= :to");
    params.put("to", Date.valueOf(to));
    if (filter.from() != null) {
      clause.append(" and ").append(column).append(" >= :from");
      params.put("from", Date.valueOf(filter.from()));
    }
    return clause.toString();
  }

  private static String scopeClause(
      Filter filter, BranchFilter branch, String branchColumn, Map<String, Object> params) {
    StringBuilder clause = new StringBuilder();
    if (branch.companyId() != null) {
      clause.append(" and b.company_id = :company");
      params.put("company", branch.companyId());
    }
    if (filter.branchId() != null) {
      clause.append(" and ").append(branchColumn).append(" = :branch");
      params.put("branch", filter.branchId());
    } else if (!branch.allBranches()) {
      clause
          .append(" and (")
          .append(branchColumn)
          .append(" is null or ")
          .append(branchColumn)
          .append(" in (:branches))");
      params.put("branches", branch.branchIds());
    }
    return clause.toString();
  }

  private static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }
}
