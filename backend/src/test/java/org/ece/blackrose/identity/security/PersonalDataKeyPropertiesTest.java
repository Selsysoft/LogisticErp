package org.ece.blackrose.identity.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PersonalDataKeyPropertiesTest {

  private static final String KEY = "test-kisisel-veri-anahtari-en-az-32-bayt";

  // Kabul (3): anahtar tanımsız ya da kısaysa bağlama (açılış) açık hatayla durur.
  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"kisa-anahtar"})
  void anahtarTanimsizYaDaKisaysaAcilisDurur(String key) {
    assertThatThrownBy(() -> new PersonalDataKeyProperties(key, null))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("PII_ENCRYPTION_KEY en az 32 bayt");
  }

  @Test
  void oncekiAnahtarBosOlabilir() {
    assertThat(new PersonalDataKeyProperties(KEY, null).previousKey()).isNull();
    assertThat(new PersonalDataKeyProperties(KEY, "  ").previousKey()).isNull();
    assertThat(new PersonalDataKeyProperties(KEY, "").previousKey()).isNull();
  }

  @Test
  void oncekiAnahtarKisaysaYaDaYeniyleAyniysaAcilisDurur() {
    assertThatThrownBy(() -> new PersonalDataKeyProperties(KEY, "kisa"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("PII_ENCRYPTION_KEY_PREVIOUS");
    assertThatThrownBy(() -> new PersonalDataKeyProperties(KEY, KEY))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("aynı olamaz");
  }

  @Test
  void toStringAnahtarYazmaz() {
    assertThat(new PersonalDataKeyProperties(KEY, KEY + "-eski").toString()).doesNotContain(KEY);
  }
}
