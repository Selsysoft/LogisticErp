package org.ece.blackrose.notification.push;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Web Push VAPID ayarları (sofor.md SFR-F02-002). İki anahtar da verilmezse push kapalıdır; anahtar
 * çifti {@link EcKeys#main} ile üretilir, repoya girmez.
 */
@ConfigurationProperties("app.push")
public record PushProperties(String vapidPublicKey, String vapidPrivateKey, String subject) {

  public boolean enabled() {
    return vapidPublicKey != null
        && !vapidPublicKey.isBlank()
        && vapidPrivateKey != null
        && !vapidPrivateKey.isBlank();
  }
}
