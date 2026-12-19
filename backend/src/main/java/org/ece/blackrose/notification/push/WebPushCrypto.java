package org.ece.blackrose.notification.push;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.security.interfaces.ECPublicKey;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Web Push ileti şifrelemesi (RFC 8291, içerik kodlaması "aes128gcm" RFC 8188): tek kayıt, kayıt
 * boyu 4096. Çıktı = başlık (tuz 16 · kayıt boyu 4 · anahtar boyu 1 · sunucu genel anahtarı 65) +
 * şifreli metin. Doğruluğu RFC 8291 Ek A örneğiyle sınanır.
 */
public final class WebPushCrypto {

  static final int RECORD_SIZE = 4096;
  private static final int SALT = 16;
  private static final int TAG = 16;
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final byte[] KEY_INFO = "WebPush: info\0".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] CEK_INFO =
      "Content-Encoding: aes128gcm\0".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] NONCE_INFO =
      "Content-Encoding: nonce\0".getBytes(StandardCharsets.US_ASCII);

  private WebPushCrypto() {}

  /** Her ileti için yeni geçici anahtar ve tuzla şifreler. */
  public static byte[] encrypt(byte[] plaintext, byte[] uaPublic, byte[] authSecret) {
    byte[] salt = new byte[SALT];
    RANDOM.nextBytes(salt);
    return encrypt(plaintext, uaPublic, authSecret, EcKeys.generate(), salt);
  }

  /** Sınanabilir biçim: sunucu anahtarı ve tuz dışarıdan verilir. */
  static byte[] encrypt(
      byte[] plaintext, byte[] uaPublic, byte[] authSecret, KeyPair server, byte[] salt) {
    if (plaintext.length + 1 + TAG > RECORD_SIZE) {
      throw new IllegalArgumentException("Bildirim içeriği tek kayda sığmıyor.");
    }
    try {
      byte[] asPublic = EcKeys.uncompressed((ECPublicKey) server.getPublic());
      KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
      agreement.init(server.getPrivate());
      agreement.doPhase(EcKeys.publicKey(uaPublic), true);
      byte[] ecdhSecret = agreement.generateSecret();

      byte[] prkKey = hmac(authSecret, ecdhSecret);
      byte[] ikm = hmac(prkKey, concat(KEY_INFO, uaPublic, asPublic, new byte[] {1}));
      byte[] prk = hmac(salt, ikm);
      byte[] cek = Arrays.copyOf(hmac(prk, concat(CEK_INFO, new byte[] {1})), 16);
      byte[] nonce = Arrays.copyOf(hmac(prk, concat(NONCE_INFO, new byte[] {1})), 12);

      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(
          Cipher.ENCRYPT_MODE, new SecretKeySpec(cek, "AES"), new GCMParameterSpec(TAG * 8, nonce));
      // Son kayıt ayıracı 0x02; dolgu yok.
      byte[] ciphertext = cipher.doFinal(concat(plaintext, new byte[] {2}));

      return ByteBuffer.allocate(SALT + 4 + 1 + asPublic.length + ciphertext.length)
          .put(salt)
          .putInt(RECORD_SIZE)
          .put((byte) asPublic.length)
          .put(asPublic)
          .put(ciphertext)
          .array();
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException("Bildirim şifrelenemedi.", e);
    }
  }

  static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(key, "HmacSHA256"));
    return mac.doFinal(data);
  }

  static byte[] concat(byte[]... parts) {
    int length = 0;
    for (byte[] part : parts) {
      length += part.length;
    }
    ByteBuffer buffer = ByteBuffer.allocate(length);
    for (byte[] part : parts) {
      buffer.put(part);
    }
    return buffer.array();
  }
}
