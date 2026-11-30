package org.ece.blackrose.reporting.service;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Liste servisini sayfa sayfa gezip süzgeçli tüm satırları toplar (P11-B4). Liste ucuyla aynı sorgu
 * çalışır; sonuç {@link TableDownload#MAX_ROWS} satırı aşarsa 422 {@code RESULT_TOO_LARGE}.
 */
public final class ExportPaging {

  static final int BATCH = 1000;

  private ExportPaging() {}

  public static <T> List<T> collect(Sort sort, Function<Pageable, Page<T>> fetch) {
    Page<T> first = fetch.apply(PageRequest.of(0, BATCH, sort));
    TableDownload.requireWithinLimit((int) Math.min(first.getTotalElements(), Integer.MAX_VALUE));
    List<T> all = new ArrayList<>(first.getContent());
    for (int page = 1; page < first.getTotalPages(); page++) {
      all.addAll(fetch.apply(PageRequest.of(page, BATCH, sort)).getContent());
    }
    return all;
  }
}
