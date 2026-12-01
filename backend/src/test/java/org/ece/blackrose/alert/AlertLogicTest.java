package org.ece.blackrose.alert;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.ece.blackrose.alert.AlertContext.Subject;
import org.ece.blackrose.alert.AlertDtos.AlertBadge;
import org.ece.blackrose.alert.AlertDtos.AlertFilter;
import org.ece.blackrose.alert.AlertDtos.AlertGroup;
import org.ece.blackrose.alert.AlertDtos.AlertItem;
import org.ece.blackrose.alert.AlertTypes.AlertCategory;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.alert.AlertTypes.AlertSubjectType;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/** Uyarı seviyeleri, gruplama, süzgeç, rozet, önbellek ve "soruna göre" sıralama (Paket 15 K4). */
class AlertLogicTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

  private static AlertContext context(int window, int critical) {
    return new AlertContext(TODAY, window, critical, null, Map.of(), Map.of(), null);
  }

  @Test
  void seviyeTarihEsiklerineGoreBelirlenir() {
    AlertContext context = context(30, 7);
    assertThat(context.byDate(null)).isNull();
    assertThat(context.byDate(TODAY.minusDays(1))).isEqualTo(AlertSeverity.OVERDUE);
    assertThat(context.byDate(TODAY)).isEqualTo(AlertSeverity.CRITICAL);
    assertThat(context.byDate(TODAY.plusDays(7))).isEqualTo(AlertSeverity.CRITICAL);
    assertThat(context.byDate(TODAY.plusDays(8))).isEqualTo(AlertSeverity.UPCOMING);
    assertThat(context.byDate(TODAY.plusDays(30))).isEqualTo(AlertSeverity.UPCOMING);
    assertThat(context.byDate(TODAY.plusDays(31))).isNull();
    // Kritik eşik değişince aynı tarih kritik olur.
    assertThat(context(30, 10).byDate(TODAY.plusDays(8))).isEqualTo(AlertSeverity.CRITICAL);
  }

  @Test
  void seviyeKalanKmyeGoreBelirlenir() {
    assertThat(AlertContext.byKm(null)).isNull();
    assertThat(AlertContext.byKm(BigDecimal.ZERO)).isEqualTo(AlertSeverity.OVERDUE);
    assertThat(AlertContext.byKm(new BigDecimal("-10"))).isEqualTo(AlertSeverity.OVERDUE);
    assertThat(AlertContext.byKm(new BigDecimal("1000"))).isEqualTo(AlertSeverity.CRITICAL);
    assertThat(AlertContext.byKm(new BigDecimal("1001"))).isEqualTo(AlertSeverity.UPCOMING);
    assertThat(AlertContext.byKm(new BigDecimal("5000"))).isEqualTo(AlertSeverity.UPCOMING);
    assertThat(AlertContext.byKm(new BigDecimal("5001"))).isNull();
  }

  @Test
  void kapsamSubesizKaydiHerZamanGosterir() {
    UUID allowed = UUID.randomUUID();
    AlertContext limited =
        new AlertContext(TODAY, 30, 7, null, Map.of(), Map.of(), Set.of(allowed));
    assertThat(limited.visible(allowed)).isTrue();
    assertThat(limited.visible(null)).isTrue();
    assertThat(limited.visible(UUID.randomUUID())).isFalse();
    assertThat(context(30, 7).visible(UUID.randomUUID())).isTrue();
  }

  @Test
  void seviyeSirasiVeRozet() {
    assertThat(AlertSeverity.MISSING.worse(AlertSeverity.OVERDUE)).isEqualTo(AlertSeverity.MISSING);
    assertThat(AlertSeverity.UPCOMING.worse(AlertSeverity.CRITICAL))
        .isEqualTo(AlertSeverity.CRITICAL);
    assertThat(AlertSeverity.UPCOMING.worse(null)).isEqualTo(AlertSeverity.UPCOMING);
    assertThat(AlertSeverity.UPCOMING.badge()).isFalse();
    assertThat(AlertSeverity.MISSING.badge()).isTrue();

    AlertBadge a = new AlertBadge(AlertSeverity.UPCOMING, 1, TODAY.plusDays(9));
    AlertBadge b = new AlertBadge(AlertSeverity.OVERDUE, 2, TODAY.minusDays(1));
    AlertBadge none = new AlertBadge(AlertSeverity.MISSING, 1, null);
    assertThat(AlertService.combine(a, b))
        .isEqualTo(new AlertBadge(AlertSeverity.OVERDUE, 3, TODAY.minusDays(1)));
    assertThat(AlertService.combine(b, a).earliestDue()).isEqualTo(TODAY.minusDays(1));
    assertThat(AlertService.combine(none, a))
        .isEqualTo(new AlertBadge(AlertSeverity.MISSING, 2, TODAY.plusDays(9)));
    assertThat(AlertService.combine(a, none).earliestDue()).isEqualTo(TODAY.plusDays(9));
  }

  @Test
  void gruplarEnKotuSeviyeEnErkenTarihVeAdaGoreSiralanir() {
    AlertContext context = context(30, 7);
    Subject zeta = new Subject(AlertSubjectType.VEHICLE, UUID.randomUUID(), "34ZZ01", null);
    Subject alfa = new Subject(AlertSubjectType.VEHICLE, UUID.randomUUID(), "34AA01", null);
    Subject trailer = new Subject(AlertSubjectType.TRAILER, UUID.randomUUID(), "34DR01", null);
    Subject driver = new Subject(AlertSubjectType.DRIVER, UUID.randomUUID(), "Çelik", null);
    List<AlertItem> items = new ArrayList<>();
    items.add(doc(context, AlertSeverity.UPCOMING, zeta, "KASKO", 20));
    items.add(doc(context, AlertSeverity.OVERDUE, zeta, "INSPECTION", -3));
    items.add(doc(context, AlertSeverity.OVERDUE, alfa, "INSPECTION", -1));
    items.add(
        AlertContext.undated(
            AlertCategory.VEHICLE_DOCUMENT,
            AlertSeverity.MISSING,
            trailer,
            "CMR_INSURANCE",
            null,
            null,
            null));
    items.add(
        AlertContext.undated(
            AlertCategory.MAINTENANCE,
            AlertSeverity.CRITICAL,
            driver,
            "MAINTENANCE_KM",
            null,
            new BigDecimal("100000"),
            new BigDecimal("500")));

    List<AlertGroup> groups = AlertService.group(items);

    assertThat(groups)
        .extracting(AlertGroup::subjectName)
        .containsExactly("34DR01", "34ZZ01", "34AA01", "Çelik");
    AlertGroup first = groups.get(1);
    assertThat(first.worstSeverity()).isEqualTo(AlertSeverity.OVERDUE);
    assertThat(first.items()).extracting(AlertItem::code).containsExactly("INSPECTION", "KASKO");
    assertThat(first.items().get(0).key())
        .isEqualTo("VEHICLE_DOCUMENT:" + zeta.id() + ":INSPECTION");
    assertThat(first.items().get(0).daysLeft()).isEqualTo(-3);
    assertThat(AlertService.currentKm(groups.get(3).items().get(0))).isEqualByComparingTo("99500");
    assertThat(AlertService.currentKm(first.items().get(0))).isNull();
  }

  @Test
  void suzgecAlanlariVeMetinAramasi() {
    AlertContext context = context(30, 7);
    UUID branch = UUID.randomUUID();
    Subject subject =
        new Subject(AlertSubjectType.DRIVER, UUID.randomUUID(), "İsmail Işık", branch);
    AlertItem item =
        context.dated(
            AlertCategory.PERSONNEL_DOCUMENT,
            AlertSeverity.CRITICAL,
            subject,
            "HIJYEN",
            "Hijyen belgesi",
            TODAY.plusDays(2));

    assertThat(AlertService.matches(item, null, "")).isTrue();
    assertThat(AlertService.matches(item, filter(null, null, null, null, "  "), "")).isTrue();
    assertThat(AlertService.matches(item, filter(null, null, null, null, "IŞIK"), "")).isTrue();
    assertThat(AlertService.matches(item, filter(null, null, null, null, "hijyen"), "")).isTrue();
    assertThat(AlertService.matches(item, filter(null, null, null, null, "yok"), "")).isFalse();
    AlertFilter overdueOnly = filter(List.of(AlertSeverity.OVERDUE), null, null, null, null);
    assertThat(AlertService.matches(item, overdueOnly, "")).isFalse();
    assertThat(AlertService.matches(item, overdueOnly, AlertService.FACET_SEVERITY)).isTrue();
    AlertFilter otherCategory = filter(null, List.of(AlertCategory.MAINTENANCE), null, null, null);
    assertThat(AlertService.matches(item, otherCategory, "")).isFalse();
    assertThat(AlertService.matches(item, otherCategory, AlertService.FACET_CATEGORY)).isTrue();
    AlertFilter vehicles = filter(null, null, List.of(AlertSubjectType.VEHICLE), null, null);
    assertThat(AlertService.matches(item, vehicles, "")).isFalse();
    assertThat(AlertService.matches(item, vehicles, AlertService.FACET_SUBJECT_TYPE)).isTrue();
    AlertFilter otherBranch = filter(null, null, null, List.of(UUID.randomUUID()), null);
    assertThat(AlertService.matches(item, otherBranch, "")).isFalse();
    assertThat(AlertService.matches(item, otherBranch, AlertService.FACET_BRANCH)).isTrue();
    assertThat(AlertService.matches(item, filter(null, null, null, List.of(branch), null), ""))
        .isTrue();
  }

  @Test
  void onbellekAyniKapsamdaTekHesapYapar() {
    AlertCache cache = new AlertCache(Duration.ofSeconds(60));
    AtomicInteger loads = new AtomicInteger();
    UUID b1 = UUID.randomUUID();
    UUID b2 = UUID.randomUUID();
    cache.get("t", TODAY, null, false, () -> load(loads));
    cache.get("t", TODAY, null, false, () -> load(loads));
    assertThat(loads).hasValue(1);
    cache.get("t", TODAY, List.of(b1, b2), false, () -> load(loads));
    cache.get("t", TODAY, List.of(b2, b1), false, () -> load(loads));
    assertThat(loads).hasValue(2);
    cache.get("t", TODAY, null, true, () -> load(loads));
    cache.get("u", TODAY, null, false, () -> load(loads));
    cache.get("t", TODAY.plusDays(1), null, false, () -> load(loads));
    assertThat(loads).hasValue(5);

    AlertCache off = new AlertCache(Duration.ZERO);
    off.get("t", TODAY, null, false, () -> load(loads));
    off.get("t", TODAY, null, false, () -> load(loads));
    assertThat(loads).hasValue(7);
  }

  @Test
  void soruneGoreSiralamaSonraSayfalar() {
    UUID a = UUID.randomUUID();
    UUID b = UUID.randomUUID();
    UUID c = UUID.randomUUID();
    UUID d = UUID.randomUUID();
    Map<UUID, String> names = Map.of(a, "A", b, "B", c, "C", d, "D");
    Map<UUID, AlertBadge> badges =
        Map.of(
            c, new AlertBadge(AlertSeverity.UPCOMING, 1, TODAY.plusDays(20)),
            d, new AlertBadge(AlertSeverity.OVERDUE, 2, TODAY.minusDays(1)),
            b, new AlertBadge(AlertSeverity.UPCOMING, 1, TODAY.plusDays(10)));
    List<UUID> all = List.of(a, b, c, d);

    assertThat(IssueOrder.requested(PageRequest.of(0, 2, Sort.by("issue")))).isTrue();
    assertThat(IssueOrder.requested(PageRequest.of(0, 2, Sort.by("plate")))).isFalse();
    assertThat(IssueOrder.requested(org.springframework.data.domain.Pageable.unpaged())).isFalse();
    assertThat(IssueOrder.all("plate").getPageSize()).isEqualTo(Integer.MAX_VALUE);

    Page<UUID> first =
        IssueOrder.page(all, id -> id, names::get, badges, PageRequest.of(0, 2, Sort.by("issue")));
    assertThat(first.getContent()).containsExactly(d, b);
    assertThat(first.getTotalElements()).isEqualTo(4);
    Page<UUID> second =
        IssueOrder.page(all, id -> id, names::get, badges, PageRequest.of(1, 2, Sort.by("issue")));
    assertThat(second.getContent()).containsExactly(c, a);
    Page<UUID> beyond = IssueOrder.page(all, id -> id, names::get, badges, PageRequest.of(5, 2));
    assertThat(beyond.getContent()).isEmpty();
  }

  private static List<AlertItem> load(AtomicInteger loads) {
    loads.incrementAndGet();
    return List.of();
  }

  private static AlertItem doc(
      AlertContext context, AlertSeverity severity, Subject subject, String code, int days) {
    return context.dated(
        AlertCategory.VEHICLE_DOCUMENT, severity, subject, code, null, TODAY.plusDays(days));
  }

  private static AlertFilter filter(
      List<AlertSeverity> severity,
      List<AlertCategory> category,
      List<AlertSubjectType> subjectType,
      List<UUID> branchId,
      String q) {
    return new AlertFilter(severity, category, subjectType, branchId, q);
  }
}
