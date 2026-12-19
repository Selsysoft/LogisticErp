package org.ece.blackrose.notification.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** RFC 8291 bölüm 5 ve Ek A örneği: aynı anahtar ve tuzla birebir aynı ileti üretilmeli. */
class WebPushCryptoTest {

  private static final String AS_PUBLIC =
      "BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8";
  private static final String AS_PRIVATE = "yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw";
  private static final String UA_PUBLIC =
      "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
  private static final String SALT = "DGv6ra1nlYgDCS1FRnbzlw";
  private static final String AUTH = "BTBZMqHH6r4Tts7J_aSIgg";
  private static final String MESSAGE =
      "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27ml"
          + "mlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPT"
          + "pK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN";

  @Test
  void rfc8291ExampleIsReproducedExactly() {
    byte[] out =
        WebPushCrypto.encrypt(
            "When I grow up, I want to be a watermelon".getBytes(StandardCharsets.US_ASCII),
            EcKeys.decode(UA_PUBLIC),
            EcKeys.decode(AUTH),
            EcKeys.keyPair(EcKeys.decode(AS_PRIVATE), EcKeys.decode(AS_PUBLIC)),
            EcKeys.decode(SALT));
    assertThat(EcKeys.encode(out)).isEqualTo(MESSAGE);
  }

  @Test
  void freshEncryptionsDifferAndCarryHeader() {
    byte[] plain = "{\"title\":\"x\"}".getBytes(StandardCharsets.UTF_8);
    byte[] a = WebPushCrypto.encrypt(plain, EcKeys.decode(UA_PUBLIC), EcKeys.decode(AUTH));
    byte[] b = WebPushCrypto.encrypt(plain, EcKeys.decode(UA_PUBLIC), EcKeys.decode(AUTH));
    assertThat(a).isNotEqualTo(b);
    // tuz 16 + kayıt boyu 4 + anahtar boyu 1 + anahtar 65 + metin + ayıraç 1 + etiket 16
    assertThat(a).hasSize(86 + plain.length + 1 + 16);
    assertThat(a[20]).isEqualTo((byte) 65);
  }

  @Test
  void keysRoundTripThroughWebPushEncoding() {
    var pair = EcKeys.keyPair(EcKeys.decode(AS_PRIVATE), EcKeys.decode(AS_PUBLIC));
    assertThat(
            EcKeys.encode(
                EcKeys.uncompressed((java.security.interfaces.ECPublicKey) pair.getPublic())))
        .isEqualTo(AS_PUBLIC);
    assertThat(EcKeys.encode(EcKeys.raw((java.security.interfaces.ECPrivateKey) pair.getPrivate())))
        .isEqualTo(AS_PRIVATE);
  }
}
