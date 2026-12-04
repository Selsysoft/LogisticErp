package org.ece.blackrose.integration.tracking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.ece.blackrose.fleet.domain.TrackingProvider.Kind;

/**
 * Araç takip sağlayıcısından son konumları çeker (DA-21a). Her tür için bir uygulama vardır;
 * uygulama ağ hatasında ya da beklenmeyen yanıtta {@link TrackingException} fırlatır.
 */
public interface TrackingConnector {

  Kind kind();

  List<PolledPosition> fetchLatest(ConnectionSettings settings);

  /** Bağlantı bilgisi; {@code secret} ve {@code secret2} çözülmüş hâldedir, günlüğe yazılmaz. */
  record ConnectionSettings(String endpointUrl, String username, String secret, String secret2) {
    @Override
    public String toString() {
      return "ConnectionSettings[endpointUrl=" + endpointUrl + ", username=" + username + "]";
    }
  }

  /**
   * Sağlayıcının verdiği konum. Araç cihaz numarasıyla ({@code deviceNo}), yoksa plakayla eşlenir.
   */
  record PolledPosition(
      String deviceNo,
      String plate,
      Instant recordedAt,
      BigDecimal latitude,
      BigDecimal longitude,
      BigDecimal speedKmh,
      Integer course,
      BigDecimal odometerKm,
      String address) {}

  /** Bağlantı ya da yanıt hatası; ileti kullanıcıya gösterilir (gizli bilgi içermez). */
  class TrackingException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public TrackingException(String message) {
      super(message);
    }

    public TrackingException(String message, Throwable cause) {
      super(message, cause);
    }
  }
}
