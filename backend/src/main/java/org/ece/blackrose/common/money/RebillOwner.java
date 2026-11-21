package org.ece.blackrose.common.money;

/**
 * Masrafın sahibi (DA-1 1.40, 02 karar 31): {@code CUSTOMER} müşteriye yansıtılacak (navlun
 * faturasına kalem olarak eklenene dek "müşteriden tahsil edilecekler"de görünür), {@code OURS}
 * bize ait. Sefer gideri ve araç masrafı ortak kullanır.
 */
public enum RebillOwner {
  CUSTOMER,
  OURS
}
