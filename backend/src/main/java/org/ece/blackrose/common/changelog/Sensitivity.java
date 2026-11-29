package org.ece.blackrose.common.changelog;

/**
 * Alanın günlükteki gizlilik sınıfı: {@code PERSONAL} değeri hiç yazılmaz; {@code FINANCIAL} değeri
 * yazılır, mali izni olmayan okuyana gösterilmez.
 */
public enum Sensitivity {
  NORMAL,
  PERSONAL,
  FINANCIAL
}
