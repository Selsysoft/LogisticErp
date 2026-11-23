package org.ece.blackrose.shipment.service;

import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.shipment.domain.ShipmentLeg.TransportInfo;
import org.ece.blackrose.shipment.web.ShipmentDtos.TransportDetailsRequest;
import org.springframework.http.HttpStatus;

/** Etap taşıma bilgisi isteğini domain değerine çevirir ve iş kurallarını denetler (P6-B4). */
final class LegTransport {

  private LegTransport() {}

  /** Boş istek = tüm alanlar boş (taşıma şekli hariç, o çağıranda korunur). */
  static TransportInfo toInfo(TransportDetailsRequest r) {
    if (r == null) {
      return emptyInfo();
    }
    if (r.emptyWeightKg() != null
        && r.fullWeightKg() != null
        && r.fullWeightKg().compareTo(r.emptyWeightKg()) < 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "WEIGHBRIDGE_WEIGHTS_INVALID",
          "Dolu kantar ağırlığı boş kantar ağırlığından az olamaz.");
    }
    if (r.netKg() != null && r.grossKg() != null && r.grossKg().compareTo(r.netKg()) < 0) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "GROSS_LESS_THAN_NET",
          "Brüt ağırlık net ağırlıktan az olamaz.");
    }
    Money second = r.secondCarrierAmount();
    if (second != null && second.amount().signum() < 0) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", "İkinci nakliye bedeli negatif olamaz.");
    }
    return new TransportInfo(
        blankToNull(r.containerNo()),
        blankToNull(r.containerType()),
        blankToNull(r.billOfLadingType()),
        blankToNull(r.insuranceType()),
        blankToNull(r.trackingNo()),
        blankToNull(r.trackingCompany()),
        blankToNull(r.trackingUrl()),
        blankToNull(r.batchNo()),
        blankToNull(r.deliveryNo()),
        r.emptyWeightKg(),
        r.emptyWeighedAt(),
        r.fullWeightKg(),
        r.fullWeighedAt(),
        r.palletCount(),
        r.boxCount(),
        r.netKg(),
        r.grossKg(),
        blankToNull(r.secondCarrierName()),
        second == null ? null : second.amount(),
        second == null ? null : second.currency(),
        r.vesselDepartureDate());
  }

  /** {@code info}'nun ikinci nakliye bedeli ve para birimi yerine {@code from}'unkiler. */
  static TransportInfo keepSecondCarrierMoney(TransportInfo info, TransportInfo from) {
    return new TransportInfo(
        info.containerNo(),
        info.containerType(),
        info.billOfLadingType(),
        info.insuranceType(),
        info.trackingNo(),
        info.trackingCompany(),
        info.trackingUrl(),
        info.batchNo(),
        info.deliveryNo(),
        info.emptyWeightKg(),
        info.emptyWeighedAt(),
        info.fullWeightKg(),
        info.fullWeighedAt(),
        info.palletCount(),
        info.boxCount(),
        info.netKg(),
        info.grossKg(),
        info.secondCarrierName(),
        from.secondCarrierAmount(),
        from.secondCarrierCurrency(),
        info.vesselDepartureDate());
  }

  private static TransportInfo emptyInfo() {
    return new TransportInfo(
        null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
        null, null, null, null, null, null);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
