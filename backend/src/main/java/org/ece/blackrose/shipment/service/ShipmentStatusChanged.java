package org.ece.blackrose.shipment.service;

import java.util.UUID;
import org.ece.blackrose.shipment.domain.ShipmentTypes.ShipmentStatus;

/**
 * Sefer durum değişimi (DA-20b P3). Aynı işlem içinde yayımlanır ({@code @EventListener}); dinleyen
 * yazım (örn. sefer ücreti tahakkuku) durum değişimiyle birlikte işlenir ya da birlikte geri
 * alınır.
 */
public record ShipmentStatusChanged(UUID shipmentId, ShipmentStatus from, ShipmentStatus to) {}
