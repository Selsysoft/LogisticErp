package org.ece.blackrose.integration.tracking;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import org.ece.blackrose.integration.tracking.TrackingConnector.TrackingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Kiracının yazdığı servis adresini denetler (DA-21a): yalnız http/https ve kamuya açık sunucu. İç
 * ağ, yerel ve bağlantı-yerel adresler sunucunun iç servislerine istek atılmasını önlemek için
 * reddedilir; kendi sunucusunda Arvento kullanan kurulum için {@code
 * app.tracking.allow-private-hosts=true} açılır.
 */
@Component
public class TrackingEndpointGuard {

  private final boolean allowPrivateHosts;

  public TrackingEndpointGuard(
      @Value("${app.tracking.allow-private-hosts:false}") boolean allowPrivateHosts) {
    this.allowPrivateHosts = allowPrivateHosts;
  }

  /** Adres biçimini denetler; uygun değilse ileti kullanıcıya gösterilir. */
  public URI check(String url) {
    URI uri;
    try {
      uri = URI.create(url.strip());
    } catch (IllegalArgumentException ex) {
      throw new TrackingException("Servis adresi geçersiz.");
    }
    String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
    if (!scheme.equals("http") && !scheme.equals("https") || uri.getHost() == null) {
      throw new TrackingException("Servis adresi http:// ya da https:// ile başlamalı.");
    }
    if (uri.getUserInfo() != null) {
      throw new TrackingException("Servis adresinde kullanıcı bilgisi olamaz.");
    }
    if (!allowPrivateHosts) {
      InetAddress[] addresses;
      try {
        addresses = InetAddress.getAllByName(uri.getHost());
      } catch (UnknownHostException ex) {
        throw new TrackingException("Servis sunucusu bulunamadı: " + uri.getHost());
      }
      for (InetAddress address : addresses) {
        if (address.isAnyLocalAddress()
            || address.isLoopbackAddress()
            || address.isSiteLocalAddress()
            || address.isLinkLocalAddress()
            || address.isMulticastAddress()
            || isUniqueLocal(address)) {
          throw new TrackingException("Servis adresi iç ağa işaret ediyor; izin verilmez.");
        }
      }
    }
    return uri;
  }

  private static boolean isUniqueLocal(InetAddress address) {
    byte[] raw = address.getAddress();
    return raw.length == 16 && (raw[0] & 0xfe) == 0xfc;
  }
}
