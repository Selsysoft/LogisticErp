package org.ece.blackrose.identity.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.Map;
import java.util.UUID;
import org.ece.blackrose.finance.AccountTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;

/**
 * P5-B3 kabul (1)–(2): 2FA (totp) anahtarıyla yazılmış eski kişisel veri şifreli metinleri
 * çalıştırıcıdan sonra ayrı kişisel veri anahtarıyla çözülür; ikinci koşu bir şey değiştirmez; hash
 * değerleri dokunulmaz.
 */
class PersonalDataRekeyIT extends AccountTestSupport {

  // application-test.yml app.security.totp-key: eski şifreli metinler bu anahtarla yazılmıştı.
  private static final TextEncryptor LEGACY =
      Encryptors.delux(
          "test-only-totp-key-with-at-least-32-bytes", PersonalDataProtector.PII_SALT_HEX);

  @Autowired PersonalDataProtector protector;
  @Autowired PersonalDataRekeyRunner runner;

  @Test
  void eskiAnahtarliKayitlarYeniAnahtarlaSifrelenirVeIkinciKosuDegistirmez() throws Exception {
    String t = "pii-" + Long.toString(System.nanoTime(), 36);
    createTenant(t);
    String schema = tenants.findByCode(t).orElseThrow().getSchemaName();
    UUID legacy = account(t, "C1");
    UUID current = account(t, "C2");
    UUID empty = account(t, "C3");
    String hash = protector.hash("10000000146");
    jdbc.update(
        "update \"%s\".account set address_enc = ?, tax_number_enc = ?, tax_number_hash = ?,"
                .formatted(schema)
            + " tax_number_masked = '*******0146' where id = ?",
        LEGACY.encrypt("Bağdat Cad. No:1"),
        LEGACY.encrypt("10000000146"),
        hash,
        legacy);
    String currentCipher = protector.encrypt("Yeni Adres");
    jdbc.update(
        "update \"%s\".account set address_enc = ? where id = ?".formatted(schema),
        currentCipher,
        current);
    assertThat(protector.decrypt(LEGACY.encrypt("x"))).isEqualTo("x");

    // Eski anahtarlı iki alan yeniden şifrelenir; yeni anahtarlı ve boş alanlar dokunulmaz.
    assertThat(runner.rekey(schema)).isEqualTo(2);

    Map<String, Object> row = row(schema, legacy);
    assertThat((String) row.get("address_enc")).startsWith(protector.currentPrefix());
    assertThat((String) row.get("tax_number_enc")).startsWith(protector.currentPrefix());
    assertThat(protector.decrypt((String) row.get("address_enc"))).isEqualTo("Bağdat Cad. No:1");
    assertThat(protector.decrypt((String) row.get("tax_number_enc"))).isEqualTo("10000000146");
    assertThat(row.get("tax_number_hash")).isEqualTo(hash);
    assertThat(row(schema, current).get("address_enc")).isEqualTo(currentCipher);
    assertThat(row(schema, empty).get("address_enc")).isNull();

    // Kabul (2): ikinci koşu bir şey değiştirmez.
    assertThat(runner.rekey(schema)).isZero();
    assertThat(row(schema, legacy)).isEqualTo(row);
    // Tüm kiracıları dolaşan yol da bu kiracıda bir şey bulmaz.
    runner.rekeyAll();
    assertThat(row(schema, legacy)).isEqualTo(row);
  }

  private Map<String, Object> row(String schema, UUID id) {
    return jdbc.queryForMap(
        "select address_enc, tax_number_enc, tax_number_hash from \"%s\".account where id = ?"
            .formatted(schema),
        id);
  }

  private UUID account(String t, String code) throws Exception {
    return UUID.fromString(
        id(
            sendJson(
                t,
                null,
                post(FINANCE + "/accounts"),
                Map.of("code", code, "name", "Cari " + code, "type", "CUSTOMER"))));
  }
}
