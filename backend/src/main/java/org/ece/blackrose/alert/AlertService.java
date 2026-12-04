package org.ece.blackrose.alert;

import java.math.BigDecimal;
import java.text.Collator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.alert.AlertDtos.AlertBadge;
import org.ece.blackrose.alert.AlertDtos.AlertFacet;
import org.ece.blackrose.alert.AlertDtos.AlertFacetValue;
import org.ece.blackrose.alert.AlertDtos.AlertFilter;
import org.ece.blackrose.alert.AlertDtos.AlertGroup;
import org.ece.blackrose.alert.AlertDtos.AlertItem;
import org.ece.blackrose.alert.AlertDtos.AlertListResponse;
import org.ece.blackrose.alert.AlertDtos.AlertSummaryResponse;
import org.ece.blackrose.alert.AlertTypes.AlertCategory;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.alert.AlertTypes.AlertSubjectType;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.FleetSettings;
import org.ece.blackrose.fleet.domain.FleetTypes.DocumentType;
import org.ece.blackrose.fleet.domain.FleetTypes.DriverStatus;
import org.ece.blackrose.fleet.domain.FleetTypes.ReminderType;
import org.ece.blackrose.fleet.domain.FleetTypes.SubjectType;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleStatus;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.FleetSettingsRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.fleet.web.FleetDtos.ReminderResponse;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.ece.blackrose.tenant.TenantContext;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Uyarı merkezi (Paket 15 K4). Uyarı saklanmaz, okundu bilgisi yoktur: her çağrıda sağlayıcılar
 * canlı veriden türetir (kullanıcı kapsamı için kısa önbellek). Kapsam: hizmet dışı araç ve
 * ayrılmış sürücü uyarı üretmez; LIMITED kullanıcıda yalnız izinli iş yerleri ve şubesiz kayıtlar;
 * PERSONEL konulu uyarılar yalnız {@code PERSONNEL_VIEW} ile. Filo hatırlatmaları ({@code
 * /fleet/reminders}, pano) ve günlük özet de buradan okur.
 */
@Service
@Transactional(readOnly = true)
public class AlertService {

  static final String PERSONNEL_PERMISSION = "PERSONNEL_VIEW";

  static final String FACET_SEVERITY = "severity";
  static final String FACET_CATEGORY = "category";
  static final String FACET_SUBJECT_TYPE = "subjectType";
  static final String FACET_BRANCH = "branch";

  private static final Locale TR = Locale.forLanguageTag("tr");
  private static final Collator NAMES = Collator.getInstance(TR);

  /** Seviye, tarih (tarihsiz sonda), konu adı, kod. */
  static final Comparator<AlertItem> ITEM_ORDER =
      Comparator.comparing(AlertItem::severity)
          .thenComparing(AlertItem::dueDate, Comparator.nullsLast(Comparator.naturalOrder()))
          .thenComparing(AlertItem::subjectName, NAMES)
          .thenComparing(AlertItem::code);

  private final List<AlertProvider> providers;
  private final FleetSettingsRepository settings;
  private final VehicleRepository vehicles;
  private final DriverRepository drivers;
  private final BranchScopeService scope;
  private final BranchRepository branches;
  private final TenantClock clock;
  private final AlertCache cache;

  public AlertService(
      List<AlertProvider> providers,
      FleetSettingsRepository settings,
      VehicleRepository vehicles,
      DriverRepository drivers,
      BranchScopeService scope,
      BranchRepository branches,
      TenantClock clock,
      AlertCache cache) {
    this.providers = providers;
    this.settings = settings;
    this.vehicles = vehicles;
    this.drivers = drivers;
    this.scope = scope;
    this.branches = branches;
    this.clock = clock;
    this.cache = cache;
  }

  /**
   * Önbelleksiz tam hesap (tüm kategoriler, tüm konu türleri). Sorgu sayısı araç/sürücü sayısından
   * bağımsızdır.
   *
   * @param window yaklaşan eşiği (gün); {@code null} firma ayarı
   * @param allowed izinli iş yerleri; {@code null} tümü
   */
  public List<AlertItem> compute(LocalDate today, Integer window, Set<UUID> allowed) {
    FleetSettings policy = settings.findById(FleetSettings.SINGLETON_ID).orElseThrow();
    Map<UUID, Vehicle> vehicleById = new HashMap<>();
    for (Vehicle vehicle : vehicles.findAll()) {
      if (vehicle.getStatus() != VehicleStatus.OUT_OF_SERVICE
          && visible(vehicle.getBranchId(), allowed)) {
        vehicleById.put(vehicle.getId(), vehicle);
      }
    }
    Map<UUID, Driver> driverById = new HashMap<>();
    for (Driver driver : drivers.findAll()) {
      if (driver.getStatus() != DriverStatus.LEFT && visible(driver.getBranchId(), allowed)) {
        driverById.put(driver.getId(), driver);
      }
    }
    AlertContext context =
        new AlertContext(
            today,
            window != null ? window : policy.getReminderDays(),
            policy.getCriticalDays(),
            policy,
            vehicleById,
            driverById,
            allowed);
    List<AlertItem> items = new ArrayList<>();
    providers.forEach(provider -> items.addAll(provider.alerts(context)));
    items.sort(ITEM_ORDER);
    return items;
  }

  /** Oturumdaki kullanıcının uyarıları (önbellekli). */
  public List<AlertItem> current() {
    LocalDate today = clock.today();
    Set<UUID> allowed = scope.allowedOrNull();
    boolean personnel = authorities().contains(PERSONNEL_PERMISSION);
    return cache.get(
        TenantContext.currentCode().orElseThrow(),
        today,
        allowed,
        personnel,
        () ->
            compute(today, null, allowed).stream()
                .filter(item -> personnel || item.subjectType() != AlertSubjectType.PERSONNEL)
                .toList());
  }

  public AlertListResponse list(AlertFilter filter) {
    List<AlertItem> items = current().stream().filter(item -> matches(item, filter, "")).toList();
    return new AlertListResponse(group(items), items.size());
  }

  /** Her süzgeç alanı için değer ve uyarı sayısı; sayım o alan dışındaki süzgeçlerle yapılır. */
  public List<AlertFacet> facets(AlertFilter filter) {
    List<AlertItem> items = current();
    List<AlertFacet> facets = new ArrayList<>();
    facets.add(
        enumFacet(FACET_SEVERITY, items, filter, AlertItem::severity, AlertSeverity.values()));
    facets.add(
        enumFacet(FACET_CATEGORY, items, filter, AlertItem::category, AlertCategory.values()));
    facets.add(
        enumFacet(
            FACET_SUBJECT_TYPE, items, filter, AlertItem::subjectType, AlertSubjectType.values()));
    facets.add(branchFacet(items, filter));
    return facets;
  }

  public AlertSummaryResponse summary() {
    Map<AlertSeverity, Long> counts = new EnumMap<>(AlertSeverity.class);
    current().forEach(item -> counts.merge(item.severity(), 1L, Long::sum));
    long overdue = counts.getOrDefault(AlertSeverity.OVERDUE, 0L);
    long critical = counts.getOrDefault(AlertSeverity.CRITICAL, 0L);
    long missing = counts.getOrDefault(AlertSeverity.MISSING, 0L);
    return new AlertSummaryResponse(
        overdue,
        critical,
        missing,
        counts.getOrDefault(AlertSeverity.UPCOMING, 0L),
        // Eksik belge zile girmez: kiracıyla gelen zorunlu personel belgeleri ilk günden her
        // sürücüde eksik çıkar ve sayacı anlamsızlaştırır; eksikler listede ve satır rozetinde.
        overdue + critical);
  }

  /** Verilen konu türlerinde kimlik başına rozet (en kötü seviye, uyarı sayısı, en erken tarih). */
  public Map<UUID, AlertBadge> badges(Set<AlertSubjectType> types) {
    Map<UUID, AlertBadge> badges = new HashMap<>();
    for (AlertItem item : current()) {
      if (types.contains(item.subjectType())) {
        badges.merge(
            item.subjectId(),
            new AlertBadge(item.severity(), 1, item.dueDate()),
            AlertService::combine);
      }
    }
    return badges;
  }

  /**
   * Eski filo hatırlatma biçimi ({@code /fleet/reminders}, pano): yalnız uyum belgesi ve bakım
   * uyarıları, eksik belge hariç; gecikenler önce, sonra tarih. {@code days} verilirse pencere odur
   * ve daha sonraki tarihler (kritik eşik pencereden uzunsa) da dışarıda kalır.
   */
  public List<ReminderResponse> reminders(LocalDate today, Integer days, Set<UUID> allowed) {
    LocalDate until = days == null ? null : today.plusDays(days);
    List<ReminderResponse> reminders = new ArrayList<>();
    for (AlertItem item : compute(today, days, allowed)) {
      if (item.severity() == AlertSeverity.MISSING
          || (until != null && item.dueDate() != null && item.dueDate().isAfter(until))) {
        continue;
      }
      ReminderResponse reminder = toReminder(item);
      if (reminder != null) {
        reminders.add(reminder);
      }
    }
    reminders.sort(
        Comparator.comparing(ReminderResponse::overdue)
            .reversed()
            .thenComparing(
                ReminderResponse::dueDate, Comparator.nullsLast(Comparator.naturalOrder())));
    return reminders;
  }

  /**
   * Günlük özetin kalemleri: tarihli ya da km'li tüm uyarılar (eksik belge e-postaya girmez; anlık
   * takip gecikmesi de girmez).
   */
  public List<AlertItem> digestItems(LocalDate today, Set<UUID> allowed) {
    return compute(today, null, allowed).stream()
        .filter(item -> item.severity() != AlertSeverity.MISSING)
        .filter(item -> item.category() != AlertCategory.TRACKING)
        .toList();
  }

  private static ReminderResponse toReminder(AlertItem item) {
    SubjectType subjectType =
        item.subjectType() == AlertSubjectType.DRIVER ? SubjectType.DRIVER : SubjectType.VEHICLE;
    boolean overdue = item.severity() == AlertSeverity.OVERDUE;
    return switch (item.category()) {
      case VEHICLE_DOCUMENT, DRIVER_DOCUMENT ->
          new ReminderResponse(
              ReminderType.DOCUMENT,
              subjectType,
              item.subjectId(),
              item.subjectName(),
              DocumentType.valueOf(item.code()),
              item.dueDate(),
              null,
              null,
              overdue);
      case MAINTENANCE ->
          MaintenanceAlertProvider.BY_KM.equals(item.code())
              ? new ReminderResponse(
                  ReminderType.MAINTENANCE_KM,
                  subjectType,
                  item.subjectId(),
                  item.subjectName(),
                  null,
                  null,
                  item.dueKm(),
                  currentKm(item),
                  overdue)
              : new ReminderResponse(
                  ReminderType.MAINTENANCE_DATE,
                  subjectType,
                  item.subjectId(),
                  item.subjectName(),
                  null,
                  item.dueDate(),
                  null,
                  null,
                  overdue);
      default -> null;
    };
  }

  static AlertBadge combine(AlertBadge a, AlertBadge b) {
    LocalDate earliest;
    if (a.earliestDue() == null) {
      earliest = b.earliestDue();
    } else if (b.earliestDue() == null || a.earliestDue().isBefore(b.earliestDue())) {
      earliest = a.earliestDue();
    } else {
      earliest = b.earliestDue();
    }
    return new AlertBadge(
        a.worstSeverity().worse(b.worstSeverity()), a.alertCount() + b.alertCount(), earliest);
  }

  /** Konu başına gruplar: en kötü seviye, en erken tarih, ad. */
  static List<AlertGroup> group(List<AlertItem> items) {
    Map<String, List<AlertItem>> bySubject = new LinkedHashMap<>();
    for (AlertItem item : items) {
      bySubject
          .computeIfAbsent(item.subjectType() + ":" + item.subjectId(), key -> new ArrayList<>())
          .add(item);
    }
    List<AlertGroup> groups = new ArrayList<>();
    for (List<AlertItem> own : bySubject.values()) {
      List<AlertItem> sorted = own.stream().sorted(ITEM_ORDER).toList();
      AlertItem first = sorted.get(0);
      groups.add(
          new AlertGroup(
              first.subjectType(),
              first.subjectId(),
              first.subjectName(),
              first.severity(),
              sorted));
    }
    groups.sort(
        Comparator.comparing(AlertGroup::worstSeverity)
            .thenComparing(AlertService::earliest, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(AlertGroup::subjectName, NAMES));
    return groups;
  }

  private static LocalDate earliest(AlertGroup group) {
    return group.items().stream()
        .map(AlertItem::dueDate)
        .filter(date -> date != null)
        .min(Comparator.naturalOrder())
        .orElse(null);
  }

  /** {@code skip}: facet sayımında yok sayılan alan. */
  static boolean matches(AlertItem item, AlertFilter filter, String skip) {
    if (filter == null) {
      return true;
    }
    return (FACET_SEVERITY.equals(skip) || in(filter.severity(), item.severity()))
        && (FACET_CATEGORY.equals(skip) || in(filter.category(), item.category()))
        && (FACET_SUBJECT_TYPE.equals(skip) || in(filter.subjectType(), item.subjectType()))
        && (FACET_BRANCH.equals(skip) || in(filter.branchId(), item.branchId()))
        && text(item, filter.q());
  }

  private static <T> boolean in(List<T> wanted, T value) {
    return wanted == null || wanted.isEmpty() || wanted.contains(value);
  }

  private static boolean text(AlertItem item, String q) {
    if (q == null || q.isBlank()) {
      return true;
    }
    String needle = q.trim().toLowerCase(TR);
    return contains(item.subjectName(), needle)
        || contains(item.code(), needle)
        || contains(item.label(), needle);
  }

  private static boolean contains(String value, String needle) {
    return value != null && value.toLowerCase(TR).contains(needle);
  }

  private static <E extends Enum<E>> AlertFacet enumFacet(
      String field,
      List<AlertItem> items,
      AlertFilter filter,
      Function<AlertItem, E> value,
      E[] order) {
    Map<E, Long> counts =
        items.stream()
            .filter(item -> matches(item, filter, field))
            .collect(Collectors.groupingBy(value, Collectors.counting()));
    List<AlertFacetValue> values = new ArrayList<>();
    for (E option : order) {
      Long count = counts.get(option);
      if (count != null) {
        values.add(new AlertFacetValue(option.name(), option.name(), count));
      }
    }
    return new AlertFacet(field, values, false);
  }

  private AlertFacet branchFacet(List<AlertItem> items, AlertFilter filter) {
    Map<UUID, Long> counts =
        items.stream()
            .filter(item -> item.branchId() != null && matches(item, filter, FACET_BRANCH))
            .collect(Collectors.groupingBy(AlertItem::branchId, Collectors.counting()));
    Map<UUID, String> names = new HashMap<>();
    if (!counts.isEmpty()) {
      for (Branch branch : branches.findAllById(new HashSet<>(counts.keySet()))) {
        names.put(branch.getId(), branch.getName());
      }
    }
    List<AlertFacetValue> values =
        counts.entrySet().stream()
            .map(
                entry ->
                    new AlertFacetValue(
                        entry.getKey().toString(),
                        names.getOrDefault(entry.getKey(), entry.getKey().toString()),
                        entry.getValue()))
            .sorted(Comparator.comparing(AlertFacetValue::label, NAMES))
            .toList();
    return new AlertFacet(FACET_BRANCH, values, false);
  }

  private static boolean visible(UUID branchId, Set<UUID> allowed) {
    return allowed == null || branchId == null || allowed.contains(branchId);
  }

  private static Set<String> authorities() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null) {
      return Set.of();
    }
    return authentication.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .collect(Collectors.toSet());
  }

  /** Km uyarısında güncel km. */
  public static BigDecimal currentKm(AlertItem item) {
    return item.dueKm() == null || item.kmLeft() == null
        ? null
        : item.dueKm().subtract(item.kmLeft());
  }
}
