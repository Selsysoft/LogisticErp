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
}
