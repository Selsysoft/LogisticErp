package org.ece.blackrose.identity.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Duration;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.ece.blackrose.identity.security.PersonalDataProtector.TaxIdentity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.crypto.encrypt.Encryptors;

class PersonalDataProtectorTest {

  private static final String KEY = "test-totp-anahtari-en-az-32-bayt-uzunlukta";

  private static final String PII_KEY = "test-kisisel-veri-anahtari-en-az-32-bayt";
  private static final String OLD_PII_KEY = "eski-kisisel-veri-anahtari-en-az-32-bayt";

  private final PersonalDataProtector protector =
      new PersonalDataProtector(properties(KEY), keys(PII_KEY, null));

  @Test
  void sifreleVeCozGidisDonus() {
    String cipher = protector.encrypt("Bağdat Cad. No:1");

    assertThat(cipher).isNotEqualTo("Bağdat Cad. No:1");
    assertThat(protector.decrypt(cipher)).isEqualTo("Bağdat Cad. No:1");
    // Aynı girdi farklı şifreli metin verir (rastgele IV).
    assertThat(protector.encrypt("Bağdat Cad. No:1")).isNotEqualTo(cipher);
  }

  @Test
  void bosDegerSifrelenmez() {
    assertThat(protector.encrypt(null)).isNull();
    assertThat(protector.encrypt("  ")).isNull();
    assertThat(protector.decrypt(null)).isNull();
  }

  @Test
  void binKarakterlikTurkceAdresTextKolonunaSigarVeGeriCozulur() {
    String address = "ğüşİöçĞÜŞıÖÇ ".repeat(80).substring(0, 1000);
    assertThat(address).hasSize(1000);

    String cipher = protector.encrypt(address);

    assertThat(protector.decrypt(cipher)).isEqualTo(address);
    assertThat(cipher).doesNotContain("ğüş");
    // AES-GCM onaltılık: 2 × (tuz + IV + UTF-8 bayt + etiket); TEXT kolon sınırsızdır, eski 500
    // karakterlik VARCHAR'a sığmazdı.
    assertThat(cipher.length()).isGreaterThan(500).isLessThan(5000);
  }

  @Test
  void hashSabitVeAnahtaraBagli() {
    String hash = protector.hash("TR330006100519786457841326");

    assertThat(hash).hasSize(64).matches("[0-9a-f]{64}");
    assertThat(protector.hash("TR330006100519786457841326")).isEqualTo(hash);
    assertThat(protector.hash("TR330006100519786457841327")).isNotEqualTo(hash);
    PersonalDataProtector other =
        new PersonalDataProtector(
            properties("baska-bir-anahtar-en-az-32-bayt-uzunlukta"), keys(PII_KEY, null));
    assertThat(other.hash("TR330006100519786457841326")).isNotEqualTo(hash);
  }

  @Test
  void hashKisiselVeriAnahtarindanBagimsizdir() {
    // "blackrose:pii-hash:v1" bağlamı ve totp anahtarı korunur: T.C. araması anahtar
    // ayrıldıktan ve döndürüldükten sonra da aynı hash'i bulur.
    PersonalDataProtector rotated =
        new PersonalDataProtector(properties(KEY), keys(OLD_PII_KEY, PII_KEY));

    assertThat(rotated.hash("10000000146")).isEqualTo(protector.hash("10000000146"));
    assertThat(protector.hash("10000000146")).isEqualTo(expectedHash(KEY, "10000000146"));
  }

  @Test
  void yeniSifreliMetinAnahtarKimligiOnekiTasir() {
    String cipher = protector.encrypt("Bağdat Cad.");

    assertThat(cipher).startsWith(protector.currentPrefix());
    assertThat(protector.currentPrefix()).matches("pii:[0-9a-f]{8}:");
    assertThat(protector.needsRekey(cipher)).isFalse();
    assertThat(protector.needsRekey(null)).isFalse();
  }

  @Test
  void eskiTotpAnahtarliSifreliMetinCozulurVeYenidenSifrelenir() {
    String legacy = Encryptors.delux(KEY, PersonalDataProtector.PII_SALT_HEX).encrypt("Adres 1");

    assertThat(protector.needsRekey(legacy)).isTrue();
    assertThat(protector.decrypt(legacy)).isEqualTo("Adres 1");
    String rekeyed = protector.rekey(legacy);
    assertThat(rekeyed).startsWith(protector.currentPrefix());
    assertThat(protector.decrypt(rekeyed)).isEqualTo("Adres 1");
    assertThat(protector.rekey(null)).isNull();
  }

  @Test
  void anahtarDondurmeOncekiAnahtarlaSifreliMetniCozer() {
    PersonalDataProtector old = new PersonalDataProtector(properties(KEY), keys(OLD_PII_KEY, null));
    String cipher = old.encrypt("TR330006100519786457841326");
    PersonalDataProtector rotated =
        new PersonalDataProtector(properties(KEY), keys(PII_KEY, OLD_PII_KEY));

    assertThat(rotated.currentPrefix()).isEqualTo(protector.currentPrefix());
    assertThat(rotated.needsRekey(cipher)).isTrue();
    assertThat(rotated.decrypt(cipher)).isEqualTo("TR330006100519786457841326");
    assertThat(protector.decrypt(rotated.rekey(cipher))).isEqualTo("TR330006100519786457841326");
  }

  @Test
  void bilinmeyenAnahtarKimligiAcikHataVerir() {
    String cipher =
        new PersonalDataProtector(properties(KEY), keys(OLD_PII_KEY, null)).encrypt("Adres");

    assertThatThrownBy(() -> protector.decrypt(cipher))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("PII_ENCRYPTION_KEY_PREVIOUS")
        .hasMessageNotContaining("Adres");
    assertThatThrownBy(() -> protector.decrypt("pii:bozuk"))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void kisiselVeriAnahtari2faAnahtariylaAyniOlamaz() {
    assertThatThrownBy(() -> new PersonalDataProtector(properties(KEY), keys(KEY, null)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("TOTP_ENCRYPTION_KEY");
    assertThatThrownBy(() -> new PersonalDataProtector(properties(KEY), keys(PII_KEY, KEY)))
        .isInstanceOf(IllegalStateException.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"TR330006100519786457841326", "DE89370400440532013000"})
  void gecerliIban(String iban) {
    assertThat(PersonalDataProtector.isValidIban(iban)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        // son hane değişmiş (mod-97 tutmaz)
        "TR330006100519786457841327",
        // TR 26 hane değil
        "TR33000610051978645784132",
        // biçim: ülke kodu harf değil
        "1R330006100519786457841326",
        // çok kısa
        "DE8937040044",
        ""
      })
  void gecersizIban(String iban) {
    assertThat(PersonalDataProtector.isValidIban(iban)).isFalse();
  }

  @Test
  void nullIbanGecersizdir() {
    assertThat(PersonalDataProtector.isValidIban(null)).isFalse();
  }

  @Test
  void ibanNormalizeVeMaske() {
    String normalized = PersonalDataProtector.normalizeIban(" tr33 0006-1005 1978 6457 8413 26 ");

    assertThat(normalized).isEqualTo("TR330006100519786457841326");
    assertThat(PersonalDataProtector.isValidIban(normalized)).isTrue();
    assertThat(PersonalDataProtector.maskIban(normalized)).isEqualTo("TR33 **** 1326");
    assertThat(PersonalDataProtector.maskIban("TR33")).isEqualTo("****");
    assertThat(PersonalDataProtector.maskIban(null)).isNull();
    assertThat(PersonalDataProtector.normalizeIban(null)).isNull();
  }

  @Test
  void hesapNoVeVergiNoMaskesi() {
    assertThat(PersonalDataProtector.maskAccountNumber("12345678")).isEqualTo("****5678");
    assertThat(PersonalDataProtector.maskAccountNumber("1234")).isEqualTo("****");
    assertThat(PersonalDataProtector.maskAccountNumber(null)).isNull();
    assertThat(PersonalDataProtector.maskTaxNumber("12345678901")).isEqualTo("*******8901");
    assertThat(PersonalDataProtector.maskTaxNumber("123")).isEqualTo("****");
    assertThat(PersonalDataProtector.maskTaxNumber(null)).isNull();
  }

  @Test
  void onBirHaneTcknSifrelenirHashlenirMaskelenir() {
    TaxIdentity identity = protector.taxIdentity(" 10000000146 ");

    assertThat(identity.plain()).isNull();
    assertThat(identity.enc()).doesNotContain("10000000146");
    assertThat(protector.decrypt(identity.enc())).isEqualTo("10000000146");
    assertThat(identity.hash()).isEqualTo(protector.hash("10000000146"));
    assertThat(identity.masked()).isEqualTo("*******0146");
  }

  @Test
  void onHaneVknDuzKalir() {
    TaxIdentity identity = protector.taxIdentity("1234567890");

    assertThat(identity).isEqualTo(new TaxIdentity("1234567890", null, null, null));
  }

  @Test
  void bosVergiNoHepsiNull() {
    assertThat(protector.taxIdentity(null)).isEqualTo(new TaxIdentity(null, null, null, null));
    assertThat(protector.taxIdentity("   ")).isEqualTo(new TaxIdentity(null, null, null, null));
  }

  private static PersonalDataKeyProperties keys(String key, String previous) {
    return new PersonalDataKeyProperties(key, previous);
  }

  private static String expectedHash(String totpKey, String value) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(totpKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      byte[] derived = mac.doFinal("blackrose:pii-hash:v1".getBytes(StandardCharsets.UTF_8));
      mac.init(new SecretKeySpec(derived, "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException ex) {
      throw new IllegalStateException(ex);
    }
  }

  private static SecurityProperties properties(String totpKey) {
    return new SecurityProperties(
        "jwt-gizli-anahtari-en-az-32-bayt-uzunlukta-olmali",
        totpKey,
        Duration.ofMinutes(15),
        Duration.ofDays(7),
        Duration.ofHours(1),
        "http://localhost:5173",
        "noreply@blackrose.test",
        "saas@blackrose.test",
        "Test-Admin-12345",
        false);
  }
}
