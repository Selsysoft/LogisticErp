package org.ece.blackrose.shipment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.shipment.domain.ShipmentTypes.MovementEffect;
import org.ece.blackrose.shipment.domain.ShipmentTypes.MovementType;
import org.ece.blackrose.shipment.service.ShipmentMovementService.Raw;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentMovementListResponse;
import org.ece.blackrose.shipment.web.ShipmentDtos.ShipmentMovementResponse;
import org.junit.jupiter.api.Test;

class ShipmentMovementServiceTest {

  private static final LocalDate DAY = LocalDate.of(2026, 11, 20);
  private static final Instant AT = Instant.parse("2026-11-20T09:00:00Z");

  @Test
  void tersKayitEsliSatirUretirToplamdaSifirlanirSiralanir() {
    UUID invoice = UUID.randomUUID();
    UUID cost = UUID.randomUUID();
    UUID collection = UUID.randomUUID();
    List<Raw> raws =
        List.of(
            raw(
                "SETTLEMENT",
                collection,
                MovementType.COLLECTION,
                DAY,
                "300",
                null,
                null,
                MovementEffect.NONE),
            raw(
                "TRIP_COST",
                cost,
                MovementType.TRIP_COST,
                DAY.minusDays(1),
                "200",
                DAY.plusDays(1),
                "Hatalı",
                MovementEffect.COST),
            raw(
                "FREIGHT_INVOICE",
                invoice,
                MovementType.FREIGHT_INVOICE,
                DAY,
                "1000",
                null,
                null,
                MovementEffect.REVENUE));

    ShipmentMovementListResponse list = ShipmentMovementService.assemble(raws, null, " ", true);

    assertThat(list.items()).hasSize(4);
    assertThat(list.items().get(0).sourceId()).isEqualTo(cost);
    ShipmentMovementResponse reversal = list.items().get(3);
    assertThat(reversal.reversal()).isTrue();
    assertThat(reversal.id()).isEqualTo("TRIP_COST:" + cost + ":R");
    assertThat(reversal.pairId()).isEqualTo("TRIP_COST:" + cost);
    assertThat(list.items().get(0).pairId()).isEqualTo(reversal.id());
    assertThat(reversal.amount()).isEqualByComparingTo("-200");
    assertThat(reversal.status()).isEqualTo("REVERSAL");
    assertThat(reversal.description()).isEqualTo("Hatalı");
    assertThat(list.revenueTl()).isEqualByComparingTo("1000");
    assertThat(list.costTl()).isEqualByComparingTo("0");
    assertThat(list.marginTl()).isEqualByComparingTo("1000");
    assertThat(list.typeCounts()).hasSize(3);
  }

  @Test
  void suzgecAramaVeMaske() {
    UUID cost = UUID.randomUUID();
    List<Raw> raws =
        List.of(
            raw(
                "TRIP_COST",
                cost,
                MovementType.TRIP_COST,
                DAY,
                "200",
                DAY,
                null,
                MovementEffect.COST),
            raw(
                "FREIGHT_INVOICE",
                UUID.randomUUID(),
                MovementType.FREIGHT_INVOICE,
                null,
                null,
                null,
                null,
                MovementEffect.REVENUE));

    ShipmentMovementListResponse filtered =
        ShipmentMovementService.assemble(raws, List.of(MovementType.TRIP_COST), "İPTAL", true);
    assertThat(filtered.items()).hasSize(1);
    assertThat(filtered.items().get(0).description()).isEqualTo("İptal kayıt");
    assertThat(filtered.costTl()).isEqualByComparingTo("-200");
    assertThat(filtered.typeCounts()).hasSize(2);

    ShipmentMovementListResponse byAccount =
        ShipmentMovementService.assemble(raws, List.of(), "cari", true);
    assertThat(byAccount.items()).hasSize(3);

    ShipmentMovementListResponse masked = ShipmentMovementService.assemble(raws, null, null, false);
    assertThat(masked.items()).allSatisfy(item -> assertThat(item.amount()).isNull());
    assertThat(masked.items()).allSatisfy(item -> assertThat(item.tlAmount()).isNull());
    assertThat(masked.revenueTl()).isNull();
    assertThat(masked.costTl()).isNull();
    assertThat(masked.marginTl()).isNull();
    // Tarihsiz satır sona.
    assertThat(masked.items().get(2).type()).isEqualTo(MovementType.FREIGHT_INVOICE);
  }

  @Test
  void hamSatirTurleriDonusturulur() {
    UUID id = UUID.randomUUID();
    Object[] row = {
      "SETTLEMENT",
      id.toString(),
      "COLLECTION",
      "CASH",
      null,
      Timestamp.from(AT),
      "Tahsilat",
      null,
      null,
      new BigDecimal("10"),
      "TRY",
      new BigDecimal("10"),
      "POSTED",
      java.sql.Date.valueOf(DAY),
      null,
      "NONE"
    };
    Raw raw = Raw.of(row, instant -> DAY.minusDays(5));
    assertThat(raw.id()).isEqualTo(id);
    assertThat(raw.date()).isEqualTo(DAY.minusDays(5));
    assertThat(raw.created()).isEqualTo(AT);
    assertThat(raw.reversedOn()).isEqualTo(DAY);
    assertThat(raw.accountId()).isNull();

    Object[] typed = row.clone();
    typed[1] = id;
    typed[4] = DAY;
    typed[5] = OffsetDateTime.ofInstant(AT, ZoneOffset.UTC);
    typed[13] = "2026-11-21";
    Raw other = Raw.of(typed, instant -> null);
    assertThat(other.date()).isEqualTo(DAY);
    assertThat(other.created()).isEqualTo(AT);
    assertThat(other.reversedOn()).isEqualTo(LocalDate.of(2026, 11, 21));

    typed[5] = AT;
    assertThat(Raw.of(typed, instant -> null).created()).isEqualTo(AT);
    typed[5] = AT.toString();
    assertThat(Raw.of(typed, instant -> null).created()).isEqualTo(AT);
    typed[4] = null;
    typed[5] = null;
    assertThat(Raw.of(typed, instant -> DAY).date()).isNull();
  }

  @Test
  void tahsilatAnahtariSefereBaglidirUzunAnahtarReddedilir() {
    UUID shipment = UUID.randomUUID();
    assertThat(ShipmentMovementService.collectionKey(shipment, " k1 "))
        .isEqualTo("shp:" + shipment + ":k1");
    assertThat(ShipmentMovementService.collectionKey(shipment, null))
        .startsWith("shp:" + shipment + ":")
        .hasSize(41 + 36);
    assertThat(ShipmentMovementService.collectionKey(shipment, "x".repeat(59))).hasSize(100);
    assertThatThrownBy(() -> ShipmentMovementService.collectionKey(shipment, "x".repeat(60)))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("59");
  }

  private static Raw raw(
      String source,
      UUID id,
      MovementType type,
      LocalDate date,
      String amount,
      LocalDate reversedOn,
      String reason,
      MovementEffect effect) {
    BigDecimal value = amount == null ? null : new BigDecimal(amount);
    return new Raw(
        source,
        id,
        type,
        null,
        date,
        AT,
        null,
        null,
        "Cari A",
        value,
        "TRY",
        value,
        reversedOn == null ? "POSTED" : "REVERSED",
        reversedOn,
        reason,
        effect);
  }
}
