package org.ece.blackrose.fleet.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Dökümün tek satırı. {@code amountTl} KDV hariç TL'dir (yoksa null); {@code reference} sefer no ya
 * da belge no gibi kısa gösterim, {@code shipmentId} varsa sefere bağlantıdır.
 */
public record LedgerEntry(
    LocalDate date,
    LedgerEntryType type,
    UUID id,
    String reference,
    String description,
    UUID shipmentId,
    UUID vehicleId,
    String plate,
    UUID driverId,
    String driverName,
    BigDecimal km,
    BigDecimal liters,
    BigDecimal amountTl,
    String status) {}
