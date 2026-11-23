package org.ece.blackrose.common.audit;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.ece.blackrose.identity.domain.UserAccount;
import org.ece.blackrose.identity.repository.IdentityRepositories.UserAccountRepository;
import org.mapstruct.Named;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kayıt izindeki {@code createdBy}/{@code updatedBy} (kullanıcı e-postası) değerlerini kullanıcı
 * adına çevirir (P6-B2). Çok kayıt tek sorguyla çözülür; kullanıcı bulunamazsa (sistem, SaaS
 * yöneticisi) değerin kendisi döner.
 */
@Component
public class AuditNames {

  /** MapStruct niteleyicisi: tek kayıt yanıtlarında kullanılır, liste eşlemelerinde kullanılmaz. */
  public static final String QUALIFIER = "auditName";

  private final UserAccountRepository users;

  public AuditNames(UserAccountRepository users) {
    this.users = users;
  }

  /** E-posta → ad; girdideki her boş olmayan değer sonuçta vardır. */
  @Transactional(readOnly = true)
  public Map<String, String> namesOf(Collection<String> emails) {
    Set<String> wanted = emails.stream().filter(Objects::nonNull).collect(Collectors.toSet());
    Map<String, String> result = new HashMap<>();
    wanted.forEach(email -> result.put(email, email));
    if (wanted.isEmpty()) {
      return result;
    }
    for (UserAccount user : users.findByEmailIn(wanted)) {
      String name = user.getFullName();
      if (name != null && !name.isBlank()) {
        result.put(user.getEmail(), name);
      }
    }
    return result;
  }

  @Named(QUALIFIER)
  public String nameOf(String email) {
    return email == null ? null : namesOf(List.of(email)).get(email);
  }
}
