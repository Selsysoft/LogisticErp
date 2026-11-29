package org.ece.blackrose.identity.service;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.identity.domain.AuditLog;
import org.ece.blackrose.identity.repository.AuditLogQuery;
import org.ece.blackrose.identity.repository.AuditLogQuery.Criteria;
import org.ece.blackrose.identity.repository.AuditLogQuery.FacetField;
import org.ece.blackrose.identity.repository.AuditLogQuery.FacetRow;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.tenant.TenantClock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Denetim günlüğü listesi ve süzgeç adetleri (P4b-B1). Tarih aralığı kiracı saat diliminde gün
 * olarak verilir ({@code to} dahil). Sıralama beyaz listeden; varsayılan yeniden eskiye. Kısıtlı
 * (LIMITED) kullanıcı yalnız kendi iş yerlerine atanmış kullanıcıların kayıtlarını görür (P9-B5,
 * 1.36); tüm iş yerlerini gören kullanıcıların ve oturumsuz işlerin kayıtları ona görünmez.
 */
@Service
public class AuditLogSearchService {

  static final int FACET_LIMIT = 50;

  private static final Map<String, String> SORTABLE =
      Map.of(
          "createdAt", "l.created_at",
          "eventType", "l.event_type",
          "actorEmail", "l.actor_email");

  /** Uçtan gelen süzgeç; boş liste/null = süzgeç yok. */
  @Schema(name = "AuditLogSearchFilter")
  public record Filter(
      List<String> eventType, List<String> actor, LocalDate from, LocalDate to, String search) {}

  @Schema(name = "AuditLogSearchFacet")
  public record Facet(String field, List<FacetRow> values, boolean truncated) {}

  private final AuditLogQuery query;
  private final TenantClock clock;
  private final BranchScopeService scope;

  public AuditLogSearchService(AuditLogQuery query, TenantClock clock, BranchScopeService scope) {
    this.query = query;
    this.clock = clock;
    this.scope = scope;
  }

  @Transactional(readOnly = true)
  public Page<AuditLog> list(Filter filter, Pageable pageable) {
    Criteria criteria = criteria(filter);
    List<AuditLog> rows =
        query.page(
            criteria, orderBy(pageable.getSort()), pageable.getPageSize(), pageable.getOffset());
    return new PageImpl<>(rows, pageable, query.count(criteria));
  }

  @Transactional(readOnly = true)
  public List<Facet> facets(Filter filter, String facet, String q) {
    List<FacetField> fields;
    if (facet == null || facet.isBlank()) {
      fields = List.of(FacetField.values());
    } else {
      FacetField field = FacetField.ofKey(facet);
      if (field == null) {
        throw new BusinessException(
            HttpStatus.BAD_REQUEST, "FACET_INVALID", "Bilinmeyen süzgeç alanı: " + facet);
      }
      fields = List.of(field);
    }
    Criteria criteria = criteria(filter);
    List<Facet> result = new ArrayList<>();
    for (FacetField field : fields) {
      List<FacetRow> rows = query.facet(field, criteria, q, FACET_LIMIT + 1);
      boolean truncated = rows.size() > FACET_LIMIT;
      result.add(
          new Facet(field.key(), truncated ? rows.subList(0, FACET_LIMIT) : rows, truncated));
    }
    return result;
  }

  private Criteria criteria(Filter filter) {
    if (filter.from() != null && filter.to() != null && filter.to().isBefore(filter.from())) {
      throw new BusinessException(
          HttpStatus.BAD_REQUEST, "DATE_RANGE_INVALID", "Bitiş tarihi başlangıçtan önce olamaz.");
    }
    String search =
        filter.search() == null || filter.search().isBlank()
            ? null
            : filter.search().strip().toLowerCase(Locale.ROOT);
    return new Criteria(
        filter.eventType(),
        filter.actor(),
        filter.from() == null ? null : clock.startOf(filter.from()),
        filter.to() == null ? null : clock.startOf(filter.to().plusDays(1)),
        search,
        scope.allowedOrNull());
  }

  private static String orderBy(Sort sort) {
    List<String> parts = new ArrayList<>();
    for (Sort.Order order : sort) {
      String column = SORTABLE.get(order.getProperty());
      if (column != null) {
        parts.add(column + (order.isAscending() ? " asc" : " desc"));
      }
    }
    return parts.isEmpty() ? "l.created_at desc" : String.join(", ", parts);
  }
}
