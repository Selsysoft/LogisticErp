package org.ece.blackrose.common.completeness;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.ece.blackrose.common.ListFilters;
import org.ece.blackrose.common.completeness.CompletenessTypes.MissingItem;
import org.ece.blackrose.common.completeness.CompletenessTypes.Severity;
import org.ece.blackrose.common.completeness.CompletenessTypes.Status;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.BranchFilter;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Eksik durum çatısı (P5-B5, DA 1.10/1.12/R.68/R.17). Durum saklanmaz: liste sayfasının kimlikleri
 * için kural başına bir sütunla tek sorguda türetilir (N+1 yok). Kurallar kodda ({@link
 * CompletenessRules}); firma ayarı yalnız açar/kapatır. Hiçbir kural işlemi engellemez.
 */
@Service
public class CompletenessService {

  /** Raporda varlık türü başına en çok bu kadar satır döner. */
  public static final int REPORT_LIMIT = 500;

  /** Ayar ekranı satırı: kural, ciddiyet, ad, firma ayarı ve varsayılan. */
  @Schema(name = "CompletenessRuleSettingResponse")
  public record RuleSetting(
      String code,
      Subject subject,
      Severity severity,
      String label,
      boolean enabled,
      boolean defaultEnabled) {}

  /** Ayar değişikliği: kural kodu ve açık/kapalı. */
  @Schema(name = "CompletenessRuleToggle")
  public record RuleToggle(String code, boolean enabled) {}

  /** Rapor satırı: kayıt kimliği, görünen adı ve eksikleri. */
  @Schema(name = "CompletenessReportRow")
  public record ReportRow(UUID id, String name, List<MissingItem> missing) {}

  /**
   * Rapor grubu: varlık türü, eksikli kayıt sayısı, satırlar ({@code truncated} = sınır aşıldı).
   */
  @Schema(name = "CompletenessReportGroup")
  public record ReportGroup(Subject subject, long total, List<ReportRow> rows, boolean truncated) {}

  private final CompletenessRuleSettingRepository settings;
  private final BranchScopeService scope;
  private final TenantClock clock;
  private final AuditService audit;

  @PersistenceContext private EntityManager entityManager;

  public CompletenessService(
      CompletenessRuleSettingRepository settings,
      BranchScopeService scope,
      TenantClock clock,
      AuditService audit) {
    this.settings = settings;
    this.scope = scope;
    this.clock = clock;
    this.audit = audit;
  }

  /** Varlık türünün firma ayarına göre açık kuralları (kayıt sırasıyla). */
  @Transactional(readOnly = true)
  public List<CompletenessRule> enabledRules(Subject subject) {
    Map<String, Boolean> overrides = overrides();
    return CompletenessRules.of(subject).stream()
        .filter(rule -> overrides.getOrDefault(rule.code(), rule.defaultEnabled()))
        .toList();
  }

  /**
   * Liste sorgusunun eksik süzgeci. Bilinmeyen ya da başka varlık türünün kodu 400 {@code
   * COMPLETENESS_CODE_INVALID}; kapalı kural seçilirse hiçbir kayıt tutmaz.
   */
  @Transactional(readOnly = true)
  public CompletenessCriteria criteria(Subject subject, Status status, Collection<String> codes) {
    Set<String> selected = ListFilters.all(codes) ? Set.of() : Set.copyOf(codes);
    for (String code : selected) {
      if (CompletenessRules.byCode(code).filter(rule -> rule.subject() == subject).isEmpty()) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "COMPLETENESS_CODE_INVALID", "Bilinmeyen eksik türü: " + code);
      }
    }
    return new CompletenessCriteria(enabledRules(subject), status, selected, clock.today());
  }

  /**
   * Verilen kayıtların eksikleri; tek sorgu (kural başına bir boolean sütun). Eksiği olmayan ya da
   * bulunamayan kayıt sonuçta boş liste ile yer alır.
   */
  @Transactional(readOnly = true)
  public Map<UUID, List<MissingItem>> missing(Subject subject, Collection<UUID> ids) {
    Map<UUID, List<MissingItem>> result = new HashMap<>();
    if (ids == null || ids.isEmpty()) {
      return result;
    }
    ids.forEach(id -> result.put(id, List.of()));
    List<CompletenessRule> rules = enabledRules(subject);
    if (rules.isEmpty()) {
      return result;
    }
    String alias = subject.alias();
    StringBuilder sql = new StringBuilder("select ").append(alias).append(".id");
    rules.forEach(rule -> sql.append(", ").append(rule.sql()));
    sql.append(" from ")
        .append(subject.table())
        .append(' ')
        .append(alias)
        .append(" where ")
        .append(alias)
        .append(".id in (:cplIds)");
    Query query = entityManager.createNativeQuery(sql.toString());
    query.setParameter("cplIds", List.copyOf(ids));
    bindToday(query, rules);
    for (Object row : query.getResultList()) {
      Object[] columns = (Object[]) row;
      result.put(uuid(columns[0]), items(rules, columns, 1));
    }
    return result;
  }

  /**
   * Eksikler raporu: varlık türüne göre gruplu, eksiği olan kayıtlar (ada göre, tür başına en çok
   * {@value #REPORT_LIMIT}). {@code subjects} boşsa tüm türler; {@code codes} verilirse yalnız o
   * kurallar; {@code search} adda harf duyarsız arar. İş yeri kapsamı uygulanır.
   */
  @Transactional(readOnly = true)
  public List<ReportGroup> report(
      Collection<Subject> subjects, Collection<String> codes, String search) {
    Set<Subject> wanted =
        ListFilters.all(subjects) ? EnumSet.allOf(Subject.class) : EnumSet.copyOf(subjects);
    Set<String> selected = ListFilters.all(codes) ? Set.of() : Set.copyOf(codes);
    for (String code : selected) {
      if (CompletenessRules.byCode(code).isEmpty()) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "COMPLETENESS_CODE_INVALID", "Bilinmeyen eksik türü: " + code);
      }
    }
    String term = ListFilters.likeTerm(search);
    Set<UUID> allowed = scope.allowedOrNull();
    Map<String, Boolean> overrides = overrides();
    List<ReportGroup> groups = new ArrayList<>();
    for (Subject subject : Subject.values()) {
      if (!wanted.contains(subject)) {
        continue;
      }
      List<CompletenessRule> rules =
          CompletenessRules.of(subject).stream()
              .filter(rule -> overrides.getOrDefault(rule.code(), rule.defaultEnabled()))
              .filter(rule -> selected.isEmpty() || selected.contains(rule.code()))
              .toList();
      if (!rules.isEmpty()) {
        groups.add(reportGroup(subject, rules, term, allowed));
      }
    }
    return groups;
  }

  private ReportGroup reportGroup(
      Subject subject, List<CompletenessRule> rules, String term, Set<UUID> allowed) {
    String alias = subject.alias();
    StringBuilder sql =
        new StringBuilder("select ")
            .append(alias)
            .append(".id, ")
            .append(subject.nameExpression())
            .append(", count(*) over ()");
    rules.forEach(rule -> sql.append(", ").append(rule.sql()));
    sql.append(" from ").append(subject.table()).append(' ').append(alias).append(" where (");
    sql.append(rules.stream().map(CompletenessRule::sql).collect(Collectors.joining(" or ")));
    sql.append(')');
    if (allowed != null) {
      String column = subject.branchColumn();
      sql.append(" and (")
          .append(column)
          .append(" in (:cplBranches)")
          .append(subject.branchOptional() ? " or " + column + " is null" : "")
          .append(')');
    }
    if (!term.isEmpty()) {
      sql.append(" and lower(")
          .append(subject.nameExpression())
          .append(") like :cplSearch escape '\\'");
    }
    sql.append(" order by 2, 1 limit :cplLimit");
    Query query = entityManager.createNativeQuery(sql.toString());
    if (allowed != null) {
      query.setParameter(
          "cplBranches", allowed.isEmpty() ? List.of(BranchFilter.NONE) : List.copyOf(allowed));
    }
    if (!term.isEmpty()) {
      query.setParameter("cplSearch", term);
    }
    query.setParameter("cplLimit", REPORT_LIMIT + 1);
    bindToday(query, rules);
    List<ReportRow> rows = new ArrayList<>();
    long total = 0;
    for (Object row : query.getResultList()) {
      Object[] columns = (Object[]) row;
      total = ((Number) columns[2]).longValue();
      rows.add(new ReportRow(uuid(columns[0]), (String) columns[1], items(rules, columns, 3)));
    }
    boolean truncated = rows.size() > REPORT_LIMIT;
    return new ReportGroup(
        subject, total, truncated ? rows.subList(0, REPORT_LIMIT) : rows, truncated);
  }

  /** Tüm kurallar, firma ayarı ve varsayılanıyla. */
  @Transactional(readOnly = true)
  public List<RuleSetting> settings() {
    Map<String, Boolean> overrides = overrides();
    return CompletenessRules.ALL.stream()
        .map(
            rule ->
                new RuleSetting(
                    rule.code(),
                    rule.subject(),
                    rule.severity(),
                    rule.label(),
                    overrides.getOrDefault(rule.code(), rule.defaultEnabled()),
                    rule.defaultEnabled()))
        .toList();
  }

  /**
   * Kuralları açar/kapatır; bilinmeyen kod 422 {@code COMPLETENESS_RULE_UNKNOWN}. Değişen kurallar
   * denetim olayına yazılır ({@code COMPLETENESS_RULES_UPDATED}).
   */
  @Transactional
  public List<RuleSetting> update(List<RuleToggle> toggles) {
    for (RuleToggle toggle : toggles) {
      if (CompletenessRules.byCode(toggle.code()).isEmpty()) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "COMPLETENESS_RULE_UNKNOWN",
            "Bilinmeyen eksik kuralı: " + toggle.code());
      }
    }
    Map<String, CompletenessRuleSetting> existing =
        settings.findAll().stream()
            .collect(
                Collectors.toMap(
                    CompletenessRuleSetting::getRuleCode, s -> s, (a, b) -> a, LinkedHashMap::new));
    List<String> changes = new ArrayList<>();
    for (RuleToggle toggle : toggles) {
      CompletenessRule rule = CompletenessRules.byCode(toggle.code()).orElseThrow();
      CompletenessRuleSetting setting = existing.get(rule.code());
      boolean current = setting == null ? rule.defaultEnabled() : setting.isEnabled();
      if (current == toggle.enabled()) {
        continue;
      }
      if (setting == null) {
        setting = new CompletenessRuleSetting(rule.code(), toggle.enabled());
        existing.put(rule.code(), setting);
      } else {
        setting.setEnabled(toggle.enabled());
      }
      settings.save(setting);
      changes.add(rule.code() + ": " + (toggle.enabled() ? "açık" : "kapalı"));
    }
    if (!changes.isEmpty()) {
      audit.record(
          AuditEvent.COMPLETENESS_RULES_UPDATED, "COMPLETENESS_RULES", String.join(", ", changes));
    }
    return settings();
  }

  private Map<String, Boolean> overrides() {
    Map<String, Boolean> result = new HashMap<>();
    settings.findAll().forEach(s -> result.put(s.getRuleCode(), s.isEnabled()));
    return result;
  }

  private void bindToday(Query query, List<CompletenessRule> rules) {
    if (rules.stream().anyMatch(CompletenessRule::usesToday)) {
      query.setParameter(CompletenessRule.TODAY_PARAM, clock.today());
    }
  }

  private static List<MissingItem> items(
      List<CompletenessRule> rules, Object[] columns, int offset) {
    List<MissingItem> items = new ArrayList<>();
    for (int i = 0; i < rules.size(); i++) {
      if (Boolean.TRUE.equals(columns[offset + i])) {
        CompletenessRule rule = rules.get(i);
        items.add(new MissingItem(rule.code(), rule.severity()));
      }
    }
    return items;
  }

  private static UUID uuid(Object value) {
    return value instanceof UUID id ? id : UUID.fromString(value.toString());
  }
}
