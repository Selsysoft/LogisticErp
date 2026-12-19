package org.ece.blackrose.notification.push;

import java.util.Map;

/**
 * Push servisine tek istek. Gerçeği {@link HttpPushGateway}; testte sahte geçit kullanılır.
 *
 * @return HTTP durum kodu (ağ hatasında -1)
 */
public interface PushGateway {

  int post(String endpoint, Map<String, String> headers, byte[] body);
}
