package org.ece.blackrose.alert;

import java.text.Collator;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.ece.blackrose.alert.AlertDtos.AlertBadge;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Liste uçlarında {@code sort=issue} (Paket 15 K4): süzülmüş tüm kayıtlar uyarı rozetine göre (en
 * kötü seviye, en erken tarih, ad) sıralanır, sayfa sonra dilimlenir. Uyarısız kayıtlar ada göre
 * sondadır. Yön yok sayılır (sorunlu kayıt her zaman başta).
 */
public final class IssueOrder {

  public static final String PROPERTY = "issue";

  private static final Collator NAMES = Collator.getInstance(Locale.forLanguageTag("tr"));

  private IssueOrder() {}

  public static boolean requested(Pageable pageable) {
    return pageable.isPaged() && pageable.getSort().getOrderFor(PROPERTY) != null;
  }

  /** Tüm eşleşenleri tek sayfada okumak için (ada göre kararlı sıra). */
  public static Pageable all(String nameProperty) {
    return PageRequest.of(0, Integer.MAX_VALUE, Sort.by(nameProperty));
  }

  public static <T> Page<T> page(
      List<T> all,
      Function<T, UUID> id,
      Function<T, String> name,
      Map<UUID, AlertBadge> badges,
      Pageable pageable) {
    Comparator<T> order =
        Comparator.<T, Integer>comparing(
                row -> {
                  AlertBadge badge = badges.get(id.apply(row));
                  return badge == null ? Integer.MAX_VALUE : badge.worstSeverity().ordinal();
                })
            .thenComparing(
                row -> {
                  AlertBadge badge = badges.get(id.apply(row));
                  return badge == null ? null : badge.earliestDue();
                },
                Comparator.<LocalDate>nullsLast(Comparator.naturalOrder()))
            .thenComparing(name, NAMES);
    List<T> sorted = all.stream().sorted(order).toList();
    int from = (int) Math.min(pageable.getOffset(), sorted.size());
    int to = Math.min(from + pageable.getPageSize(), sorted.size());
    return new PageImpl<>(
        sorted.subList(from, to),
        PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()),
        sorted.size());
  }
}
