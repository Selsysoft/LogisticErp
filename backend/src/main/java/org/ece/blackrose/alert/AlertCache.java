package org.ece.blackrose.alert;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.ece.blackrose.alert.AlertDtos.AlertItem;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Uyarı listesinin kısa önbelleği (DashboardCache kalıbı): zil, çekmece ve liste sıralaması aynı
 * hesabı paylaşır. Anahtar kiracı, gün, iş yeri kapsamı (LIMITED kullanıcıda sıralı izinli iş
 * yerleri, ALL'da {@code null}) ve personel görme iznidir; kapsamlı sonuç başka kapsama sızmaz.
 * Uyarılar en çok TTL kadar eski olabilir.
 */
@Component
public class AlertCache {

  private static final int MAX_ENTRIES = 10_000;

  private record Key(String tenant, LocalDate today, List<UUID> scope, boolean personnel) {}

  private final Cache<Key, List<AlertItem>> cache;

  public AlertCache(@Value("${app.alerts.cache-ttl:60s}") Duration ttl) {
    this.cache = Caffeine.newBuilder().maximumSize(MAX_ENTRIES).expireAfterWrite(ttl).build();
  }

  public List<AlertItem> get(
      String tenant,
      LocalDate today,
      Collection<UUID> allowedBranchIds,
      boolean personnel,
      Supplier<List<AlertItem>> loader) {
    List<UUID> scope =
        allowedBranchIds == null ? null : allowedBranchIds.stream().sorted().toList();
    return cache.get(new Key(tenant, today, scope, personnel), key -> List.copyOf(loader.get()));
  }
}
