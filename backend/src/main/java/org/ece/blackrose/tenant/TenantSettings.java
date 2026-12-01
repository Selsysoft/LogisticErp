package org.ece.blackrose.tenant;

import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import org.ece.blackrose.common.money.MoneyRounding;
import org.ece.blackrose.tenant.domain.Tenant;
import org.ece.blackrose.tenant.repository.TenantRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * Kiracının değişmez ayarları (saat dilimi, para yuvarlaması, para birimi) için işlem/istek başına
 * önbellek (D-28 yük düzeltmesi). Çok satırlı rapor ve listeler satır başına kiracı kaydı okumasın
 * diye ayar etkin işlem ve HTTP isteği boyunca bir kez okunur (istekteki işlemler isteğin değerini
 * paylaşır); ikisi de yoksa (ör. işlemsiz zamanlanmış iş adımı) her çağrıda okunur. Zamanlanmış
 * işlerde işlem kapsamı yeter. Anahtar kiracı kodudur: aynı işlemde kiracı değişse de diğer
 * kiracının ayarı görünmez. Önbellek işlem/istek bitince düşer; ayarı değiştiren kod {@link
 * #evict(String)} çağırır.
 */
@Component
public class TenantSettings {

  /** Kiracı ayarlarının anlık görüntüsü. */
  public record TenantValues(String timeZone, MoneyRounding rounding, String defaultCurrency) {

    public ZoneId zone() {
      return ZoneId.of(timeZone);
    }
  }

  private static final String REQUEST_ATTRIBUTE = TenantSettings.class.getName();

  private final TenantRepository tenants;

  public TenantSettings(TenantRepository tenants) {
    this.tenants = tenants;
  }

  /** Geçerli kiracının ayarları; kiracı bağlamı yoksa {@link java.util.NoSuchElementException}. */
  public TenantValues current() {
    return of(TenantContext.currentCode().orElseThrow());
  }

  /** Verilen kiracının ayarları; kiracı yoksa {@link java.util.NoSuchElementException}. */
  public TenantValues of(String code) {
    Map<String, TenantValues> transaction = transactionCache(true);
    Map<String, TenantValues> request = requestCache(true);
    TenantValues values = transaction == null ? null : transaction.get(code);
    if (values == null && request != null) {
      values = request.get(code);
    }
    if (values == null) {
      values = load(code);
    }
    if (transaction != null) {
      transaction.put(code, values);
    }
    if (request != null) {
      request.put(code, values);
    }
    return values;
  }

  /** Kiracı ayarı değiştiğinde geçerli işlem/istek önbelleğinden düşürür. */
  public void evict(String code) {
    Map<String, TenantValues> transaction = transactionCache(false);
    if (transaction != null) {
      transaction.remove(code);
    }
    Map<String, TenantValues> request = requestCache(false);
    if (request != null) {
      request.remove(code);
    }
  }

  private TenantValues load(String code) {
    Tenant tenant = tenants.findByCode(code).orElseThrow();
    return new TenantValues(
        tenant.getTimeZone(), tenant.moneyRounding(), tenant.getDefaultCurrency());
  }

  /**
   * İşlemin önbelleği, işleme kayıtlı bir senkronizasyonda tutulur: işlem bitince (ya da
   * REQUIRES_NEW ile askıya alınınca) Spring senkronizasyonları temizlediğinden iş parçacığında
   * artık kalmaz.
   */
  private static Map<String, TenantValues> transactionCache(boolean create) {
    if (!TransactionSynchronizationManager.isSynchronizationActive()) {
      return null;
    }
    for (TransactionSynchronization sync :
        TransactionSynchronizationManager.getSynchronizations()) {
      if (sync instanceof TransactionScope scope) {
        return scope.values;
      }
    }
    if (!create) {
      return null;
    }
    TransactionScope scope = new TransactionScope();
    TransactionSynchronizationManager.registerSynchronization(scope);
    return scope.values;
  }

  @SuppressWarnings("unchecked")
  private static Map<String, TenantValues> requestCache(boolean create) {
    RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
    if (attributes == null) {
      return null;
    }
    Map<String, TenantValues> cache =
        (Map<String, TenantValues>)
            attributes.getAttribute(REQUEST_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
    if (cache == null && create) {
      cache = new HashMap<>();
      attributes.setAttribute(REQUEST_ATTRIBUTE, cache, RequestAttributes.SCOPE_REQUEST);
    }
    return cache;
  }

  /** İşleme bağlı önbellek taşıyıcısı (geri çağrısı yok). */
  private static final class TransactionScope implements TransactionSynchronization {
    private final Map<String, TenantValues> values = new HashMap<>();
  }
}
