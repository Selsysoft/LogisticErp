package org.ece.blackrose.notification.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class VapidTest {

  @Test
  void jwtIsSignedWithEs256AndCarriesAudienceExpiryAndSubject() throws Exception {
    KeyPair keys = EcKeys.generate();
    Instant exp = Instant.ofEpochSecond(1_900_000_000L);
    String jwt =
        Vapid.jwt(
            keys,
            Vapid.audience("https://fcm.googleapis.com/fcm/send/abc:def"),
            "mailto:destek@ornek.test",
            exp);
    String[] parts = jwt.split("\\.");
    assertThat(parts).hasSize(3);
    assertThat(new String(EcKeys.decode(parts[0]), StandardCharsets.UTF_8))
        .isEqualTo("{\"typ\":\"JWT\",\"alg\":\"ES256\"}");
    assertThat(new String(EcKeys.decode(parts[1]), StandardCharsets.UTF_8))
        .isEqualTo(
            "{\"aud\":\"https://fcm.googleapis.com\",\"exp\":1900000000,"
                + "\"sub\":\"mailto:destek@ornek.test\"}");
    byte[] signature = EcKeys.decode(parts[2]);
    assertThat(signature).hasSize(64);
    Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
    verifier.initVerify(keys.getPublic());
    verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
    assertThat(verifier.verify(signature)).isTrue();
  }

  @Test
  void audienceKeepsPortAndDropsPath() {
    assertThat(Vapid.audience("https://push.example.net:8443/push/x?y=1"))
        .isEqualTo("https://push.example.net:8443");
  }
}
