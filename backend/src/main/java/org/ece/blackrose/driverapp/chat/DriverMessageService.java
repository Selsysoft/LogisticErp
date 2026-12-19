package org.ece.blackrose.driverapp.chat;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.driverapp.chat.ChatDtos.AnnouncementResponse;
import org.ece.blackrose.driverapp.chat.ChatDtos.ConversationResponse;
import org.ece.blackrose.driverapp.chat.ChatDtos.MessageResponse;
import org.ece.blackrose.driverapp.chat.ChatDtos.RecentTrip;
import org.ece.blackrose.driverapp.chat.ChatDtos.VersionResponse;
import org.ece.blackrose.driverapp.chat.ChatRepositories.DriverMessageRepository;
import org.ece.blackrose.driverapp.chat.ChatRepositories.DriverMessageVersionRepository;
import org.ece.blackrose.driverapp.chat.DriverMessage.ContextType;
import org.ece.blackrose.driverapp.chat.DriverMessage.Kind;
import org.ece.blackrose.files.FileService;
import org.ece.blackrose.files.StoredFile;
import org.ece.blackrose.files.StoredFileRepository;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.repository.FleetRepositories.DriverRepository;
import org.ece.blackrose.fleet.service.CurrentDriver;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.notification.push.AppNotification;
import org.ece.blackrose.notification.push.AppNotifier;
import org.ece.blackrose.organization.BranchScopeService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Şoför sohbeti (sofor.md §15, SFR-020, SFR-030…034). Şoför başına tek konuşma; mesaj isteğe bağlı
 * sefer ve bağlam (masraf, avans …) taşır, aynı satır her görünümde çıkar. Şoför yalnız kendi
 * konuşmasını, ofis (tüm ofis rolleri, iş yeri kapsamıyla — sofor.md A-5) kapsamındaki şoförlerin
 * konuşmalarını görür. Silme yok; düzenleme 5 dakika içinde ve önceki metin saklanır, geri çekme
 * içeriği ofiste görünür bırakır.
 */
@Service
public class DriverMessageService {

  public static final String FILE_OWNER = "DRIVER_MESSAGE";
  static final Duration EDIT_WINDOW = Duration.ofMinutes(5);
  private static final int LIST_LIMIT = 300;
  private static final int MAX_FILE = 10 * 1024 * 1024;
  private static final Set<ContextType> CLIENT_CONTEXTS =
      Set.of(ContextType.DRIVER_EXPENSE, ContextType.DRIVER_ADVANCE);

  @PersistenceContext private EntityManager entityManager;
  private final DriverMessageRepository messages;
  private final DriverMessageVersionRepository versions;
  private final DriverRepository drivers;
  private final CurrentDriver currentDriver;
  private final BranchScopeService scope;
  private final FileService files;
  private final UserAccountRepository users;
  private final AppNotifier notifier;
  private final StoredFileRepository storedFiles;

  @SuppressWarnings("java:S107")
  public DriverMessageService(
      DriverMessageRepository messages,
      DriverMessageVersionRepository versions,
      DriverRepository drivers,
      CurrentDriver currentDriver,
      BranchScopeService scope,
      FileService files,
      UserAccountRepository users,
      AppNotifier notifier,
      StoredFileRepository storedFiles) {
    this.storedFiles = storedFiles;
    this.messages = messages;
    this.versions = versions;
    this.drivers = drivers;
    this.currentDriver = currentDriver;
    this.scope = scope;
    this.files = files;
    this.users = users;
    this.notifier = notifier;
  }

  /** Gönderim isteği (şoför ya da ofis). */
  public record Draft(
      UUID clientId,
      String body,
      UUID shipmentId,
      ContextType contextType,
      UUID contextId,
      MultipartFile file) {}

  // --- şoför

  @Transactional
  public MessageResponse sendAsDriver(Draft draft) {
    Driver driver = currentDriver.require();
    if (draft.shipmentId() != null) {
      currentDriver.requireOwnTrip(driver, draft.shipmentId());
    }
    return send(driver, true, Kind.MESSAGE, draft);
  }

  @Transactional(readOnly = true)
  public List<MessageResponse> listForDriver(
      UUID shipmentId, ContextType contextType, UUID contextId) {
    Driver driver = currentDriver.require();
    return list(driver.getId(), shipmentId, contextType, contextId, true);
  }

  @Transactional(readOnly = true)
  public long unreadForDriver() {
    Driver driver = currentDriver.require();
    return unread(driver.getId(), me(), true);
  }

  @Transactional
  public void readAllAsDriver() {
    Driver driver = currentDriver.require();
    markRead(driver.getId(), me(), true);
  }

  // --- ofis

  @Transactional
  public MessageResponse sendAsOffice(UUID driverId, Draft draft) {
    Driver driver = officeDriver(driverId);
    if (draft.shipmentId() != null && !driverOnTrip(driverId, draft.shipmentId())) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY, "TRIP_NOT_DRIVERS", "Sefer bu şoföre ait değil.");
    }
    MessageResponse sent = send(driver, false, Kind.MESSAGE, draft);
    pushToDriver(driver, sent);
    return sent;
  }

  @Transactional(readOnly = true)
  public List<MessageResponse> listForOffice(
      UUID driverId, UUID shipmentId, ContextType contextType, UUID contextId) {
    officeDriver(driverId);
    return list(driverId, shipmentId, contextType, contextId, false);
  }

  @Transactional
  public void readAllAsOffice(UUID driverId) {
    officeDriver(driverId);
    markRead(driverId, me(), false);
  }

  @Transactional(readOnly = true)
  public List<VersionResponse> versions(UUID messageId) {
    DriverMessage message = find(messageId);
    officeDriver(message.getDriverId());
    return versions.findByMessageIdOrderByReplacedAt(messageId).stream()
        .map(v -> new VersionResponse(v.getBody(), v.getReplacedAt()))
        .toList();
  }

  /** Şoför Masası: kapsamdaki konuşmalar, son mesaja göre; arama ad ya da koda göre. */
  @Transactional(readOnly = true)
  @SuppressWarnings("unchecked")
  public List<ConversationResponse> conversations(String query) {
    requireOffice();
    Set<UUID> allowed = scope.allowedOrNull();
    String q = query == null || query.isBlank() ? null : "%" + query.strip().toLowerCase() + "%";
    List<Object[]> rows =
        entityManager
            .createNativeQuery(
                """
                select d.id, d.full_name, d.code, d.branch_id, m.created_at, m.body, m.from_driver,
                       (select count(*) from driver_message u
                         where u.driver_id = d.id and u.from_driver = true
                           and not exists (select 1 from driver_message_read r
                                           where r.message_id = u.id and r.user_id = :me)),
                       exists (select 1 from driver_message e
                               where e.driver_id = d.id and e.kind = 'EMERGENCY'
                                 and not exists (select 1 from driver_message_read r
                                                 where r.message_id = e.id and r.user_id = :me))
                from driver d
                join lateral (select created_at, body, from_driver from driver_message x
                              where x.driver_id = d.id order by x.created_at desc limit 1) m on true
                where d.deleted = false
                  and (cast(:q as varchar) is null or lower(d.full_name) like cast(:q as varchar)
                       or lower(d.code) like cast(:q as varchar))
                order by m.created_at desc
                limit 200
                """)
            .setParameter("me", me())
            .setParameter("q", q)
            .getResultList();
    List<ConversationResponse> out = new ArrayList<>();
    for (Object[] r : rows) {
      UUID branch = (UUID) r[3];
      if (allowed != null && (branch == null || !allowed.contains(branch))) {
        continue;
      }
      out.add(
          new ConversationResponse(
              (UUID) r[0],
              (String) r[1],
              (String) r[2],
              toInstant(r[4]),
              (String) r[5],
              (Boolean) r[6],
              ((Number) r[7]).longValue(),
              (Boolean) r[8]));
    }
    return out;
  }

  /** Şoförün son iki seferi (ofis ekranındaki akordeon). */
  @Transactional(readOnly = true)
  @SuppressWarnings("unchecked")
  public List<RecentTrip> recentTrips(UUID driverId) {
    officeDriver(driverId);
    List<Object[]> rows =
        entityManager
            .createNativeQuery(
                """
                select s.id, s.number, s.status, s.planned_pickup from shipment s
                where s.deleted = false and exists (select 1 from shipment_leg l
                  where l.shipment_id = s.id and l.deleted = false and l.driver_id = :driver)
                order by s.planned_pickup desc nulls last limit 2
                """)
            .setParameter("driver", driverId)
            .getResultList();
    return rows.stream()
        .map(r -> new RecentTrip((UUID) r[0], (String) r[1], (String) r[2], toInstant(r[3])))
        .toList();
  }

  /** Ofisten duyuru (sofor.md SFR-033): her alıcı şoförün konuşmasına bir satır; push gider. */
  @Transactional
  public AnnouncementResponse announce(String body, List<UUID> driverIds) {
    requireOffice();
    UUID announcement = UUID.randomUUID();
    List<Driver> targets =
        driverIds == null || driverIds.isEmpty()
            ? drivers.findAll().stream().filter(d -> d.getUserId() != null).toList()
            : drivers.findAllById(driverIds);
    int count = 0;
    for (Driver driver : targets) {
      Set<UUID> allowed = scope.allowedOrNull();
      if (driver.getUserId() == null
          || (allowed != null && !allowed.contains(driver.getBranchId()))) {
        continue;
      }
      DriverMessage message =
          new DriverMessage(
              driver.getId(), me(), false, Kind.ANNOUNCEMENT, body.strip(), null, null, null, null);
      message.markAnnouncement(announcement);
      messages.save(message);
      notifier.notify(
          new AppNotifier.Notice(
              driver.getUserId(),
              AppNotification.Kind.ANNOUNCEMENT,
              "Duyuru",
              body.strip(),
              "/driver/messages",
              "DRIVER_MESSAGE",
              message.getId(),
              false));
      count++;
    }
    return new AnnouncementResponse(announcement, count);
  }

  // --- ortak

  /** Düzenleme: yalnız gönderen, 5 dakika içinde, geri çekilmemiş metin mesajı. */
  @Transactional
  public MessageResponse edit(UUID messageId, String body) {
    DriverMessage message = find(messageId);
    boolean driverSide = requireParticipant(message);
    if (!message.getSenderUserId().equals(me())) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN, "MESSAGE_NOT_OWN", "Yalnız kendi mesajınızı düzenleyebilirsiniz.");
    }
    if (!editable(message)) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "MESSAGE_EDIT_EXPIRED",
          "Mesaj yalnız gönderildikten sonraki 5 dakika içinde düzenlenebilir.");
    }
    Instant now = Instant.now();
    versions.save(new DriverMessageVersion(message.getId(), message.getBody(), now));
    message.edit(body.strip(), now);
    return toResponses(List.of(message), driverSide).get(0);
  }

  /** Geri çekme: yalnız gönderen; içerik ofiste görünür kalır, şoförde "geri çekildi" görünür. */
  @Transactional
  public MessageResponse retract(UUID messageId) {
    DriverMessage message = find(messageId);
    boolean driverSide = requireParticipant(message);
    if (!message.getSenderUserId().equals(me())) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN, "MESSAGE_NOT_OWN", "Yalnız kendi mesajınızı geri çekebilirsiniz.");
    }
    message.retract(Instant.now());
    return toResponses(List.of(message), driverSide).get(0);
  }

  /** Mesaj ekini açar: yalnız konuşmanın tarafları. */
  @Transactional(readOnly = true)
  public FileService.Download file(UUID messageId) {
    DriverMessage message = find(messageId);
    requireParticipant(message);
    if (message.getFileId() == null) {
      throw new BusinessException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "Dosya bulunamadı.");
    }
    return files.openGenerated(message.getFileId());
  }

  /**
   * Sistem satırı (acil konum, zimmet talebi …): sunucunun yazdığı bağlamlı mesaj; çağıran kendi
   * yetkisini denetlemiştir.
   */
  @Transactional
  public DriverMessage system(
      Driver driver,
      UUID senderUserId,
      boolean fromDriver,
      Kind kind,
      String body,
      UUID shipmentId,
      ContextType contextType,
      UUID contextId) {
    return messages.save(
        new DriverMessage(
            driver.getId(),
            senderUserId,
            fromDriver,
            kind,
            body,
            shipmentId,
            contextType,
            contextId,
            null));
  }

  // --- yardımcılar

  private MessageResponse send(Driver driver, boolean fromDriver, Kind kind, Draft draft) {
    if (draft.clientId() != null) {
      DriverMessage existing = messages.findByClientId(draft.clientId()).orElse(null);
      if (existing != null) {
        if (!existing.getSenderUserId().equals(me())) {
          throw new BusinessException(
              HttpStatus.CONFLICT, "CLIENT_ID_REUSED", "İşlem anahtarı başka kayıtta kullanılmış.");
        }
        return toResponses(List.of(existing), fromDriver).get(0);
      }
    }
    String body = draft.body() == null || draft.body().isBlank() ? null : draft.body().strip();
    boolean hasFile = draft.file() != null && !draft.file().isEmpty();
    if (body == null && !hasFile) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "MESSAGE_EMPTY", "Mesaj metni ya da dosya gerekli.");
    }
    if (body != null && body.length() > 2000) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "MESSAGE_TOO_LONG", "Mesaj en çok 2000 karakter olabilir.");
    }
    UUID shipmentId = draft.shipmentId();
    if ((draft.contextType() == null) != (draft.contextId() == null)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CONTEXT_INVALID", "Bağlam türü ve kimliği birlikte verilir.");
    }
    if (draft.contextType() != null) {
      shipmentId =
          requireContext(driver.getId(), draft.contextType(), draft.contextId(), shipmentId);
    }
    DriverMessage message =
        new DriverMessage(
            driver.getId(),
            me(),
            fromDriver,
            kind,
            body,
            shipmentId,
            draft.contextType(),
            draft.contextId(),
            draft.clientId());
    // Kimlik kurucuda üretilir: dosya önce saklanır, satır dosyasıyla birlikte yazılır
    // (metin ya da dosya zorunlu kısıtı).
    if (hasFile) {
      message.attachFile(store(message.getId(), draft.file()).getId());
    }
    messages.saveAndFlush(message);
    return toResponses(List.of(message), fromDriver).get(0);
  }

  /** Bağlam bu şoföre ait olmalı; sefer bağlamdan türetilir. */
  @SuppressWarnings("unchecked")
  private UUID requireContext(UUID driverId, ContextType type, UUID contextId, UUID shipmentId) {
    if (!CLIENT_CONTEXTS.contains(type)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CONTEXT_INVALID", "Bu bağlama mesaj yazılamaz.");
    }
    String table = type == ContextType.DRIVER_EXPENSE ? "driver_expense" : "driver_advance_request";
    List<Object[]> rows =
        entityManager
            .createNativeQuery(
                "select driver_id, shipment_id from "
                    + table
                    + " where id = :id and deleted = false")
            .setParameter("id", contextId)
            .getResultList();
    if (rows.isEmpty() || !driverId.equals(rows.get(0)[0])) {
      throw new BusinessException(
          HttpStatus.NOT_FOUND, "CONTEXT_NOT_FOUND", "Mesajın bağlanacağı kayıt bulunamadı.");
    }
    UUID own = (UUID) rows.get(0)[1];
    if (shipmentId != null && own != null && !shipmentId.equals(own)) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "CONTEXT_INVALID", "Kayıt bu sefere ait değil.");
    }
    return own != null ? own : shipmentId;
  }

  private StoredFile store(UUID messageId, MultipartFile upload) {
    try {
      byte[] content = upload.getBytes();
      if (content.length > MAX_FILE) {
        throw new BusinessException(
            HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE", "Dosya en çok 10 MB olabilir.");
      }
      String type = sniff(content);
      String extension = type.endsWith("pdf") ? "pdf" : type.endsWith("png") ? "png" : "jpg";
      return files.storeSubmitted(
          FILE_OWNER, messageId, "mesaj-" + messageId + "." + extension, type, content);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Yalnız fotoğraf (PNG/JPEG) ve PDF (sofor.md SFR-034); içerikten tanınır. */
  static String sniff(byte[] content) {
    if (content.length >= 4
        && content[0] == (byte) 0x89
        && content[1] == 'P'
        && content[2] == 'N'
        && content[3] == 'G') {
      return "image/png";
    }
    if (content.length >= 3
        && content[0] == (byte) 0xFF
        && content[1] == (byte) 0xD8
        && content[2] == (byte) 0xFF) {
      return "image/jpeg";
    }
    if (content.length >= 4
        && content[0] == '%'
        && content[1] == 'P'
        && content[2] == 'D'
        && content[3] == 'F') {
      return "application/pdf";
    }
    throw new BusinessException(
        HttpStatus.BAD_REQUEST, "FILE_TYPE_INVALID", "Yalnız fotoğraf (PNG/JPEG) ya da PDF.");
  }

  @SuppressWarnings("unchecked")
  private List<MessageResponse> list(
      UUID driverId, UUID shipmentId, ContextType contextType, UUID contextId, boolean driverSide) {
    StringBuilder sql =
        new StringBuilder("select m from DriverMessage m where m.driverId = :driver");
    if (shipmentId != null) {
      sql.append(" and m.shipmentId = :shipment");
    }
    if (contextType != null) {
      sql.append(" and m.contextType = :type and m.contextId = :context");
    }
    sql.append(" order by m.createdAt desc");
    var query =
        entityManager
            .createQuery(sql.toString(), DriverMessage.class)
            .setParameter("driver", driverId)
            .setMaxResults(LIST_LIMIT);
    if (shipmentId != null) {
      query.setParameter("shipment", shipmentId);
    }
    if (contextType != null) {
      query.setParameter("type", contextType).setParameter("context", contextId);
    }
    List<DriverMessage> rows = new ArrayList<>(query.getResultList());
    Collections.reverse(rows);
    return toResponses(rows, driverSide);
  }

  @SuppressWarnings("unchecked")
  private List<MessageResponse> toResponses(List<DriverMessage> rows, boolean driverSide) {
    if (rows.isEmpty()) {
      return List.of();
    }
    UUID me = me();
    List<UUID> ids = rows.stream().map(DriverMessage::getId).toList();
    Map<UUID, String> names = new HashMap<>();
    users
        .findAllById(rows.stream().map(DriverMessage::getSenderUserId).distinct().toList())
        .forEach(u -> names.put(u.getId(), u.getFullName()));
    Map<UUID, String> numbers = new HashMap<>();
    List<UUID> shipments =
        rows.stream()
            .map(DriverMessage::getShipmentId)
            .filter(id -> id != null)
            .distinct()
            .toList();
    if (!shipments.isEmpty()) {
      ((List<Object[]>)
              entityManager
                  .createNativeQuery("select id, number from shipment where id in (:ids)")
                  .setParameter("ids", shipments)
                  .getResultList())
          .forEach(r -> numbers.put((UUID) r[0], (String) r[1]));
    }
    // Karşı taraf okudu mu: şoför mesajını herhangi bir ofis kullanıcısı, ofis mesajını şoför.
    Set<UUID> seen = new java.util.HashSet<>();
    ((List<UUID>)
            entityManager
                .createNativeQuery(
                    """
                    select r.message_id from driver_message_read r
                      join driver_message m on m.id = r.message_id
                    where r.message_id in (:ids) and r.user_id <> m.sender_user_id
                    """)
                .setParameter("ids", ids)
                .getResultList())
        .forEach(seen::add);
    Map<UUID, StoredFile> fileById = new HashMap<>();
    rows.stream()
        .filter(m -> m.getFileId() != null)
        .forEach(
            m -> storedFiles.findById(m.getFileId()).ifPresent(f -> fileById.put(f.getId(), f)));
    List<MessageResponse> out = new ArrayList<>();
    for (DriverMessage m : rows) {
      boolean retracted = m.getRetractedAt() != null;
      boolean hideBody = retracted && driverSide;
      StoredFile file = m.getFileId() == null ? null : fileById.get(m.getFileId());
      out.add(
          new MessageResponse(
              m.getId(),
              m.getDriverId(),
              m.isFromDriver(),
              m.getSenderUserId().equals(me),
              names.getOrDefault(m.getSenderUserId(), "—"),
              m.getKind(),
              hideBody ? null : m.getBody(),
              m.getShipmentId(),
              m.getShipmentId() == null ? null : numbers.get(m.getShipmentId()),
              m.getContextType(),
              m.getContextId(),
              hideBody || file == null ? null : file.getFileName(),
              hideBody || file == null ? null : file.getContentType(),
              m.getCreatedAt(),
              m.getEditedAt(),
              retracted,
              m.getSenderUserId().equals(me) && editable(m),
              seen.contains(m.getId())));
    }
    return out;
  }

  private static boolean editable(DriverMessage message) {
    return message.getKind() == Kind.MESSAGE
        && message.getRetractedAt() == null
        && message.getBody() != null
        && Instant.now().isBefore(message.getCreatedAt().plus(EDIT_WINDOW));
  }

  private long unread(UUID driverId, UUID userId, boolean driverSide) {
    return ((Number)
            entityManager
                .createNativeQuery(
                    """
                    select count(*) from driver_message m
                    where m.driver_id = :driver and m.from_driver = :fromDriver
                      and not exists (select 1 from driver_message_read r
                                      where r.message_id = m.id and r.user_id = :user)
                    """)
                .setParameter("driver", driverId)
                .setParameter("fromDriver", !driverSide)
                .setParameter("user", userId)
                .getSingleResult())
        .longValue();
  }

  private void markRead(UUID driverId, UUID userId, boolean driverSide) {
    entityManager
        .createNativeQuery(
            """
            insert into driver_message_read (message_id, user_id, read_at)
            select m.id, :user, now() from driver_message m
            where m.driver_id = :driver and m.from_driver = :fromDriver
            on conflict do nothing
            """)
        .setParameter("driver", driverId)
        .setParameter("fromDriver", !driverSide)
        .setParameter("user", userId)
        .executeUpdate();
  }

  private void pushToDriver(Driver driver, MessageResponse sent) {
    if (driver.getUserId() == null) {
      return;
    }
    String preview =
        sent.body() != null ? sent.body() : sent.fileName() != null ? "Dosya gönderildi" : "";
    notifier.notify(
        new AppNotifier.Notice(
            driver.getUserId(),
            AppNotification.Kind.MESSAGE,
            "Yeni mesaj: " + sent.senderName(),
            preview,
            sent.shipmentId() == null
                ? "/driver/messages"
                : "/driver/messages?trip=" + sent.shipmentId(),
            "DRIVER_MESSAGE",
            sent.id(),
            false));
  }

  /** true: istek şoförün kendisinden; false: ofisten. */
  private boolean requireParticipant(DriverMessage message) {
    Driver own = drivers.findByUserId(me()).orElse(null);
    if (own != null && own.getId().equals(message.getDriverId()) && !isOffice()) {
      return true;
    }
    officeDriver(message.getDriverId());
    return false;
  }

  private Driver officeDriver(UUID driverId) {
    requireOffice();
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

  private boolean driverOnTrip(UUID driverId, UUID shipmentId) {
    return ((Number)
                entityManager
                    .createNativeQuery(
                        "select count(*) from shipment_leg where shipment_id = :s and driver_id = :d"
                            + " and deleted = false")
                    .setParameter("s", shipmentId)
                    .setParameter("d", driverId)
                    .getSingleResult())
            .longValue()
        > 0;
  }

  /** Ofis kullanıcısı: sürücü uygulaması dışında en az bir izni olan (sofor.md SFR-031 c). */
  private static boolean isOffice() {
    var auth = SecurityContextHolder.getContext().getAuthentication();
    return auth != null
        && auth.getAuthorities().stream()
            .map(GrantedAuthority::getAuthority)
            .anyMatch(a -> !"DRIVER_APP".equals(a) && !a.startsWith("ROLE_"));
  }

  private static void requireOffice() {
    if (!isOffice()) {
      throw new BusinessException(
          HttpStatus.FORBIDDEN, "OFFICE_ONLY", "Bu işlem yalnız ofis kullanıcılarına açıktır.");
    }
  }

  private DriverMessage find(UUID id) {
    return messages
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND, "MESSAGE_NOT_FOUND", "Mesaj bulunamadı."));
  }

  private static UUID me() {
    return AuthenticatedUser.require().id();
  }

  private static Instant toInstant(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof Instant i) {
      return i;
    }
    if (value instanceof java.sql.Timestamp t) {
      return t.toInstant();
    }
    if (value instanceof java.time.OffsetDateTime o) {
      return o.toInstant();
    }
    return Instant.parse(value.toString());
  }
}
