package org.ece.blackrose.integration.tracking;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.fleet.domain.TrackingProvider;
import org.ece.blackrose.fleet.domain.TrackingProvider.Kind;
import org.ece.blackrose.fleet.domain.TrackingProvider.PollStatus;
import org.ece.blackrose.fleet.domain.Vehicle;
import org.ece.blackrose.fleet.repository.FleetRepositories.TrackingProviderRepository;
import org.ece.blackrose.fleet.repository.FleetRepositories.VehicleRepository;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.integration.service.GpsService;
import org.ece.blackrose.integration.service.GpsService.TrackedPosition;
import org.ece.blackrose.integration.tracking.TrackingConnector.ConnectionSettings;
import org.ece.blackrose.integration.tracking.TrackingConnector.PolledPosition;
import org.ece.blackrose.integration.tracking.TrackingConnector.TrackingException;
import org.ece.blackrose.integration.tracking.TrackingDtos.SaveTrackingProviderRequest;
import org.ece.blackrose.integration.tracking.TrackingDtos.TrackingPollResponse;
import org.ece.blackrose.integration.tracking.TrackingDtos.TrackingProviderAdminResponse;
import org.ece.blackrose.integration.web.IntegrationDtos.IngestResultResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Takip sağlayıcısı ayarları ve konum çekme (DA-21a). PIN/şifre şifreli saklanır, hiçbir yanıtta
 * dönmez. Çekilen konum araca önce cihaz numarasıyla (aracın ayarındaki sağlayıcı + cihaz no),
 * bulunamazsa plakayla (sağlayıcısı boş ya da aynı olan araçlar arasında) eşlenir.
 */
@Service
public class TrackingProviderService {

  private static final String SEPARATOR = "\u001F";
  private static final Logger log = LoggerFactory.getLogger(TrackingProviderService.class);

  private final TrackingProviderRepository providers;
  private final VehicleRepository vehicles;
  private final GpsService gps;
  private final TextEncryptor encryptor;
  private final AuditService audit;
  private final Map<Kind, TrackingConnector> connectors;
  private final TransactionTemplate tx;
  private final Clock clock;

  @Autowired
  public TrackingProviderService(
      TrackingProviderRepository providers,
      VehicleRepository vehicles,
      GpsService gps,
      @Qualifier("trackingSecretEncryptor") TextEncryptor encryptor,
      AuditService audit,
      List<TrackingConnector> connectors,
      PlatformTransactionManager transactions) {
    this(
        providers,
        vehicles,
        gps,
        encryptor,
        audit,
        connectors,
        new TransactionTemplate(transactions),
        Clock.systemUTC());
  }

  TrackingProviderService(
      TrackingProviderRepository providers,
      VehicleRepository vehicles,
      GpsService gps,
      TextEncryptor encryptor,
      AuditService audit,
      Collection<TrackingConnector> connectors,
      TransactionTemplate tx,
      Clock clock) {
    this.providers = providers;
    this.vehicles = vehicles;
    this.gps = gps;
    this.encryptor = encryptor;
    this.audit = audit;
    this.connectors =
        connectors.stream()
            .collect(Collectors.toMap(TrackingConnector::kind, Function.identity(), (a, b) -> a));
    this.tx = tx;
    this.clock = clock;
  }

  public List<TrackingProviderAdminResponse> list() {
    return tx.execute(
        status -> {
          List<Vehicle> all = vehicles.findAll();
          return providers.findAllByOrderByNameAsc().stream()
              .map(provider -> toResponse(provider, all))
              .toList();
        });
  }

  public TrackingProviderAdminResponse create(SaveTrackingProviderRequest request) {
    return save(null, request);
  }

  public TrackingProviderAdminResponse update(UUID id, SaveTrackingProviderRequest request) {
    return save(id, request);
  }

  private TrackingProviderAdminResponse save(UUID id, SaveTrackingProviderRequest request) {
    String passwordEnc = passwordEnc(request);
    try {
      return tx.execute(
          status -> {
            TrackingProvider provider =
                id == null ? new TrackingProvider(request.name().strip()) : find(id);
            provider.update(request.name().strip(), request.enabled());
            provider.connect(
                request.kind(),
                blankToNull(request.endpointUrl()),
                blankToNull(request.username()),
                passwordEnc,
                request.pollingEnabled() && request.kind() == Kind.ARVENTO,
                request.pollMinutes() == null ? 5 : request.pollMinutes());
            if (request.clearPassword() && passwordEnc == null) {
              provider.clearPassword();
            }
            TrackingProvider saved = providers.saveAndFlush(provider);
            audit.record(AuditEvent.TRACKING_PROVIDER_UPDATED, saved.getName(), null);
            return toResponse(saved, vehicles.findAll());
          });
    } catch (DataIntegrityViolationException ex) {
      throw new BusinessException(
          HttpStatus.CONFLICT,
          "TRACKING_PROVIDER_NAME_TAKEN",
          "Bu adla bir takip sağlayıcısı zaten var.");
    }
  }

  /** Araca bağlı sağlayıcı silinmez; önce araçların ayarı değiştirilir. */
  public void delete(UUID id) {
    tx.executeWithoutResult(
        status -> {
          TrackingProvider provider = find(id);
          long linked =
              vehicles.findAll().stream().filter(v -> id.equals(v.getTrackingProviderId())).count();
          if (linked > 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "TRACKING_PROVIDER_IN_USE",
                linked + " araç bu sağlayıcıya bağlı; önce araç ayarlarını değiştirin.");
          }
          provider.markDeleted();
          providers.save(provider);
          audit.record(AuditEvent.TRACKING_PROVIDER_UPDATED, provider.getName(), "silindi");
        });
  }

  /** Elle çekme (ekrandaki "Şimdi çek"): sonuç kaydedilir ve döner. */
  public TrackingPollResponse pollNow(UUID id) {
    TrackingProvider provider = tx.execute(status -> find(id));
    if (provider.getKind() != Kind.ARVENTO) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "TRACKING_PROVIDER_NOT_POLLABLE",
          "Bu sağlayıcı servisten çekilmez; konumlar içe aktarma ya da API ile gelir.");
    }
    return poll(provider);
  }

  /** Zamanı gelen sağlayıcıları çeker (zamanlanmış iş; kiracı bağlamı çağırandadır). */
  public int pollDue() {
    Instant now = clock.instant();
    List<TrackingProvider> due =
        tx.execute(
            status ->
                providers.findAllByOrderByNameAsc().stream().filter(p -> p.due(now)).toList());
    for (TrackingProvider provider : due) {
      poll(provider);
    }
    return due.size();
  }

  private TrackingPollResponse poll(TrackingProvider provider) {
    TrackingPollResponse response;
    try {
      TrackingConnector connector = connectors.get(provider.getKind());
      if (connector == null) {
        throw new TrackingException("Bu sağlayıcı türü için bağlantı yok.");
      }
      List<PolledPosition> polled = connector.fetchLatest(settings(provider));
      IngestResultResponse result = tx.execute(status -> ingest(provider.getId(), polled));
      String message =
          result.unknownVehicles() > 0
              ? result.unknownVehicles() + " cihaz hiçbir araçla eşleşmedi."
              : null;
      response =
          new TrackingPollResponse(
              true,
              message,
              polled.size(),
              result.stored(),
              result.duplicates(),
              result.unknownVehicles(),
              result.events());
    } catch (TrackingException ex) {
      log.warn("Takip sağlayıcısı {} çekilemedi: {}", provider.getId(), ex.getMessage());
      response = new TrackingPollResponse(false, ex.getMessage(), 0, 0, 0, 0, 0);
    } catch (RuntimeException ex) {
      log.warn("Takip sağlayıcısı {} çekilemedi", provider.getId(), ex);
      response =
          new TrackingPollResponse(
              false, "Beklenmeyen hata; sunucu günlüğüne bakın.", 0, 0, 0, 0, 0);
    }
    TrackingPollResponse done = response;
    tx.executeWithoutResult(
        status ->
            providers
                .findById(provider.getId())
                .ifPresent(
                    p -> {
                      p.recordPoll(
                          clock.instant(),
                          done.ok() ? PollStatus.OK : PollStatus.FAILED,
                          done.message(),
                          done.ok() ? done.stored() : null);
                      providers.save(p);
                    }));
    return done;
  }

  private IngestResultResponse ingest(UUID providerId, List<PolledPosition> polled) {
    List<Vehicle> all = vehicles.findAll();
    Map<String, Vehicle> byDevice = new HashMap<>();
    Map<String, Vehicle> byPlate = new HashMap<>();
    for (Vehicle v : all) {
      if (providerId.equals(v.getTrackingProviderId()) && v.getTrackingDeviceSerial() != null) {
        byDevice.put(key(v.getTrackingDeviceSerial()), v);
      }
      if (v.getTrackingProviderId() == null || providerId.equals(v.getTrackingProviderId())) {
        byPlate.putIfAbsent(plateKey(v.getPlate()), v);
      }
    }
    List<TrackedPosition> tracked = new ArrayList<>();
    int unknown = 0;
    for (PolledPosition p : polled) {
      Vehicle vehicle = p.deviceNo() == null ? null : byDevice.get(key(p.deviceNo()));
      if (vehicle == null && p.plate() != null) {
        vehicle = byPlate.get(plateKey(p.plate()));
      }
      if (vehicle == null) {
        unknown++;
        continue;
      }
      tracked.add(
          new TrackedPosition(
              vehicle,
              p.recordedAt(),
              p.latitude(),
              p.longitude(),
              p.speedKmh(),
              p.course(),
              p.odometerKm(),
              p.address()));
    }
    return gps.ingestTracked(tracked, unknown, providerId);
  }

  private ConnectionSettings settings(TrackingProvider provider) {
    String secret = null;
    String secret2 = null;
    if (provider.getPasswordEnc() != null) {
      String plain;
      try {
        plain = encryptor.decrypt(provider.getPasswordEnc());
      } catch (RuntimeException ex) {
        throw new TrackingException("Kayıtlı PIN çözülemedi; PIN'leri yeniden girin.");
      }
      int at = plain.indexOf(SEPARATOR);
      secret = at < 0 ? plain : plain.substring(0, at);
      secret2 = at < 0 ? null : plain.substring(at + 1);
    }
    return new ConnectionSettings(
        provider.getEndpointUrl(), provider.getUsername(), secret, secret2);
  }

  private String passwordEnc(SaveTrackingProviderRequest request) {
    boolean first = request.password() != null && !request.password().isEmpty();
    boolean second = request.password2() != null && !request.password2().isEmpty();
    if (!first && !second) {
      return null;
    }
    if (request.kind() == Kind.ARVENTO && first != second) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "TRACKING_PIN_PAIR_REQUIRED",
          "Arvento için PIN1 ve PIN2 birlikte girilmeli.");
    }
    if (request.password() != null && request.password().contains(SEPARATOR)
        || request.password2() != null && request.password2().contains(SEPARATOR)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "TRACKING_PIN_INVALID",
          "PIN geçersiz karakter içeriyor.");
    }
    String plain = first ? request.password() : "";
    if (second) {
      plain += SEPARATOR + request.password2();
    }
    return encryptor.encrypt(plain);
  }

  private TrackingProvider find(UUID id) {
    return providers
        .findById(id)
        .orElseThrow(
            () ->
                new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "TRACKING_PROVIDER_NOT_FOUND",
                    "Takip sağlayıcısı bulunamadı."));
  }

  private static TrackingProviderAdminResponse toResponse(
      TrackingProvider p, List<Vehicle> vehicles) {
    long linked = 0;
    long withDevice = 0;
    for (Vehicle v : vehicles) {
      if (p.getId().equals(v.getTrackingProviderId())) {
        linked++;
        if (v.getTrackingDeviceSerial() != null) {
          withDevice++;
        }
      }
    }
    return new TrackingProviderAdminResponse(
        p.getId(),
        p.getName(),
        p.getKind(),
        p.isEnabled(),
        p.getEndpointUrl(),
        p.getUsername(),
        p.getPasswordEnc() != null,
        p.isPollingEnabled(),
        p.getPollMinutes(),
        p.getLastPolledAt(),
        p.getLastStatus(),
        p.getLastMessage(),
        p.getLastCount(),
        linked,
        withDevice);
  }

  private static String key(String value) {
    return value.strip().toUpperCase(Locale.ROOT);
  }

  private static String plateKey(String plate) {
    return plate == null ? "" : plate.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
