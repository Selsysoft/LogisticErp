package org.ece.blackrose.finance.service;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Ödeme/tahsilat ters çevrildi (aynı işlem içinde yayımlanır). Settlement'a bağlı kayıt tutan
 * modüller (sürücü avans talebi, sürücü ödemesi) kendi durumunu buna göre günceller; para ve cari
 * hareketi yine yalnız defter servislerinden geçer.
 */
public record SettlementReversedEvent(UUID settlementId, LocalDate date, String reason) {}
