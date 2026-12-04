package org.ece.blackrose.identity.domain;

public enum AuditEvent {
  LOGIN_SUCCESS,
  LOGIN_FAILED,
  LOGOUT,
  REFRESH_TOKEN_REUSED,
  ACCESS_DENIED,
  PASSWORD_CHANGED,
  PASSWORD_SET,
  PASSWORD_RESET_REQUESTED,
  TWO_FACTOR_ENABLED,
  TWO_FACTOR_DISABLED,
  USER_INVITED,
  USER_UPDATED,
  USER_DELETED,
  ROLE_CREATED,
  ROLE_UPDATED,
  ROLE_DELETED,
  SAAS_LOGIN_SUCCESS,
  SAAS_LOGIN_FAILED,
  SAAS_LOGOUT,
  TENANT_CREATED,
  TENANT_SUSPENDED,
  TENANT_RESUMED,
  TENANT_CLOSED,
  TENANT_DATA_EXPORTED,
  TENANT_USER_PASSWORD_RESET,
  SUBSCRIPTION_CHANGED,
  SAAS_INVOICE_PAID,
  SAAS_ADMIN_ACCESS,
  FINANCE_SETTINGS_UPDATED,
  SHIPMENT_STATUS_CHANGED,
  VEHICLE_OPERATION_STATUS_SET,
  FILE_REJECTED,
  TRACKING_LINK_CREATED,
  TRACKING_LINK_REVOKED,
  OPENING_BALANCES_IMPORTED,
  OPENING_STOCK_IMPORTED,
  FLEET_IMPORTED,
  CUSTOMER_IMPORTED,
  TARIFF_IMPORTED,
  FLEET_SETTINGS_UPDATED,
  OPENING_INVOICES_IMPORTED,
  COMPANY_CREATED,
  COMPANY_UPDATED,
  COMPANY_ACTIVATED,
  COMPANY_DEACTIVATED,
  COMPANY_LOGO_CHANGED,
  COMPANY_EDOCUMENT_SETTINGS_UPDATED,
  BRANCH_GROUP_CREATED,
  BRANCH_GROUP_UPDATED,
  BRANCH_GROUP_ACTIVATED,
  BRANCH_GROUP_DEACTIVATED,
  BRANCH_CREATED,
  BRANCH_UPDATED,
  BRANCH_ACTIVATED,
  BRANCH_DEACTIVATED,
  DOCUMENT_SERIES_UPDATED,
  USER_BRANCH_SCOPE_CHANGED,
  ACCOUNT_CREATED,
  ACCOUNT_UPDATED,
  ACCOUNT_LIMITS_CHANGED,
  ACCOUNT_ACTIVATED,
  ACCOUNT_DEACTIVATED,
  ACCOUNT_BANK_ACCOUNT_CREATED,
  ACCOUNT_BANK_ACCOUNT_UPDATED,
  ACCOUNT_BANK_ACCOUNT_ACTIVATED,
  ACCOUNT_BANK_ACCOUNT_DEACTIVATED,
  ACCOUNT_DOCUMENT_CREATED,
  ACCOUNT_DOCUMENT_CANCELLED,
  ACCOUNT_DOCUMENT_REVISED,
  FX_DIFFERENCE_CREATED,
  ACCOUNT_ROLLOVER_CREATED,
  ACCOUNT_ROLLOVER_UPDATED,
  ACCOUNT_ROLLOVER_ACTIVATED,
  ACCOUNT_ROLLOVER_DELETED,
  ACCOUNT_ROLLOVER_RESTORED,
  ACCOUNT_TRANSFER_CREATED,
  ACCOUNT_TRANSFER_REVERSED,
  FUND_CREATED,
  FUND_UPDATED,
  FUND_ACTIVATED,
  FUND_DEACTIVATED,
  FUND_DELETED,
  FUND_OPENING_SET,
  FUND_TRANSFER_CREATED,
  FUND_TRANSFER_REVERSED,
  FUND_TRANSFER_REPLACED,
  INTERCOMPANY_TRANSFER_CREATED,
  INTERCOMPANY_TRANSFER_REVERSED,
  SETTLEMENT_ALLOCATION_OVERRIDE,
  SETTLEMENT_CORRECTED,
  SETTLEMENT_REVERSED,
  INSTRUMENT_UPDATED,
  INSTRUMENT_CUSTODY_MOVED,
  CHECK_BOOK_CREATED,
  CHECK_LEAF_VOIDED,
  CHECK_LEAF_DELETED,
  EXPENSE_CREATED,
  EXPENSE_REVERSED,
  EXPENSE_REVISED,
  EXPENSE_ITEM_UPDATED,
  TRIP_COST_POSTED,
  TRIP_COST_REVERSED,
  USER_TWO_FACTOR_RESET,
  SAAS_ADMIN_CREATED,
  SAAS_ADMIN_PASSWORD_RESET,
  SAAS_ADMIN_TWO_FACTOR_RESET,
  SAAS_ADMIN_RECOVERED,
  TENANT_PROVISIONING_RETRIED,
  TENANT_PROVISIONING_INTERRUPTED,
  SAAS_ADMIN_PASSWORD_CHANGED,
  SAAS_ADMIN_BOOTSTRAPPED,
  /** Aynı gün yapılan eşleme değişikliği önceki kaydın yerine geçti (DA-2 2.1). */
  FLEET_ASSIGNMENT_REPLACED,
  /** Sürücünün düz T.C. kimlik no / adresi okundu (DA-2 2.10). */
  DRIVER_PERSONAL_DATA_VIEWED,
  PERSONNEL_DOCUMENT_TYPE_SAVED,
  PERSONNEL_DOCUMENT_TYPE_DELETED,
  DRIVER_DOCUMENT_DELETED,
  /** Hatalı elle/içe aktarma km kaydı iptal edildi (DA-2 2.2). */
  ODOMETER_READING_CANCELLED,
  /** Güncel araç–sürücü / çekici–dorse eşlemesi iptal edildi (DA-2 2.1). */
  FLEET_ASSIGNMENT_CANCELLED,
  /** Seferin yük kalemi silindi (DA-1 1.3); ayrıntı sefer değişiklik günlüğünde. */
  SHIPMENT_CARGO_DELETED,
  /** Seferin durağı silindi (DA-1 1.17); ayrıntı sefer değişiklik günlüğünde. */
  SHIPMENT_STOP_DELETED,
  /** Yükleme/teslim noktası kartı silindi (DA-1 1.18). */
  LOCATION_POINT_DELETED,
  /** Yoldaki seferde araç/dorse/sürücü değişti (DA-1 1.2). */
  SHIPMENT_RESOURCE_SWAPPED,
  /** Kısmi bedelle iptalde onaylanmayan açık sefer gideri iptal edildi (P4-B1a, D-15). */
  TRIP_COST_DISCARDED,
  /** Yönetici kullanıcının şifresini tanımladı ya da sıfırladı (DA 3.14); ayrıntıda şifre yok. */
  USER_PASSWORD_SET,
  /** Kullanıcı devre dışı bırakıldı; oturumları düştü (DA 3.14). */
  USER_DISABLED,
  /** Kullanıcı yeniden etkinleştirildi (DA 3.14). */
  USER_ENABLED,
  /** SaaS konsolunda kiracıya özel sınırlar değişti (DA 3.15). */
  TENANT_LIMITS_CHANGED,
  /** SaaS konsolunda kiracı türü (DEMO/TRIAL/REAL) değişti (P9-B6). */
  TENANT_TYPE_CHANGED,
  /** SaaS konsolunda kiracı için elle son ödeme kaydı eklendi (P12-B2). */
  TENANT_PAYMENT_RECORDED,
  /** İptal edilmiş sefere sonradan iptal bedeli faturası kesildi (P4b-B1, K-2). */
  CANCELLATION_FEE_ISSUED,
  /** Sürücü avans talebi reddedildi (P4b-B2a); ayrıntıda ret nedeni yok. */
  DRIVER_ADVANCE_REJECTED,
  /** Sürücü avans talebi iptal edildi (P4b-B2a). */
  DRIVER_ADVANCE_CANCELLED,
  /** Şirketin onaysız doğrudan avans ödemesi eşiği değişti (P4b-B2a). */
  DRIVER_ADVANCE_LIMIT_CHANGED,
  /** Sürücü izin talebi onaylandı (P4b-B2b); ayrıntıda tarih aralığı. */
  DRIVER_LEAVE_APPROVED,
  /** Sürücü izin talebi reddedildi (P4b-B2b); ayrıntıda ret nedeni yok. */
  DRIVER_LEAVE_REJECTED,
  /** Sürücü izin talebini iptal etti (P4b-B2b). */
  DRIVER_LEAVE_CANCELLED,
  /**
   * Masrafın pay takımı değişti (P4b-B4): eski paylar ters kayıtla kapandı; hedef {@code
   * COST_SHARE_SOURCE:<tür>:<id>}.
   */
  COST_SHARES_REPLACED,
  /**
   * Günlük elle döviz kuru verildi ya da değişti (P5-B2, DA 1.21); hedef {@code <döviz>:<tarih>},
   * ayrıntıda eski → yeni kur.
   */
  DAILY_RATE_SET,
  /** Personel kartı açıldı (P5-B4); ayrıntıda ad, düz kişisel veri yok. */
  PERSONNEL_CREATED,
  /** Personel kartı güncellendi (P5-B4); ayrıntıda değişen alan adları. */
  PERSONNEL_UPDATED,
  /** Personelin düz T.C. no / IBAN / adresi okundu (P5-B4). */
  PERSONNEL_PERSONAL_DATA_VIEWED,
  /** Sürücülerden personel kartı üretimi koştu (P5-B4); ayrıntıda açılan/var/atlanan sayısı. */
  PERSONNEL_FROM_DRIVERS,
  /** İstihdam dönemi eklendi/güncellendi (P11-B3); hedef PERSONNEL:id, ayrıntıda tarihler. */
  PERSONNEL_EMPLOYMENT_SAVED,
  /** Eksik durum kuralları açıldı/kapatıldı (P5-B5); ayrıntıda kural kodu ve yeni durum. */
  COMPLETENESS_RULES_UPDATED,
  /** Sefer dosyası türü eklendi (P6-B2); ayrıntıda tür kodu. */
  SHIPMENT_FILE_TYPE_SAVED,
  /**
   * Onay kutusunda talep reddedildi (P6-B5); hedef {@code APPROVAL:<kaynak>:<id>}, ret nedeni yok.
   */
  APPROVAL_REJECTED,
  /** Onay kutusu firma ayarı (eşik, ikinci onay) değişti (P6-B5). */
  APPROVAL_SETTINGS_CHANGED,
  /** Demirbaş kartı pasife alındı (P7-B7, silme yok); hedef {@code ASSET:<id>}, ayrıntıda ad. */
  ASSET_DEACTIVATED,
  /**
   * Zimmet kayıp ya da hurda olarak kapandı, adet stoktan düştü (P7-B7); hedef {@code
   * ASSET_ASSIGNMENT:<id>}, ayrıntıda sonuç ve adet.
   */
  ASSET_WRITTEN_OFF,
  /**
   * Sürücü carisine yazılmış zimmet kaybı kesintisi ters kayıtla iptal edildi (Paket 13); hedef
   * {@code ASSET_ASSIGNMENT:<id>}, ayrıntıda tarih ve tutar.
   */
  ASSET_DEDUCTION_REVERSED,
  /**
   * Sürücü kesintisi (haciz/icra ya da diğer; K9) ters kayıtla iptal edildi; hedef {@code
   * DRIVER_DEDUCTION:<id>}, ayrıntıda tarih ve tutar. Ödemeli kayıtta ayrıca SETTLEMENT_REVERSED.
   */
  DRIVER_DEDUCTION_REVERSED,
  /**
   * Personelin maaş tanımı (Ana ödeme / Ek ödeme) girildi ya da değişti (P8-B1); hedef {@code
   * PERSONNEL:<id>}, ayrıntıda tutarlar maskeli ("official: ***") ve geçerlilik tarihleri.
   */
  SALARY_DEFINITION_CHANGED,
  /** Seferin etabı silindi (P9-B1); hedef {@code <sefer no>}, ayrıntıda etap sırası ve taşıma. */
  SHIPMENT_LEG_DELETED,
  /**
   * Sefer gideri silindi (P9-B1); hedef {@code TRIP_COST:<id>}, ayrıntıda tür ve sefer no, tutar
   * yok.
   */
  SHIPMENT_COST_DELETED,
  /** Sefere ya da başka kayda bağlı dosya/belge silindi (P9-B1); hedef {@code FILE:<id>}. */
  FILE_DELETED,
  /** Güzergâh/mesafe satırı pasife alındı (P9-B1, silinmez); hedef {@code ROUTE_DISTANCE:<id>}. */
  ROUTE_DISTANCE_DEACTIVATED,
  /** Cari mutabakat formu e-postayla gönderildi (P3 K8); hedef {@code ACCOUNT:<id>}. */
  ACCOUNT_RECONCILIATION_SENT,
  /** Cari mutabakat yanıtı (mutabık / değil) işaretlendi (P3 K8); hedef {@code ACCOUNT:<id>}. */
  ACCOUNT_RECONCILIATION_ANSWERED,
  /** Taslak araç turu silindi (K12); hedef {@code VEHICLE_TOUR:<id>}, ayrıntıda tur no. */
  VEHICLE_TOUR_DELETED,
  /** Araç turu kapatıldı (K12); hedef {@code VEHICLE_TOUR:<id>}, ayrıntıda tur no. */
  VEHICLE_TOUR_CLOSED,
  /** Kapalı araç turu yeniden açıldı (K12); hedef {@code VEHICLE_TOUR:<id>}, ayrıntıda tur no. */
  VEHICLE_TOUR_REOPENED,
  /**
   * Ödeme talimat listesi bankaya dosya olarak dışa aktarıldı (P3 K11, 13.4); hedef {@code
   * PAYMENT_INSTRUCTIONS:<banka hesabı id>}, ayrıntıda satır sayısı (IBAN yok).
   */
  PAYMENT_INSTRUCTIONS_EXPORTED,
  /** Araç takip sağlayıcısı eklendi, değişti ya da silindi (DA-21a); hedef sağlayıcı adı. */
  TRACKING_PROVIDER_UPDATED
}
