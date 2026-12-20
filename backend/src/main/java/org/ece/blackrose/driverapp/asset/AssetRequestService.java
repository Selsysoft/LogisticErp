package org.ece.blackrose.driverapp.asset;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.common.security.FinancialMask;
import org.ece.blackrose.driverapp.chat.DriverMessage.ContextType;
import org.ece.blackrose.driverapp.chat.DriverMessage.Kind;
import org.ece.blackrose.driverapp.chat.DriverMessageService;
import org.ece.blackrose.files.FileService;
import org.ece.blackrose.fleet.asset.AssetDtos.CloseAssignmentRequest;
import org.ece.blackrose.fleet.asset.AssetRepositories.FleetAssetAssignmentRepository;
import org.ece.blackrose.fleet.asset.AssetRepositories.FleetAssetRepository;
import org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus;
import org.ece.blackrose.fleet.asset.FleetAsset;
import org.ece.blackrose.fleet.asset.FleetAssetAssignment;
import org.ece.blackrose.fleet.asset.FleetAssetService;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.service.CurrentDriver;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.notification.push.AppNotification;
import org.ece.blackrose.notification.push.AppNotifier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Zimmet teslim onayı ve şoför talepleri (sofor.md §14, SFR-F07). Şoför yalnız kendi zimmetinde
 * işlem yapar; talep zimmeti değiştirmez. Ofis kesinti teklif eder (şoföre gösterilir), onay mevcut
 * kapanış akışını ({@link FleetAssetService#close}) çalıştırır: kesinti yalnız kayıp/hurdada ve
 * cariye yazımı aynı kurallarla. Her adım şoförün konuşmasına bağlamlı sistem mesajı düşer.
 */
@Service
public class AssetRequestService {

  /** Teslim ve talep dosyaları zimmetin belgeleri arasında görünür (ofis: FLEET_VIEW). */
  static final String FILE_OWNER = "ASSET_ASSIGNMENT";

  static final int MAX_FILE = 10 * 1024 * 1024;

  public interface AssetRequestRepository extends JpaRepository<AssetRequest, UUID> {
    Optional<AssetRequest> findByClientId(UUID clientId);

    boolean existsByAssignmentIdAndStatusIn(UUID assignmentId, Collection<AssetRequest.Status> s);

    List<AssetRequest> findByDriverIdOrderByCreatedAtDesc(UUID driverId);

    List<AssetRequest> findByStatusInOrderByCreatedAtAsc(Collection<AssetRequest.Status> s);

    List<AssetRequest> findTop200ByOrderByCreatedAtDesc();

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from AssetRequest r where r.id = :id")
    Optional<AssetRequest> findForUpdate(@Param("id") UUID id);
  }

  /** Şoförün ve ofisin gördüğü talep. Ofiste kesinti FINANCIAL_VIEW yoksa null. */
  @io.swagger.v3.oas.annotations.media.Schema(name = "AssetRequestResponse")
  public record AssetRequestResponse(
      UUID id,
      UUID assignmentId,
      String assetName,
      UUID driverId,
      String driverName,
      AssetRequest.Kind kind,
      String note,
      UUID fileId,
      AssetRequest.Status status,
      Money deduction,
      boolean chargeDriver,
      AssignmentStatus outcome,
      String decisionNote,
      Instant createdAt,
      Instant quotedAt,
      Instant decidedAt) {}

  @io.swagger.v3.oas.annotations.media.Schema(name = "AssetReceiptResponse")
  public record AssetReceiptResponse(UUID assignmentId, Instant receivedAt, UUID fileId) {}

  /** Kesinti teklifi: tutar yoksa kesinti yok demektir; cariye yazım tutar ister. */
  @io.swagger.v3.oas.annotations.media.Schema(name = "AssetRequestQuoteBody")
  public record QuoteBody(
      @Valid Money deduction, Boolean chargeDriver, @Size(max = 500) String note) {}

  @io.swagger.v3.oas.annotations.media.Schema(name = "AssetRequestApproveBody")
  public record ApproveBody(
      @NotNull AssignmentStatus outcome, @NotNull LocalDate date, @Size(max = 500) String note) {}

  @io.swagger.v3.oas.annotations.media.Schema(name = "AssetRequestRejectBody")
  public record RejectBody(@NotBlank @Size(max = 500) String note) {}

  private static final List<AssetRequest.Status> OPEN =
      List.of(AssetRequest.Status.PENDING, AssetRequest.Status.QUOTED);

  private final AssetRequestRepository requests;
  private final FleetAssetAssignmentRepository assignments;
  private final FleetAssetRepository assets;
  private final DriverRepository drivers;
  private final CurrentDriver currentDriver;
  private final FleetAssetService fleetAssets;
  private final FileService files;
  private final DriverMessageService chat;
  private final AppNotifier notifier;

  @SuppressWarnings("java:S107")
  public AssetRequestService(
      AssetRequestRepository requests,
      FleetAssetAssignmentRepository assignments,
      FleetAssetRepository assets,
      DriverRepository drivers,
      CurrentDriver currentDriver,
      FleetAssetService fleetAssets,
      FileService files,
      DriverMessageService chat,
      AppNotifier notifier) {
    this.requests = requests;
    this.assignments = assignments;
    this.assets = assets;
    this.drivers = drivers;
    this.currentDriver = currentDriver;
    this.fleetAssets = fleetAssets;
    this.files = files;
    this.chat = chat;
    this.notifier = notifier;
  }

  // --- şoför

  /**
   * "Teslim aldım" (SFR-F07-001): fotoğraf ya da belge zorunlu; dosyasız 400 {@code FILE_REQUIRED}.
   * Tekrar çağrı ilk kaydı döner (yeni dosya saklanmaz).
   */
  @Transactional
  public AssetReceiptResponse receive(UUID assignmentId, MultipartFile upload) {
    Driver driver = currentDriver.require();
    FleetAssetAssignment assignment = ownAssignment(driver, assignmentId, true);
    if (assignment.getDriverReceivedAt() != null) {
      return receipt(assignment);
    }
    if (!assignment.isActive()) {
      throw closed();
    }
    if (upload == null || upload.isEmpty()) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST,
          "FILE_REQUIRED",
          "Teslim aldığınızı göstermek için fotoğraf ya da belge ekleyin.");
    }
    UUID fileId = store(assignment.getId(), "teslim", upload);
    assignment.markReceived(Instant.now(), fileId);
    chat.system(
        driver,
        driver.getUserId(),
        true,
        Kind.SYSTEM,
        "Zimmeti teslim aldı: " + assetName(assignment),
        null,
        null,
        null);
    return receipt(assignment);
  }

  /**
   * İade/hasar/kayıp talebi (SFR-F07-002): açık zimmete, zimmet başına tek açık talep (409 {@code
   * ASSET_REQUEST_OPEN}); aynı {@code clientId} ikinci kayıt açmaz. Dosya isteğe bağlı.
   */
  @Transactional
  public AssetRequestResponse create(
      UUID assignmentId, UUID clientId, AssetRequest.Kind kind, String note, MultipartFile upload) {
    Driver driver = currentDriver.require();
    Optional<AssetRequest> existing = requests.findByClientId(clientId);
    if (existing.isPresent()) {
      if (!existing.get().getDriverId().equals(driver.getId())) {
        throw new BusinessException(
            HttpStatus.CONFLICT, "CLIENT_ID_CONFLICT", "İşlem kimliği başka bir kayda ait.");
      }
      return responses(List.of(existing.get()), true).get(0);
    }
    FleetAssetAssignment assignment = ownAssignment(driver, assignmentId, true);
    if (!assignment.isActive()) {
      throw closed();
    }
    if (requests.existsByAssignmentIdAndStatusIn(assignmentId, OPEN)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "ASSET_REQUEST_OPEN",
          "Bu zimmet için bekleyen bir talebiniz var; sonucunu bekleyin.");
    }
    AssetRequest request =
        new AssetRequest(clientId, assignmentId, driver.getId(), kind, trim(note), Instant.now());
    if (upload != null && !upload.isEmpty()) {
      request.attach(store(assignmentId, "talep", upload));
    }
    requests.saveAndFlush(request);
    chat.system(
        driver,
        driver.getUserId(),
        true,
        Kind.SYSTEM,
        kindLabel(kind)
            + " talebi: "
            + assetName(assignment)
            + (request.getNote() == null ? "" : " — " + request.getNote()),
        null,
        ContextType.ASSET_REQUEST,
        request.getId());
    return responses(List.of(request), true).get(0);
  }

  @Transactional(readOnly = true)
  public List<AssetRequestResponse> mine() {
    Driver driver = currentDriver.require();
    return responses(requests.findByDriverIdOrderByCreatedAtDesc(driver.getId()), true);
  }

  // --- ofis

  /** Ofis kuyruğu: {@code open} ise bekleyen ve teklif verilmiş, değilse son 200 talep. */
  @Transactional(readOnly = true)
  public List<AssetRequestResponse> list(boolean open) {
    List<AssetRequest> rows =
        open
            ? requests.findByStatusInOrderByCreatedAtAsc(OPEN)
            : requests.findTop200ByOrderByCreatedAtDesc();
    return responses(rows, FinancialMask.visible());
  }

  /**
   * Kesinti teklifi (SFR-F07-003): onaydan önce şoföre gösterilir. Kesinti yalnız hasar/kayıpta,
   * sıfırdan büyük ve FINANCIAL_VIEW ister; cariye yazım tutar ister.
   */
  @Transactional
  public AssetRequestResponse quote(UUID id, QuoteBody body) {
    AssetRequest request = openRequest(id);
    Money deduction = body.deduction();
    boolean charge = Boolean.TRUE.equals(body.chargeDriver());
    if (deduction != null) {
      if (request.getKind() == AssetRequest.Kind.RETURN) {
        throw new BusinessException(
            HttpStatus.UNPROCESSABLE_ENTITY,
            "ASSET_DEDUCTION_OUTCOME_INVALID",
            "Kesinti yalnız hasar ya da kayıp talebinde girilir.");
      }
      if (!FinancialMask.visible()) {
        throw new BusinessException(
            HttpStatus.FORBIDDEN,
            "FINANCIAL_VIEW_REQUIRED",
            "Kesinti için finans görme izni gerekir.");
      }
      if (deduction.amount() == null || deduction.amount().signum() <= 0) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST,
            "ASSET_DEDUCTION_INVALID",
            "Kesinti tutarı sıfırdan büyük olmalı.");
      }
    } else if (charge) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "ASSET_CHARGE_NEEDS_DEDUCTION",
          "Cariye yazmak için kesinti tutarı girin.");
    }
    request.quote(deduction, charge, trim(body.note()), me(), Instant.now());
    Driver driver = driver(request.getDriverId());
    String text =
        deduction == null
            ? "Zimmet talebiniz incelendi: kesinti yok."
            : "Zimmet talebiniz için kesinti: "
                + deduction.amount().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString()
                + " "
                + deduction.currency()
                + (charge ? " (carinize yazılacak)" : "");
    tellDriver(driver, request, "Zimmet kesintisi bildirildi", text);
    return responses(List.of(request), true).get(0);
  }

  /**
   * Onay: mevcut kapanış akışı teklif edilen kesintiyle çalışır. Kesinti teklif edildiyse onay
   * ondan sonradır (teklifsiz kesinti olmaz).
   */
  @Transactional
  public AssetRequestResponse approve(UUID id, ApproveBody body) {
    AssetRequest request = openRequest(id);
    Money deduction = request.getDeduction();
    fleetAssets.close(
        request.getAssignmentId(),
        new CloseAssignmentRequest(
            body.outcome(),
            body.date(),
            closureNote(request, body.note()),
            deduction,
            request.isChargeDriver()));
    request.approve(body.outcome(), trim(body.note()), me(), Instant.now());
    tellDriver(
        driver(request.getDriverId()),
        request,
        "Zimmet talebiniz onaylandı",
        kindLabel(request.getKind())
            + " talebiniz onaylandı: "
            + outcomeLabel(body.outcome())
            + ".");
    return responses(List.of(request), true).get(0);
  }

  @Transactional
  public AssetRequestResponse reject(UUID id, RejectBody body) {
    AssetRequest request = openRequest(id);
    request.reject(body.note().strip(), me(), Instant.now());
    tellDriver(
        driver(request.getDriverId()),
        request,
        "Zimmet talebiniz reddedildi",
        kindLabel(request.getKind()) + " talebiniz reddedildi: " + request.getDecisionNote());
    return responses(List.of(request), true).get(0);
  }

  // --- yardımcılar

  private AssetRequest openRequest(UUID id) {
    AssetRequest request =
        requests
            .findForUpdate(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "ASSET_REQUEST_NOT_FOUND", "Talep bulunamadı."));
    if (!request.getStatus().open()) {
      throw new BusinessException(
          HttpStatus.CONFLICT, "ASSET_REQUEST_DECIDED", "Talep zaten sonuçlandı.");
    }
    return request;
  }

  private FleetAssetAssignment ownAssignment(Driver driver, UUID id, boolean forUpdate) {
    return (forUpdate ? assignments.findForUpdate(id) : assignments.findById(id))
        .filter(x -> driver.getId().equals(x.getDriverId()))
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "ASSET_ASSIGNMENT_NOT_FOUND",
                    "Zimmet kaydı bulunamadı."));
  }

  private UUID store(UUID assignmentId, String prefix, MultipartFile upload) {
    try {
      byte[] content = upload.getBytes();
      if (content.length > MAX_FILE) {
        throw new BusinessException(
            HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE", "Dosya en çok 10 MB olabilir.");
      }
      String type = DriverMessageService.sniff(content);
      String extension = type.endsWith("pdf") ? "pdf" : type.endsWith("png") ? "png" : "jpg";
      String name =
          "zimmet-%s-%s.%s"
              .formatted(prefix, UUID.randomUUID().toString().substring(0, 8), extension);
      return files.storeSubmitted(FILE_OWNER, assignmentId, name, type, content).getId();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private void tellDriver(Driver driver, AssetRequest request, String title, String text) {
    chat.system(
        driver, me(), false, Kind.SYSTEM, text, null, ContextType.ASSET_REQUEST, request.getId());
    if (driver.getUserId() != null) {
      notifier.notify(
          new AppNotifier.Notice(
              driver.getUserId(),
              AppNotification.Kind.ASSET_DECISION,
              title,
              text,
              "/hesabim/zimmetim",
              "ASSET_REQUEST",
              request.getId(),
              false));
    }
  }

  private List<AssetRequestResponse> responses(List<AssetRequest> rows, boolean showDeduction) {
    if (rows.isEmpty()) {
      return List.of();
    }
    Map<UUID, FleetAssetAssignment> byAssignment =
        assignments.findAllById(rows.stream().map(AssetRequest::getAssignmentId).toList()).stream()
            .collect(Collectors.toMap(FleetAssetAssignment::getId, Function.identity()));
    Map<UUID, FleetAsset> cards =
        assets
            .findAllById(
                byAssignment.values().stream().map(FleetAssetAssignment::getAssetId).toList())
            .stream()
            .collect(Collectors.toMap(FleetAsset::getId, Function.identity()));
    Map<UUID, Driver> people =
        drivers.findAllById(rows.stream().map(AssetRequest::getDriverId).toList()).stream()
            .collect(Collectors.toMap(Driver::getId, Function.identity()));
    return rows.stream()
        .map(
            r -> {
              FleetAssetAssignment a = byAssignment.get(r.getAssignmentId());
              FleetAsset card = a == null ? null : cards.get(a.getAssetId());
              Driver d = people.get(r.getDriverId());
              return new AssetRequestResponse(
                  r.getId(),
                  r.getAssignmentId(),
                  card == null ? null : card.getName(),
                  r.getDriverId(),
                  d == null ? null : d.getFullName(),
                  r.getKind(),
                  r.getNote(),
                  r.getFileId(),
                  r.getStatus(),
                  showDeduction ? r.getDeduction() : null,
                  r.isChargeDriver(),
                  r.getOutcome(),
                  r.getDecisionNote(),
                  r.getCreatedAt(),
                  r.getQuotedAt(),
                  r.getDecidedAt());
            })
        .toList();
  }

  private static AssetReceiptResponse receipt(FleetAssetAssignment assignment) {
    return new AssetReceiptResponse(
        assignment.getId(), assignment.getDriverReceivedAt(), assignment.getDriverReceivedFileId());
  }

  private String assetName(FleetAssetAssignment assignment) {
    return assets.findById(assignment.getAssetId()).map(FleetAsset::getName).orElse("demirbaş");
  }

  private Driver driver(UUID id) {
    return drivers.findById(id).orElseThrow();
  }

  private static String closureNote(AssetRequest request, String note) {
    String base = "Şoför talebi (" + kindLabel(request.getKind()) + ")";
    String extra = trim(note);
    return extra == null ? base : base + ": " + extra;
  }

  static String kindLabel(AssetRequest.Kind kind) {
    return switch (kind) {
      case RETURN -> "İade";
      case DAMAGE -> "Hasar";
      case LOSS -> "Kayıp";
    };
  }

  private static String outcomeLabel(AssignmentStatus outcome) {
    return switch (outcome) {
      case RETURNED -> "iade alındı";
      case LOST -> "kayıp olarak kapatıldı";
      case SCRAPPED -> "hurdaya ayrıldı";
      case ACTIVE -> "açık";
    };
  }

  private static BusinessException closed() {
    return new BusinessException(
        HttpStatus.CONFLICT, "ASSET_ASSIGNMENT_CLOSED", "Zimmet zaten kapanmış.");
  }

  private static UUID me() {
    return AuthenticatedUser.require().id();
  }

  private static String trim(String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    String value = text.strip();
    return value.length() <= 500 ? value : value.substring(0, 500);
  }
}
