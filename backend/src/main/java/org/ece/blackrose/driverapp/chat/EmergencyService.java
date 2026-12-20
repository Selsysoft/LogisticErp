package org.ece.blackrose.driverapp.chat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.driverapp.chat.DriverMessage.ContextType;
import org.ece.blackrose.driverapp.chat.DriverMessage.Kind;
import org.ece.blackrose.driverapp.chat.EmergencyLocation.Label;
import org.ece.blackrose.fleet.domain.Driver;
import org.ece.blackrose.fleet.service.CurrentDriver;
import org.ece.blackrose.identity.domain.Permission;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.domain.UserStatus;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.ece.blackrose.identity.security.AuthenticatedUser;
import org.ece.blackrose.notification.InstantMail;
import org.ece.blackrose.notification.NotificationTopic;
import org.ece.blackrose.notification.push.AppNotification;
import org.ece.blackrose.notification.push.AppNotifier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Acil konum (sofor.md §16, SFR-040…042): tek seferlik; sürekli takip yapılmaz. Doğruluk ≤ 200 m ve
 * yaş ≤ 2 dk dışındaki konum reddedilmez, "yaklaşık" etiketiyle kaydedilir (acil durumda hiç
 * göndermemek daha kötü); kuyruktan geç giden kayıt "gecikmeli" olur. Kayıt sohbete kırmızı acil
 * satırı düşer; Operasyon ve Filo yetkililerine (şoförün iş yeri kapsamında) uygulama içi bildirim,
 * push ve e-posta gider. Kayıt silinmez.
 */
@Service
public class EmergencyService {

  public interface EmergencyLocationRepository extends JpaRepository<EmergencyLocation, UUID> {
    java.util.Optional<EmergencyLocation> findByClientId(UUID clientId);
  }

  /** Şoförün gönderdiği konum. */
  public record EmergencyRequest(
      UUID clientId,
      BigDecimal latitude,
      BigDecimal longitude,
      BigDecimal accuracy,
      Instant capturedAt,
      UUID shipmentId,
      String note,
      boolean queued) {}

  public record EmergencyResponse(UUID id, Label label, UUID messageId, boolean duplicate) {}

  static final BigDecimal MAX_ACCURACY_M = BigDecimal.valueOf(200);
  static final Duration MAX_AGE = Duration.ofMinutes(2);
  private static final Duration CLOCK_SKEW = Duration.ofMinutes(1);
  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.of("Europe/Istanbul"));

  private final EmergencyLocationRepository locations;
  private final CurrentDriver currentDriver;
  private final DriverMessageService chat;
  private final AppNotifier notifier;
  private final InstantMail mail;
  private final UserAccountRepository users;

  @SuppressWarnings("java:S107")
  public EmergencyService(
      EmergencyLocationRepository locations,
      CurrentDriver currentDriver,
      DriverMessageService chat,
      AppNotifier notifier,
      InstantMail mail,
      UserAccountRepository users) {
    this.locations = locations;
    this.currentDriver = currentDriver;
    this.chat = chat;
    this.notifier = notifier;
    this.mail = mail;
    this.users = users;
  }

  /** Eşik dışı ya da kuyruktan gelen konumun etiketi (saf kural; test edilir). */
  static Label label(BigDecimal accuracy, Instant capturedAt, Instant now, boolean queued) {
    if (queued) {
      return Label.DELAYED;
    }
    boolean precise = accuracy != null && accuracy.compareTo(MAX_ACCURACY_M) <= 0;
    boolean fresh = !capturedAt.isBefore(now.minus(MAX_AGE));
    return precise && fresh ? Label.NORMAL : Label.APPROXIMATE;
  }

  @Transactional
  public EmergencyResponse send(EmergencyRequest request) {
    Driver driver = currentDriver.require();
    EmergencyLocation existing = locations.findByClientId(request.clientId()).orElse(null);
    if (existing != null) {
      if (!existing.getDriverId().equals(driver.getId())) {
        throw new BusinessException(
            HttpStatus.CONFLICT, "CLIENT_ID_REUSED", "İşlem anahtarı başka kayıtta kullanılmış.");
      }
      return new EmergencyResponse(
          existing.getId(), existing.getLabel(), existing.getMessageId(), true);
    }
    Instant now = Instant.now();
    if (request.capturedAt().isAfter(now.plus(CLOCK_SKEW))) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "LOCATION_TIME_INVALID", "Konum zamanı gelecekte olamaz.");
    }
    if (request.accuracy() != null && request.accuracy().signum() < 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "LOCATION_ACCURACY_INVALID", "Konum doğruluğu geçersiz.");
    }
    if (request.shipmentId() != null) {
      currentDriver.requireOwnTrip(driver, request.shipmentId());
    }
    String note =
        request.note() == null || request.note().isBlank() ? null : request.note().strip();
    Label label = label(request.accuracy(), request.capturedAt(), now, request.queued());
    EmergencyLocation location =
        locations.save(
            new EmergencyLocation(
                driver.getId(),
                request.shipmentId(),
                request.latitude(),
                request.longitude(),
                request.accuracy(),
                request.capturedAt(),
                label,
                note,
                request.clientId()));
    String text = text(driver, request, label, note);
    DriverMessage message =
        chat.system(
            driver,
            AuthenticatedUser.require().id(),
            true,
            Kind.EMERGENCY,
            text,
            request.shipmentId(),
            ContextType.EMERGENCY_LOCATION,
            location.getId());
    location.linkMessage(message.getId());
    alert(driver, text, message.getId());
    return new EmergencyResponse(location.getId(), label, message.getId(), false);
  }

  /** OpenStreetMap bağlantısı (sofor.md: OSM). */
  static String mapLink(BigDecimal latitude, BigDecimal longitude) {
    String lat = latitude.setScale(6, RoundingMode.HALF_UP).toPlainString();
    String lon = longitude.setScale(6, RoundingMode.HALF_UP).toPlainString();
    return "https://www.openstreetmap.org/?mlat="
        + lat
        + "&mlon="
        + lon
        + "#map=16/"
        + lat
        + "/"
        + lon;
  }

  private static String text(Driver driver, EmergencyRequest request, Label label, String note) {
    StringBuilder text = new StringBuilder("ACİL KONUM — ").append(driver.getFullName());
    if (note != null) {
      text.append("\n").append(note);
    }
    text.append("\nKonum zamanı: ").append(TIME.format(request.capturedAt()));
    if (request.accuracy() != null) {
      text.append(" · doğruluk ~")
          .append(request.accuracy().setScale(0, RoundingMode.HALF_UP).toPlainString())
          .append(" m");
    }
    if (label == Label.APPROXIMATE) {
      text.append(
          "\nUYARI: yaklaşık konum (doğruluk 200 m'den kötü ya da konum 2 dakikadan eski).");
    } else if (label == Label.DELAYED) {
      text.append("\nUYARI: bağlantı yokken alındı, gecikmeli gönderildi.");
    }
    text.append("\n").append(mapLink(request.latitude(), request.longitude()));
    return text.toString();
  }

  private void alert(Driver driver, String text, UUID messageId) {
    List<UserAccount> targets =
        users.findByStatus(UserStatus.ACTIVE).stream().filter(EmergencyService::responder).toList();
    for (UserAccount user : targets) {
      notifier.notify(
          new AppNotifier.Notice(
              user.getId(),
              AppNotification.Kind.EMERGENCY,
              "ACİL: " + driver.getFullName(),
              text,
              "/driver-desk",
              "DRIVER_MESSAGE",
              messageId,
              true));
    }
    mail.send(
        NotificationTopic.DRIVER_EMERGENCY,
        null,
        EmergencyService::responder,
        "ACİL KONUM: " + driver.getFullName(),
        text + "\n\nŞoför Masası:\n" + mail.link("/driver-desk"));
  }

  /**
   * Operasyon (sefer yönetme) ya da filo düzenleme izni; iş yeri kapsamı yok, çünkü Şoför Masası
   * tüm şoförleri herkese gösterir (sofor.md A-5).
   */
  private static boolean responder(UserAccount user) {
    var permissions = user.getEffectivePermissions();
    return permissions.contains(Permission.SHIPMENT_DISPATCH)
        || permissions.contains(Permission.FLEET_EDIT);
  }
}
