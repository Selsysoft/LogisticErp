package org.ece.blackrose.fleet.service;

import java.util.UUID;
import org.ece.blackrose.common.money.Money;
import org.ece.blackrose.fleet.domain.DriverAdvanceTypes.AdvanceChannel;

/** Yeni avans talebi açıldı (anlık e-posta için; aynı işlemde yayımlanır). */
public record DriverAdvanceRequestedEvent(
    UUID requestId,
    String requestNo,
    String driverName,
    UUID branchId,
    Money money,
    AdvanceChannel channel,
    String actorEmail) {}
