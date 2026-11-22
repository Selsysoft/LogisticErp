package org.ece.blackrose.identity.security;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Kişisel veri (T.C. no, adres, IBAN, hesap no) şifreleme anahtarı; 2FA anahtarından ({@code
 * TOTP_ENCRYPTION_KEY}) ayrıdır (P5-B3, 0.17). {@code previousKey} yalnız anahtar döndürme
 * sırasında verilir: eski anahtarla yazılmış şifreli metinler okunur ve açılışta {@link
 * PersonalDataRekeyRunner} tarafından yeni anahtarla yeniden yazılır (docs/URETIM_KURULUM.md).
 *
 * @param key {@code PII_ENCRYPTION_KEY}; zorunlu, en az 32 bayt
 * @param previousKey {@code PII_ENCRYPTION_KEY_PREVIOUS}; isteğe bağlı
 */
@ConfigurationProperties("app.security.pii")
public record PersonalDataKeyProperties(String key, String previousKey) {

  private static final int MIN_SECRET_BYTES = 32;

  public PersonalDataKeyProperties {
    requireSecret("PII_ENCRYPTION_KEY", key);
    if (previousKey == null || previousKey.isBlank()) {
      previousKey = null;
    } else {
      requireSecret("PII_ENCRYPTION_KEY_PREVIOUS", previousKey);
      if (previousKey.equals(key)) {
        throw new IllegalStateException(
            "PII_ENCRYPTION_KEY_PREVIOUS ile PII_ENCRYPTION_KEY aynı olamaz.");
      }
    }
  }

  private static void requireSecret(String name, String value) {
    if (value == null || value.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
      throw new IllegalStateException(name + " en az " + MIN_SECRET_BYTES + " bayt olmalıdır.");
    }
  }

  /** Anahtarlar loglara düşmesin. */
  @Override
  public String toString() {
    return "PersonalDataKeyProperties[key=****, previousKey="
        + (previousKey == null ? "yok" : "****")
        + "]";
  }
}
