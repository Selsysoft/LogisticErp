package org.ece.blackrose.notification;

import org.ece.blackrose.identity.domain.Permission;

/**
 * E-posta konuları. Konuyu yalnız ilgili yetkisi olan kullanıcı alır; Hesabım'dan kapatılabilir.
 * Onay bekleyen ödeme planı ve sürücü masrafı hem günlük özette hem girilince anlık gelir; plan ve
 * masraf kararı (onay/ret) yalnız anlık gelir.
 */
public enum NotificationTopic {
  FLEET_REMINDERS(Permission.FLEET_EDIT),
  DRIVER_EXPENSE_APPROVAL(Permission.SHIPMENT_DISPATCH),
  PAYMENT_APPROVAL(Permission.FINANCE_APPROVE),
  PAYMENT_DUE(Permission.FINANCE_PAYMENT_CREATE),
  PLAN_DECISION(Permission.FINANCE_PAYMENT_CREATE),
  EXPENSE_DECISION(Permission.DRIVER_APP),
  /** Yeni sürücü avans talebi (P4b-B2a): finansa iletecek filo yetkilisi, girilince hemen. */
  DRIVER_ADVANCE(Permission.FLEET_EDIT),
  /** Vadesi 7 gün içinde olan (ya da geçmiş) açık çek/senet; yalnız günlük özette (P9-B8). */
  INSTRUMENT_DUE(Permission.FINANCE_VIEW),
  /** Bitişi 3 gün içinde olan ya da geçmiş açık transit belgesi; yalnız günlük özette (P10-B5). */
  TRANSIT_DEADLINE(Permission.CUSTOMS_VIEW),
  /**
   * Şoförün acil konumu (sofor.md SFR-041): sefer veya filo yetkilisi, şoförün iş yeri kapsamında,
   * hemen. Konu izni geniş tutulur; alıcı serviste sefer yönetme ya da filo düzenleme iznine
   * daraltılır.
   */
  DRIVER_EMERGENCY(Permission.FLEET_VIEW);

  private final Permission permission;

  NotificationTopic(Permission permission) {
    this.permission = permission;
  }

  public Permission getPermission() {
    return permission;
  }
}
