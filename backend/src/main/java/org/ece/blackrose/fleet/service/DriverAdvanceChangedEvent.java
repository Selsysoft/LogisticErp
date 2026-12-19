package org.ece.blackrose.fleet.service;

import java.util.UUID;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceAction;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceStatus;

/**
 * Avans talebinin her durum olayı (talep olay tablosuna yazılan her satır için bir kez). Şoföre
 * bildirim gibi yan etkiler bunu dinler; işlem içinde yayımlanır.
 */
public record DriverAdvanceChangedEvent(
    UUID requestId,
    UUID driverId,
    String requestNo,
    AdvanceAction action,
    AdvanceStatus status,
    String rejectReason) {}
