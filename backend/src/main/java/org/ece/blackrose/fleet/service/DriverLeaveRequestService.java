package org.ece.blackrose.fleet.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceChannel;
import org.ece.blackrose.fleet.domain.DriverLeaveRequest;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveStatus;
import org.ece.blackrose.fleet.domain.DriverLeaveTypes.LeaveType;
import org.ece.blackrose.fleet.repository.DriverLeaveQuery;
import org.ece.blackrose.fleet.repository.DriverLeaveQuery.Criteria;
import org.ece.blackrose.fleet.repository.DriverLeaveQuery.FacetField;
import org.ece.blackrose.fleet.repository.DriverLeaveQuery.FacetRow;
import org.ece.blackrose.fleet.repository.DriverLeaveRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.web.DriverLeaveDtos.LeaveFacet;
import org.ece.blackrose.fleet.web.DriverLeaveDtos.LeaveFacetValue;
import org.ece.blackrose.fleet.web.DriverLeaveDtos.LeaveRequestResponse;
import org.ece.blackrose.fleet.web.DriverLeaveDtos.MyLeaveCreateRequest;
import org.ece.blackrose.fleet.web.DriverLeaveDtos.MyLeaveRequestResponse;
import org.ece.blackrose.fleet.web.DriverLeaveDtos.OfficeLeaveCreateRequest;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.CompanyResolver;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sürücü izin talebi (P4b-B2b, K-4): sürücü (web) ya da ofis (telefon/ofis) talep açar, filo
 * yetkilisi onaylar/reddeder. "İzinde" saklanmaz; bugünü kapsayan onaylı izinden türetilir. Aynı
 * sürücünün açık (SUBMITTED/APPROVED) talepleri kesişemez. Sürücü uçları oturumdaki sürücüye
 * kilitlidir (başkasının kaydı 404, bağsız kullanıcı 403).
 */
@Service
public class DriverLeaveRequestService {

  static final int FACET_LIMIT = 50;
  private static final String DRIVER_KEY = "drv:";
  private static final String CLIENT_INDEX = "driver_leave_request_client_uq";
  private static final UUID NONE = new UUID(0, 0);

  private static final Map<String, String> SORTS =
      Map.of(
          "startDate", "r.start_date",
          "requestedAt", "r.requested_at",
          "status", "r.status",
          "driverName", "lower(d.full_name)");

  /** Ofis listesi süzgeci; boş küme/null = süzgeç yok. {@code from}/{@code to} kesişim. */
  @Schema(name = "DriverLeaveFilter")
  public record Filter(
      String search,
      Collection<LeaveStatus> statuses,
      Collection<UUID> driverIds,
      Collection<UUID> branchIds,
      Collection<LeaveType> types,
      LocalDate from,
      LocalDate to) {}

  private final DriverLeaveRepository requests;
  private final DriverLeaveQuery query;
  private final DriverRepository drivers;
  private final UserAccountRepository users;
  private final BranchRepository branches;
  private final CompanyResolver companyResolver;
  private final BranchScopeService scope;
  private final CurrentDriver currentDriver;
  private final AuditService audit;
  private final TenantClock clock;

  @SuppressWarnings("java:S107")
  public DriverLeaveRequestService(
      DriverLeaveRepository requests,
      DriverLeaveQuery query,
      DriverRepository drivers,
      UserAccountRepository users,
      BranchRepository branches,
      CompanyResolver companyResolver,
      BranchScopeService scope,
      CurrentDriver currentDriver,
      AuditService audit,
      TenantClock clock) {
    this.requests = requests;
    this.query = query;
    this.drivers = drivers;
    this.users = users;
    this.branches = branches;
    this.companyResolver = companyResolver;
    this.scope = scope;
    this.currentDriver = currentDriver;
    this.audit = audit;
    this.clock = clock;
  }

  // --- sürücü

  @Transactional
  public MyLeaveRequestResponse submitMine(MyLeaveCreateRequest request) {
    Driver driver = currentDriver.require();
    String key = request.clientId() == null ? null : DRIVER_KEY + request.clientId().trim();
    if (key != null) {
      DriverLeaveRequest existing = requests.findByClientKey(key).orElse(null);
      if (existing != null) {
        if (!existing.getDriverId().equals(driver.getId())) {
          throw new BusinessException(
              HttpStatus.CONFLICT, "CLIENT_ID_CONFLICT", "İşlem anahtarı başka bir sürücüye ait.");
        }
        return mine(existing);
      }
    }
    return mine(
        insert(
            driver,
            request.leaveType(),
            request.startDate(),
            request.endDate(),
            request.reason(),
            AdvanceChannel.DRIVER_WEB,
            key));
  }

  @Transactional(readOnly = true)
  public List<MyLeaveRequestResponse> myRequests() {
    Driver driver = currentDriver.require();
    return requests
        .findByDriverIdAndDeletedFalseOrderByStartDateDescRequestedAtDesc(driver.getId())
        .stream()
        .map(DriverLeaveRequestService::mine)
        .toList();
  }

  /** Sürücü bekleyen talebini ya da henüz başlamamış onaylı iznini iptal eder. */
  @Transactional
  public MyLeaveRequestResponse cancelMine(UUID id) {
    Driver driver = currentDriver.require();
    DriverLeaveRequest request =
        requests
            .findForUpdate(id)
            .filter(r -> r.getDriverId().equals(driver.getId()))
            .orElseThrow(DriverLeaveRequestService::notFound);
    boolean cancellable =
        request.getStatus() == LeaveStatus.SUBMITTED
            || (request.getStatus() == LeaveStatus.APPROVED
                && request.getStartDate().isAfter(clock.today()));
    if (!cancellable) {
      throw statusInvalid();
    }
    request.cancel();
    audit.record(AuditEvent.DRIVER_LEAVE_CANCELLED, "DRIVER_LEAVE:" + request.getId(), null);
    return mine(request);
  }

  // --- ofis

  @Transactional
  public LeaveRequestResponse createForDriver(UUID driverId, OfficeLeaveCreateRequest request) {
    if (request.channel() != AdvanceChannel.PHONE && request.channel() != AdvanceChannel.OFFICE) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "CHANNEL_INVALID",
          "Ofisten yalnız telefon ya da ofis kanalıyla talep kaydedilir.");
    }
    Driver driver = visibleDriver(driverId);
    return office(
            List.of(
                insert(
                    driver,
                    request.leaveType(),
                    request.startDate(),
                    request.endDate(),
                    request.reason(),
                    request.channel(),
                    null)))
        .get(0);
  }

  @Transactional(readOnly = true)
  public Page<LeaveRequestResponse> list(Filter filter, Pageable pageable) {
    Criteria criteria = criteria(filter);
    List<UUID> ids =
        query.ids(
            criteria, orderBy(pageable.getSort()), pageable.getPageSize(), pageable.getOffset());
    Map<UUID, DriverLeaveRequest> byId =
        requests.findAllById(ids).stream()
            .collect(Collectors.toMap(DriverLeaveRequest::getId, Function.identity()));
    List<DriverLeaveRequest> ordered =
        ids.stream().map(byId::get).filter(Objects::nonNull).toList();
    return new PageImpl<>(office(ordered), pageable, query.count(criteria));
  }

  @Transactional(readOnly = true)
  public List<LeaveFacet> facets(Filter filter, String facet, String q) {
    Criteria criteria = criteria(filter);
    List<FacetField> fields;
    if (facet == null || facet.isBlank()) {
      fields = List.of(FacetField.values());
    } else {
      FacetField field = FacetField.ofKey(facet);
      if (field == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "FACET_INVALID", "Bilinmeyen süzgeç alanı: " + facet);
      }
      fields = List.of(field);
    }
    List<LeaveFacet> result = new ArrayList<>();
    for (FacetField field : fields) {
      List<FacetRow> rows = query.facet(field, criteria, q, FACET_LIMIT + 1);
      boolean truncated = rows.size() > FACET_LIMIT;
      List<FacetRow> kept = truncated ? rows.subList(0, FACET_LIMIT) : rows;
      result.add(
          new LeaveFacet(
              field.key(),
              kept.stream()
                  .map(row -> new LeaveFacetValue(row.value(), row.label(), row.count()))
                  .toList(),
              truncated));
    }
    return result;
  }

  @Transactional(readOnly = true)
  public LeaveRequestResponse get(UUID id) {
    DriverLeaveRequest request =
        requests
            .findById(id)
            .filter(r -> !r.isDeleted())
            .orElseThrow(DriverLeaveRequestService::notFound);
    scope.requireVisible(request.getBranchId());
    return office(List.of(request)).get(0);
  }

  @Transactional(readOnly = true)
  public List<LeaveRequestResponse> forDriver(UUID driverId) {
    Driver driver = visibleDriver(driverId);
    return office(
        requests.findByDriverIdAndDeletedFalseOrderByStartDateDescRequestedAtDesc(driver.getId()));
  }

  /** Onay: yalnız bekleyen talep; aynı sürücünün onaylı izniyle kesişirse 409. */
  @Transactional
  public LeaveRequestResponse approve(UUID id) {
    DriverLeaveRequest request = lockedVisible(id);
    if (request.getStatus() != LeaveStatus.SUBMITTED) {
      throw statusInvalid();
    }
    if (requests.overlaps(
        request.getDriverId(),
        Set.of(LeaveStatus.APPROVED),
        request.getStartDate(),
        request.getEndDate(),
        request.getId())) {
      throw overlap();
    }
    request.approve(currentUserId());
    audit.record(
        AuditEvent.DRIVER_LEAVE_APPROVED,
        "DRIVER_LEAVE:" + request.getId(),
        request.getStartDate() + ".." + request.getEndDate());
    return office(List.of(request)).get(0);
  }

  /** Ret (neden zorunlu): bekleyen ya da onaylı talep. */
  @Transactional
  public LeaveRequestResponse reject(UUID id, String reason) {
    DriverLeaveRequest request = lockedVisible(id);
    if (!LeaveStatus.ACTIVE.contains(request.getStatus())) {
      throw statusInvalid();
    }
    request.reject(currentUserId(), reason.trim());
    audit.record(AuditEvent.DRIVER_LEAVE_REJECTED, "DRIVER_LEAVE:" + request.getId(), null);
    return office(List.of(request)).get(0);
  }

  /** Etap ataması uyarısı: sürücünün {@code [from, to]} ile kesişen onaylı izni var mı. */
  @Transactional(readOnly = true)
  public boolean onApprovedLeave(UUID driverId, LocalDate from, LocalDate to) {
    return requests.overlaps(driverId, Set.of(LeaveStatus.APPROVED), from, to, NONE);
  }

  // --- iç

  private DriverLeaveRequest insert(
      Driver driver,
      LeaveType type,
      LocalDate start,
      LocalDate end,
      String reason,
      AdvanceChannel channel,
      String key) {
    if (end.isBefore(start)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "LEAVE_DATES_INVALID",
          "İzin bitiş tarihi başlangıçtan önce olamaz.");
    }
    // Sürücü satırı kilitlenir: eşzamanlı iki talep çakışma kuralını birlikte geçemez.
    drivers.findForUpdate(driver.getId());
    if (requests.overlaps(driver.getId(), LeaveStatus.ACTIVE, start, end, NONE)) {
      throw overlap();
    }
    DriverLeaveRequest request =
        new DriverLeaveRequest(
            driver,
            companyResolver.companyOf(driver.getBranchId()),
            type,
            start,
            end,
            blankToNull(reason),
            channel,
            key,
            currentUserId());
    try {
      return requests.saveAndFlush(request);
    } catch (DataIntegrityViolationException ex) {
      if (String.valueOf(ex.getMostSpecificCause().getMessage()).contains(CLIENT_INDEX)) {
        throw new BusinessException(
            HttpStatus.CONFLICT,
            "IDEMPOTENCY_IN_PROGRESS",
            "İstek işleniyor; lütfen tekrar deneyin.");
      }
      throw ex;
    }
  }

  private Driver visibleDriver(UUID driverId) {
    Driver driver =
        drivers
            .findById(driverId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "DRIVER_NOT_FOUND", "Sürücü bulunamadı."));
    scope.requireVisible(driver.getBranchId());
    return driver;
  }

  private DriverLeaveRequest lockedVisible(UUID id) {
    DriverLeaveRequest request =
        requests.findForUpdate(id).orElseThrow(DriverLeaveRequestService::notFound);
    scope.requireVisible(request.getBranchId());
    return request;
  }

  private Criteria criteria(Filter filter) {
    return new Criteria(
        scope.allowedOrNull(),
        filter.search() == null || filter.search().isBlank()
            ? null
            : filter.search().trim().toLowerCase(),
        filter.statuses() == null ? null : filter.statuses().stream().map(Enum::name).toList(),
        filter.driverIds(),
        filter.branchIds(),
        filter.types() == null ? null : filter.types().stream().map(Enum::name).toList(),
        filter.from(),
        filter.to());
  }

  private static String orderBy(Sort sort) {
    if (sort == null || sort.isUnsorted()) {
      return "r.start_date desc";
    }
    List<String> parts = new ArrayList<>();
    for (Sort.Order order : sort) {
      String column = SORTS.get(order.getProperty());
      if (column == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "SORT_INVALID", "Bu alana göre sıralanamaz.");
      }
      parts.add(column + (order.isAscending() ? " asc" : " desc"));
    }
    return String.join(", ", parts);
  }

  private static MyLeaveRequestResponse mine(DriverLeaveRequest r) {
    return new MyLeaveRequestResponse(
        r.getId(),
        r.getLeaveType(),
        r.getStartDate(),
        r.getEndDate(),
        r.getDays(),
        r.getReason(),
        r.getStatus(),
        r.getRejectReason(),
        r.getChannel(),
        r.getRequestedAt(),
        r.getDecidedAt());
  }

  private List<LeaveRequestResponse> office(List<DriverLeaveRequest> rows) {
    Set<UUID> userIds = new HashSet<>();
    rows.forEach(
        r -> {
          userIds.add(r.getRequestedByUserId());
          userIds.add(r.getDecidedByUserId());
        });
    Map<UUID, String> names = names(userIds);
    Map<UUID, Driver> driverById =
        drivers
            .findAllById(rows.stream().map(DriverLeaveRequest::getDriverId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Driver::getId, Function.identity()));
    Map<UUID, String> branchNames =
        branches
            .findAllById(rows.stream().map(DriverLeaveRequest::getBranchId).distinct().toList())
            .stream()
            .collect(Collectors.toMap(Branch::getId, Branch::getName));
    return rows.stream()
        .map(
            r -> {
              Driver driver = driverById.get(r.getDriverId());
              return new LeaveRequestResponse(
                  r.getId(),
                  r.getDriverId(),
                  driver == null ? null : driver.getCode(),
                  driver == null ? null : driver.getFullName(),
                  r.getCompanyId(),
                  r.getBranchId(),
                  branchNames.get(r.getBranchId()),
                  r.getLeaveType(),
                  r.getStartDate(),
                  r.getEndDate(),
                  r.getDays(),
                  r.getReason(),
                  r.getStatus(),
                  r.getRejectReason(),
                  r.getChannel(),
                  r.getRequestedAt(),
                  names.get(r.getRequestedByUserId()),
                  r.getDecidedAt(),
                  names.get(r.getDecidedByUserId()));
            })
        .toList();
  }

  private Map<UUID, String> names(Collection<UUID> ids) {
    List<UUID> wanted = ids.stream().filter(Objects::nonNull).distinct().toList();
    Map<UUID, String> result = new HashMap<>();
    if (!wanted.isEmpty()) {
      for (UserAccount user : users.findAllById(wanted)) {
        result.put(user.getId(), user.getFullName());
      }
    }
    return result;
  }

  private static UUID currentUserId() {
    return AuthenticatedUser.require().id();
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private static BusinessException overlap() {
    return new BusinessException(
        HttpStatus.CONFLICT, "LEAVE_OVERLAP", "Bu tarihlerle kesişen başka bir izin talebi var.");
  }

  private static BusinessException statusInvalid() {
    return new BusinessException(
        HttpStatus.CONFLICT, "LEAVE_STATUS_INVALID", "Talep bu işlem için uygun durumda değil.");
  }

  private static BusinessException notFound() {
    return new BusinessException(
        HttpStatus.NOT_FOUND, "LEAVE_REQUEST_NOT_FOUND", "İzin talebi bulunamadı.");
  }
}
