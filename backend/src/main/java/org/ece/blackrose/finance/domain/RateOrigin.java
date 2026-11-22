package org.ece.blackrose.finance.domain;

/**
 * Hesapta kullanılan dövizin kaynağı (P5-B2, DA 1.21/1.32); giderde kurla birlikte saklanır.
 *
 * <ul>
 *   <li>{@link #TCMB}: o gün için elle kur yok; TCMB kuru (tarih ya da öncesindeki son kur).
 *   <li>{@link #DAILY_OVERRIDE}: o günün kiracı genelindeki elle kuru.
 *   <li>{@link #MANUAL_LINE}: kayıtta (satırda) elle verilen kur.
 * </ul>
 */
public enum RateOrigin {
  TCMB,
  DAILY_OVERRIDE,
  MANUAL_LINE
}
