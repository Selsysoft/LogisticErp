package org.ece.blackrose.common.scheduling;

import java.time.Duration;

/**
 * Zamanlanmış işin tek örnekte, bir kez koşmasını sağlayan kilit. Kilit alınamazsa (aynı iş başka
 * yerde sürüyor) iş atlanır. Kilit süreli kiralamadır: {@code lease} dolunca iş bitmemiş olsa da
 * başka tetikleme devralabilir; bu yüzden {@code lease} işin olağan süresinden uzun seçilir.
 */
public interface JobLock {

  /** Kilitsiz çalıştırır (birim testleri ve veritabanısız kullanım). */
  JobLock NONE =
      (name, lease, job) -> {
        job.run();
        return true;
      };

  /**
   * @return iş çalıştıysa {@code true}; kilit başkasındaysa {@code false} (iş çalışmadı)
   * @throws RuntimeException işin attığı hata, kilit bırakıldıktan sonra iletilir
   */
  boolean runExclusive(String name, Duration lease, Runnable job);
}
