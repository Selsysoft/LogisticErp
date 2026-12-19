package org.ece.blackrose.identity.domain;

/**
 * Sabit izin listesi. Yeni izin eklemek PATRON rolüne otomatik yansır. {@link #isProtectedGrant()}
 * olan izni (maaş) yalnız sahip (PATRON rolündeki kullanıcı) bir role ya da kullanıcıya verebilir;
 * {@code ROLE_MANAGE} tek başına yetmez (P5-B1).
 */
public enum Permission {
  USER_VIEW("identity"),
  USER_MANAGE("identity"),
  ROLE_MANAGE("identity"),
  AUDIT_VIEW("identity"),
  BRANCH_VIEW("organization"),
  BRANCH_MANAGE("organization"),
  COMPANY_MANAGE("organization"),
  FINANCE_VIEW("finance"),
  FINANCE_MANAGE("finance"),
  FINANCE_PAYMENT_CREATE("finance"),
  FINANCE_APPROVE("finance"),
  /** Personel (EMPLOYEE) carilerini görme; ZTO "Personel yalnız Finans (süper)" (12.1). */
  FINANCE_EMPLOYEE_VIEW("finance"),
  CRM_VIEW("crm"),
  CRM_EDIT("crm"),
  SHIPMENT_VIEW("shipment"),
  SHIPMENT_DISPATCH("shipment"),
  SHIPMENT_INVOICE("shipment"),
  FLEET_VIEW("fleet"),
  FLEET_EDIT("fleet"),
  WAREHOUSE_VIEW("warehouse"),
  WAREHOUSE_EDIT("warehouse"),
  WAREHOUSE_INVOICE("warehouse"),
  CUSTOMS_VIEW("customs"),
  CUSTOMS_EDIT("customs"),
  DRIVER_APP("driver"),
  /**
   * Şoför kartından yalnız {@code DRIVER} rollü hesap açma/kapatma (sofor.md SFR-005, A-10); tam
   * kullanıcı yönetimi ({@code USER_MANAGE}) vermez.
   */
  DRIVER_ACCOUNT_MANAGE("fleet"),
  INTEGRATION_VIEW("integration"),
  REPORT_VIEW("report"),
  SUBSCRIPTION_VIEW("subscription"),
  /** Fiyat, maliyet ve kâr alanlarını görme (1.25); yoksa sunucu bu alanları boş döner. */
  FINANCIAL_VIEW("finance"),
  /** Maaş/bordro tutarlarını görme (9.23); korumalı. */
  PAYROLL_VIEW("payroll", true),
  /** Maaş/bordro girme ve düzeltme (9.23); korumalı. */
  PAYROLL_MANAGE("payroll", true),
  /** Personel kartını görme (P5-B4). */
  PERSONNEL_VIEW("personnel"),
  /** Personel kartını düzenleme (P5-B4). */
  PERSONNEL_EDIT("personnel");

  private final String module;
  private final boolean protectedGrant;

  Permission(String module) {
    this(module, false);
  }

  Permission(String module, boolean protectedGrant) {
    this.module = module;
    this.protectedGrant = protectedGrant;
  }

  /** Yalnız sahibin verebileceği izin; rol kopyalamada da taşınmaz. */
  public boolean isProtectedGrant() {
    return protectedGrant;
  }

  public String getModule() {
    return module;
  }
}
