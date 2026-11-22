package org.ece.blackrose.common.completeness;

import org.hibernate.resource.jdbc.spi.StatementInspector;

/**
 * Yalnız çağıran iş parçacığının hazırladığı SQL deyimlerini sayar (P5-B5 sabit sorgu sayısı
 * testi). MockMvc isteği test iş parçacığında koştuğundan arka plan işleri sayıma girmez.
 */
public class CountingStatementInspector implements StatementInspector {

  private static final ThreadLocal<long[]> COUNTER = new ThreadLocal<>();

  /** Sayımı başlatır (önceki sayım sıfırlanır). */
  public static void start() {
    COUNTER.set(new long[1]);
  }

  /** Sayımı bitirir ve sayıyı döner. */
  public static long stop() {
    long[] counter = COUNTER.get();
    COUNTER.remove();
    return counter == null ? 0 : counter[0];
  }

  @Override
  public String inspect(String sql) {
    long[] counter = COUNTER.get();
    if (counter != null) {
      counter[0]++;
    }
    return sql;
  }
}
