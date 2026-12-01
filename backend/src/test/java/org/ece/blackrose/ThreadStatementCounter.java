package org.ece.blackrose;

import java.util.Locale;
import org.hibernate.resource.jdbc.spi.StatementInspector;

/**
 * Test ortamının ortak SQL sayacı (D-28): yalnız {@link #start()} çağıran iş parçacığının
 * hazırladığı deyimleri sayar. MockMvc isteği test iş parçacığında koştuğundan arka plan ve
 * zamanlanmış işler (ortak Hibernate {@code Statistics} sayacının aksine) sayıma karışmaz. {@code
 * application-test.yml} ile tüm test bağlamlarına takılıdır; sayım başlatılmadıkça hiçbir şey
 * yapmaz.
 */
public class ThreadStatementCounter implements StatementInspector {

  /**
   * Sayım sonucu: tüm deyimler ve bunların içinde kiracı kaydı ({@code admin.tenant}) okumaları.
   */
  public record Counts(long total, long tenantRows) {}

  private static final ThreadLocal<long[]> COUNTER = new ThreadLocal<>();

  /** Sayımı başlatır (önceki sayım sıfırlanır). */
  public static void start() {
    COUNTER.set(new long[2]);
  }

  /** Sayımı bitirir ve sonucu döner; başlatılmamışsa sıfırlar. */
  public static Counts stop() {
    long[] counter = COUNTER.get();
    COUNTER.remove();
    return counter == null ? new Counts(0, 0) : new Counts(counter[0], counter[1]);
  }

  @Override
  public String inspect(String sql) {
    long[] counter = COUNTER.get();
    if (counter != null) {
      counter[0]++;
      if (isTenantRow(sql)) {
        counter[1]++;
      }
    }
    return sql;
  }

  static boolean isTenantRow(String sql) {
    return sql.toLowerCase(Locale.ROOT).contains(" from admin.tenant ");
  }
}
