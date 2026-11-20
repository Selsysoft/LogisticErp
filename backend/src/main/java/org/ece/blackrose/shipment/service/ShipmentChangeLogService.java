package org.ece.blackrose.shipment.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.shipment.domain.Shipment;
import org.ece.blackrose.shipment.domain.ShipmentChangeLog;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ChangeEntity;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentChangeLogRepository;
import org.ece.blackrose.shipment.repository.ShipmentRepositories.ShipmentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sefer alan düzeyi değişiklik günlüğü (DA-1 1.1, 05 §1.11). Yazım çağıranın işleminde yapılır;
 * değişmeyen alan yazılmaz. Satırlar silinmez.
 */
@Service
public class ShipmentChangeLogService {

  private static final int MAX_VALUE = 1000;

  private final ShipmentChangeLogRepository logs;
  private final ShipmentRepository shipments;
  private final BranchScopeService scope;

  public ShipmentChangeLogService(
      ShipmentChangeLogRepository logs, ShipmentRepository shipments, BranchScopeService scope) {
    this.logs = logs;
    this.shipments = shipments;
    this.scope = scope;
  }

  /** Eski ve yeni değer metin olarak farklıysa satır yazar; {@code true} = yazıldı. */
  @Transactional(propagation = Propagation.MANDATORY)
  public boolean record(
      UUID shipmentId,
      ChangeEntity entity,
      UUID entityId,
      String field,
      Object oldValue,
      Object newValue,
      String reason) {
    String before = format(oldValue);
    String after = format(newValue);
    if (Objects.equals(before, after)) {
      return false;
    }
    logs.save(
        new ShipmentChangeLog(
            shipmentId, entity, entityId, field, before, after, blankToNull(reason)));
    return true;
  }

  /** Seferin günlüğü, eskiden yeniye; sefer kullanıcının kapsamı dışındaysa 403. */
  @Transactional(readOnly = true)
  public List<ShipmentChangeLog> list(UUID shipmentId) {
    Shipment shipment =
        shipments
            .findById(shipmentId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "SHIPMENT_NOT_FOUND", "Sefer bulunamadı."));
    scope.requireVisible(shipment.getBranchId());
    return logs.findByShipmentIdOrderByCreatedAtAscIdAsc(shipmentId);
  }

  /** Tutar sondaki sıfırlar olmadan; tarih ISO; boş metin = değer yok. */
  static String format(Object value) {
    if (value == null) {
      return null;
    }
    String text =
        value instanceof BigDecimal number
            ? number.stripTrailingZeros().toPlainString()
            : value.toString();
    if (text.isBlank()) {
      return null;
    }
    return text.length() > MAX_VALUE ? text.substring(0, MAX_VALUE) : text;
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
