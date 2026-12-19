package org.ece.blackrose.notification.push;

import java.net.URI;
import java.util.List;
import java.util.Locale;

/**
 * Abonelik adresinin izinli push servislerinden birine ait olması (sunucu tarafı istek
 * sahteciliğine karşı): yalnız https ve bilinen tarayıcı push servisleri.
 */
public final class PushEndpoints {

  private static final List<String> HOSTS =
      List.of(
          "fcm.googleapis.com",
          "android.googleapis.com",
          "updates.push.services.mozilla.com",
          "web.push.apple.com");

  private static final List<String> SUFFIXES =
      List.of(".push.apple.com", ".notify.windows.com", ".push.services.mozilla.com");

  private PushEndpoints() {}

  public static boolean allowed(String endpoint) {
    if (endpoint == null || endpoint.length() > 1000) {
      return false;
    }
    URI uri;
    try {
      uri = URI.create(endpoint);
    } catch (IllegalArgumentException e) {
      return false;
    }
    if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
      return false;
    }
    if (uri.getPort() != -1 && uri.getPort() != 443) {
      return false;
    }
    String host = uri.getHost().toLowerCase(Locale.ROOT);
    return HOSTS.contains(host) || SUFFIXES.stream().anyMatch(host::endsWith);
  }
}
