package org.ece.blackrose.notification.push;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;

/**
 * P-256 anahtarlarının Web Push biçimleri: genel anahtar 65 baytlık sıkıştırılmamış nokta (0x04 ||
 * X || Y), özel anahtar 32 baytlık d; ikisi de base64url. Yalnız JDK kriptosu kullanılır.
 */
public final class EcKeys {

  private static final int COORD = 32;
  private static final ECParameterSpec P256 = p256();

  private EcKeys() {}

  public static KeyPair generate() {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
      generator.initialize(new ECGenParameterSpec("secp256r1"));
      return generator.generateKeyPair();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("P-256 anahtarı üretilemedi.", e);
    }
  }

  public static ECPublicKey publicKey(byte[] uncompressed) {
    if (uncompressed.length != 1 + 2 * COORD || uncompressed[0] != 0x04) {
      throw new IllegalArgumentException("Genel anahtar 65 baytlık sıkıştırılmamış nokta olmalı.");
    }
    ECPoint point =
        new ECPoint(
            new BigInteger(1, Arrays.copyOfRange(uncompressed, 1, 1 + COORD)),
            new BigInteger(1, Arrays.copyOfRange(uncompressed, 1 + COORD, 1 + 2 * COORD)));
    try {
      return (ECPublicKey)
          KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(point, P256));
    } catch (GeneralSecurityException e) {
      throw new IllegalArgumentException("Geçersiz P-256 genel anahtarı.", e);
    }
  }

  public static ECPrivateKey privateKey(byte[] d) {
    try {
      return (ECPrivateKey)
          KeyFactory.getInstance("EC")
              .generatePrivate(new ECPrivateKeySpec(new BigInteger(1, d), P256));
    } catch (GeneralSecurityException e) {
      throw new IllegalArgumentException("Geçersiz P-256 özel anahtarı.", e);
    }
  }

  public static KeyPair keyPair(byte[] d, byte[] uncompressedPublic) {
    return new KeyPair(publicKey(uncompressedPublic), privateKey(d));
  }

  public static byte[] uncompressed(ECPublicKey key) {
    byte[] out = new byte[1 + 2 * COORD];
    out[0] = 0x04;
    fixed(key.getW().getAffineX(), out, 1);
    fixed(key.getW().getAffineY(), out, 1 + COORD);
    return out;
  }

  public static byte[] raw(ECPrivateKey key) {
    byte[] out = new byte[COORD];
    fixed(key.getS(), out, 0);
    return out;
  }

  public static byte[] decode(String base64url) {
    return Base64.getUrlDecoder().decode(base64url.strip());
  }

  public static String encode(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  /** Büyük sayıyı işaretsiz, sabit 32 baytla yazar. */
  static void fixed(BigInteger value, byte[] out, int offset) {
    byte[] bytes = value.toByteArray();
    int start = Math.max(0, bytes.length - COORD);
    int length = bytes.length - start;
    System.arraycopy(bytes, start, out, offset + COORD - length, length);
  }

  private static ECParameterSpec p256() {
    return ((ECPublicKey) generate().getPublic()).getParams();
  }

  /** VAPID anahtar çifti üretir: {@code java ... EcKeys} çıktısı ortam değişkenlerine yazılır. */
  public static void main(String[] args) {
    KeyPair pair = generate();
    System.out.println(
        "PUSH_VAPID_PUBLIC_KEY=" + encode(uncompressed((ECPublicKey) pair.getPublic())));
    System.out.println("PUSH_VAPID_PRIVATE_KEY=" + encode(raw((ECPrivateKey) pair.getPrivate())));
  }
}
