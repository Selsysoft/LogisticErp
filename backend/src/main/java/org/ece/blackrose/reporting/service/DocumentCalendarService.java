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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.ComplianceDocument;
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

  public DocumentCalendarService(BranchScopeService scope, TenantClock clock) {
    this.scope = scope;
    this.clock = clock;
  }

  public DocumentCalendarResponse calendar(Filter filter) {
    return calendar(filter, false);
  }

  /**
   * {@code includeEmpty}: süzgece uyan (kapsam, tür, arama) ama pencerede satırı olmayan araç ve
   * sürücüler {@code emptySubjects} listesine girer; hiç belgesi olmayan araç çizelgede görünür.
   */
  public DocumentCalendarResponse calendar(Filter filter, boolean includeEmpty) {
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
    int expired = (int) shown.stream().filter(row -> row.status() == Status.EXPIRED).count();
    int dueSoon = (int) shown.stream().filter(row -> row.status() == Status.DUE_SOON).count();
    List<DocumentCalendarEmptySubjectResponse> empty =
        includeEmpty ? emptySubjects(filter, branch, needle, shown) : List.of();
    return new DocumentCalendarResponse(
        filter.from(), to, shown.size(), expired, dueSoon, shown, empty);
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

  /** Dışa aktarım tablosu; en çok {@value TableDownload#MAX_ROWS} satır (fazlası 422). */
  public Table table(Filter filter) {
    DocumentCalendarResponse report = calendar(filter);
    TableDownload.requireWithinLimit(report.rows().size());
    List<List<Object>> rows = new ArrayList<>();
    for (DocumentCalendarRowResponse r : report.rows()) {
      List<Object> line = new ArrayList<>();
      line.add(r.subjectType() == Subject.VEHICLE ? "Araç" : "Sürücü");
      line.add(r.subjectLabel());
      line.add(r.docTypeName());
      line.add(r.number() == null ? "" : r.number());
      line.add(r.expiresOn().toString());
      line.add(Long.valueOf(r.daysLeft()));
      line.add(statusText(r.status()));
      rows.add(line);
    }
    String from = report.from() == null ? "başlangıçsız" : report.from().toString();
    return new Table(
        "Belge takvimi",
        from + " - " + report.to(),
        List.of("Tür", "Araç / Sürücü", "Belge", "Belge no", "Bitiş", "Kalan gün", "Durum"),
        rows);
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
