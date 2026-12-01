package org.ece.blackrose.fleet.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.ece.blackrose.fleet.domain.FleetTypes.BodyType;
import org.ece.blackrose.fleet.domain.FleetTypes.Ownership;
import org.ece.blackrose.fleet.domain.FleetTypes.VehicleKind;
import org.junit.jupiter.api.Test;

class FleetImportServiceTest {

  @Test
  void basliklarYildizNoktaVeTurkceHarftenArindirilir() {
    assertThat(FleetImportService.columnKey("T.C. kimlik no")).isEqualTo("TC_KIMLIK_NO");
    assertThat(FleetImportService.columnKey(" Plaka* ")).isEqualTo("PLAKA");
    assertThat(FleetImportService.columnKey("İş yeri kodu*")).isEqualTo("IS_YERI_KODU");
    assertThat(FleetImportService.columnKey("Soğutmalı")).isEqualTo("SOGUTMALI");
  }

  @Test
  void secenekKoduYaDaTurkceAdiylaOkunur() {
    assertThat(FleetImportService.KINDS.get(FleetImportService.columnKey("Çekici")))
        .isEqualTo(VehicleKind.TRACTOR);
    assertThat(FleetImportService.KINDS.get(FleetImportService.columnKey("trailer")))
        .isEqualTo(VehicleKind.TRAILER);
    assertThat(FleetImportService.OWNERSHIPS.get(FleetImportService.columnKey("Öz mal")))
        .isEqualTo(Ownership.OWNED);
    assertThat(FleetImportService.BODY_TYPES.get(FleetImportService.columnKey("Kapalı kasa")))
        .isEqualTo(BodyType.BOX);
    assertThat(FleetImportService.BOOLEANS.get(FleetImportService.columnKey("Hayır"))).isFalse();
    assertThat(FleetImportService.KINDS.get(FleetImportService.columnKey("Uçak"))).isNull();
  }

  @Test
  void plakaBoslukluVeKucukHarfliYazimdaAynidir() {
    assertThat(FleetImportService.plate("34 ab 123")).isEqualTo("34AB123");
  }

  /** Paket 15 K3: müşteri Excel başlıkları şablon sütunlarına takma adla eşlenir. */
  @Test
  void musteriBasliklariSablonSutununaEslenir() {
    assertThat(FleetImportService.vehicleHeaderKey("TAKILAN EMTİA (MOTOR)"))
        .isEqualTo("SOGUTUCU_MODEL");
    assertThat(FleetImportService.vehicleHeaderKey("Thermoking kimde takıldığı"))
        .isEqualTo("SOGUTUCU_MARKA");
    assertThat(FleetImportService.vehicleHeaderKey("Firma")).isEqualTo("KAYITLI_FIRMA");
    assertThat(FleetImportService.vehicleHeaderKey("l2 firma")).isEqualTo("L2_FIRMASI");
    assertThat(FleetImportService.vehicleHeaderKey("Şase no")).isEqualTo("SASI_NO");
    assertThat(FleetImportService.vehicleHeaderKey("Seri no")).isEqualTo("RUHSAT_SERI_NO");
    assertThat(FleetImportService.vehicleHeaderKey("Muayene tarihi")).isEqualTo("MUAYENE_BITIS");
    assertThat(FleetImportService.vehicleHeaderKey("Trafik bitiş tarihi"))
        .isEqualTo("TRAFIK_SIGORTASI_BITIS");
    assertThat(FleetImportService.vehicleHeaderKey("Kasko bitiş tarihi")).isEqualTo("KASKO_BITIS");
    assertThat(FleetImportService.vehicleHeaderKey("CMR")).isEqualTo("CMR_SIGORTACISI");
    // Takma adı olmayan başlık olduğu gibi anahtarlanır.
    assertThat(FleetImportService.vehicleHeaderKey("Plaka*")).isEqualTo("PLAKA");
  }
}
