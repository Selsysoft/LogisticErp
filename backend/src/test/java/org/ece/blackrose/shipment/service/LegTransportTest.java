package org.ece.blackrose.shipment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.shipment.domain.ShipmentLeg.TransportInfo;
import org.ece.blackrose.shipment.web.ShipmentDtos.TransportDetailsRequest;
import org.junit.jupiter.api.Test;

class LegTransportTest {

  private static TransportDetailsRequest request(
      String containerNo,
      BigDecimal empty,
      BigDecimal full,
      BigDecimal net,
      BigDecimal gross,
      Money second) {
    return new TransportDetailsRequest(
        null,
        containerNo,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        empty,
        null,
        full,
        null,
        null,
        null,
        net,
        gross,
        null,
        second,
        null);
  }

  @Test
  void nullRequestGivesEmptyInfoAndBlanksBecomeNull() {
    TransportInfo empty = LegTransport.toInfo(null);
    assertThat(empty.containerNo()).isNull();
    assertThat(empty.secondCarrierAmount()).isNull();

    TransportInfo info = LegTransport.toInfo(request("  ", null, null, null, null, null));
    assertThat(info.containerNo()).isNull();
    assertThat(LegTransport.toInfo(request(" MSKU1 ", null, null, null, null, null)).containerNo())
        .isEqualTo("MSKU1");
  }

  @Test
  void splitsSecondCarrierMoneyAndRejectsInconsistentWeights() {
    TransportInfo info =
        LegTransport.toInfo(
            request(null, null, null, null, null, new Money(new BigDecimal("10"), "USD")));
    assertThat(info.secondCarrierAmount()).isEqualByComparingTo("10");
    assertThat(info.secondCarrierCurrency()).isEqualTo("USD");

    assertThatThrownBy(
            () ->
                LegTransport.toInfo(
                    request(null, new BigDecimal("5"), new BigDecimal("4"), null, null, null)))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("Dolu kantar");
    assertThatThrownBy(
            () ->
                LegTransport.toInfo(
                    request(null, null, null, new BigDecimal("5"), new BigDecimal("4"), null)))
        .isInstanceOf(BusinessException.class)
        .hasMessageContaining("Brüt");
    assertThatThrownBy(
            () ->
                LegTransport.toInfo(
                    request(null, null, null, null, null, new Money(new BigDecimal("-1"), "TRY"))))
        .isInstanceOf(BusinessException.class);
  }
}
