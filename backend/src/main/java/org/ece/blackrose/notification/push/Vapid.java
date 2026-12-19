package org.ece.blackrose.notification.push;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.Signature;
import java.time.Instant;

/**
 * VAPID kimliği (RFC 8292): ES256 imzalı JWT; {@code Authorization: vapid t=<jwt>, k=<genel
 * anahtar>}. İmza JDK'nın P1363 biçimiyle (r||s, 64 bayt) üretilir; JWT bunu ister.
 */
public final class Vapid {

  private static final String HEADER =
      EcKeys.encode("{\"typ\":\"JWT\",\"alg\":\"ES256\"}".getBytes(StandardCharsets.UTF_8));

  private Vapid() {}

  /** Uç noktanın kökü (şema + sunucu): JWT "aud" değeri. */
  public static String audience(String endpoint) {
    URI uri = URI.create(endpoint);
    return uri.getScheme() + "://" + uri.getRawAuthority();
  }

  public static String jwt(KeyPair keys, String audience, String subject, Instant expiresAt) {
    String claims =
        "{\"aud\":\""
            + escape(audience)
            + "\",\"exp\":"
            + expiresAt.getEpochSecond()
            + ",\"sub\":\""
            + escape(subject)
            + "\"}";
    String signingInput = HEADER + "." + EcKeys.encode(claims.getBytes(StandardCharsets.UTF_8));
    try {
      Signature signer = Signature.getInstance("SHA256withECDSAinP1363Format");
      signer.initSign(keys.getPrivate());
      signer.update(signingInput.getBytes(StandardCharsets.US_ASCII));
      return signingInput + "." + EcKeys.encode(signer.sign());
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("VAPID imzası üretilemedi.", e);
    }
  }

  public static String authorization(String jwt, String publicKey) {
    return "vapid t=" + jwt + ", k=" + publicKey;
  }

  private static String escape(String value) {
    return value.replace("\\", "\\\\").replace("\"", "\\\"");
  }
}
