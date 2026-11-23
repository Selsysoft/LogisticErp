package org.ece.blackrose.fleet.asset;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.UUID;
import org.ece.blackrose.fleet.asset.AssetTypes.AssignmentStatus;
import org.ece.blackrose.fleet.service.LedgerEntry;
import org.ece.blackrose.fleet.service.LedgerEntryType;
import org.junit.jupiter.api.Test;

class AssetLedgerSourceTest {

  private static final UUID ID = UUID.randomUUID();
  private static final UUID VEHICLE = UUID.randomUUID();

  @Test
  void acikZimmetTekAdetBilgiSatiri() {
    LedgerEntry entry =
        AssetLedgerSource.entry(
            new Object[] {
              ID,
              LocalDate.of(2026, 11, 1),
              VEHICLE,
              "34AB01",
              null,
              null,
              "Telsiz",
              1,
              "TS-1",
              "ACTIVE",
              null
            });
    assertThat(entry.type()).isEqualTo(LedgerEntryType.ASSET_ASSIGNMENT);
    assertThat(entry.description()).isEqualTo("Zimmet: Telsiz");
    assertThat(entry.reference()).isEqualTo("TS-1");
    assertThat(entry.amountTl()).isNull();
    assertThat(entry.status()).isEqualTo("ACTIVE");
    assertThat(entry.vehicleId()).isEqualTo(VEHICLE);
    assertThat(entry.driverId()).isNull();
    assertThat(LedgerEntryType.ASSET_ASSIGNMENT.isExpense()).isFalse();
  }

  @Test
  void kapanmisZimmetAdetVeKapanisTarihiyle() {
    LedgerEntry entry =
        AssetLedgerSource.entry(
            new Object[] {
              ID.toString(),
              java.sql.Date.valueOf("2026-10-01"),
              null,
              null,
              VEHICLE.toString(),
              "Sürücü",
              "Zincir",
              3L,
              null,
              "LOST",
              "2026-11-05"
            });
    assertThat(entry.id()).isEqualTo(ID);
    assertThat(entry.date()).isEqualTo(LocalDate.of(2026, 10, 1));
    assertThat(entry.description()).isEqualTo("Zimmet: Zincir × 3 · Kayıp 05.11.2026");
    assertThat(entry.reference()).isNull();
    assertThat(entry.driverName()).isEqualTo("Sürücü");
    assertThat(entry.status()).isEqualTo("LOST");
  }

  @Test
  void kapanisTarihiYoksaYalnizDurum() {
    LedgerEntry entry =
        AssetLedgerSource.entry(
            new Object[] {
              ID,
              LocalDate.of(2026, 11, 1),
              null,
              null,
              null,
              null,
              "Tüp",
              1,
              null,
              "SCRAPPED",
              null
            });
    assertThat(entry.description()).isEqualTo("Zimmet: Tüp · Hurda");
    assertThat(AssignmentStatus.SCRAPPED.writesOff()).isTrue();
    assertThat(AssignmentStatus.RETURNED.writesOff()).isFalse();
    assertThat(AssignmentStatus.RETURNED.label()).isEqualTo("İade");
  }
}
