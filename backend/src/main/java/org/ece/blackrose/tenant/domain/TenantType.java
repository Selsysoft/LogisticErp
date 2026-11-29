package org.ece.blackrose.tenant.domain;

/**
 * Kiracı türü (SaaS konsolu). {@code REAL}: gerçek müşteri, ön yüzde demo ibareleri gösterilmez;
 * {@code DEMO}/{@code TRIAL} ibareleri gösterir.
 */
public enum TenantType {
  DEMO,
  TRIAL,
  REAL
}
