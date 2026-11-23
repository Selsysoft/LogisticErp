package org.ece.blackrose.reporting.web;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.ece.blackrose.common.completeness.CompletenessService;
import org.ece.blackrose.common.completeness.CompletenessService.ReportGroup;
import org.ece.blackrose.common.completeness.CompletenessTypes.Subject;
import org.ece.blackrose.common.error.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Eksikler raporu (P5-B5, DA R.68/R.17): eksiği olan kayıtlar varlık türüne göre gruplu (tür,
 * kimlik, ad, eksik kodları). Süzgeç: {@code subject}, {@code code} (eksik türü), {@code search}
 * (ad). İş yeri kapsamı uygulanır; kapalı kural görünmez. Her tür kendi modül iznini ister (sefer
 * {@code SHIPMENT_VIEW}, araç/sürücü {@code FLEET_VIEW}, personel {@code PERSONNEL_VIEW}, cari
 * {@code CRM_VIEW} ya da {@code FINANCE_VIEW}, masraf {@code FINANCE_VIEW}): izinsiz tür sessizce
 * atlanır, açıkça istenirse 403.
 */
@RestController
@RequestMapping("/api/v1/reports")
public class CompletenessReportController {

  private static final String VIEW = "hasAuthority('REPORT_VIEW')";

  private final CompletenessService service;

  public CompletenessReportController(CompletenessService service) {
    this.service = service;
  }

  @GetMapping("/completeness")
  @PreAuthorize(VIEW)
  List<ReportGroup> completeness(
      @RequestParam(required = false) List<Subject> subject,
      @RequestParam(required = false) List<String> code,
      @RequestParam(required = false) String search) {
    Set<String> authorities = authorities();
    Set<Subject> permitted = EnumSet.noneOf(Subject.class);
    for (Subject candidate : Subject.values()) {
      if (permitted(candidate, authorities)) {
        permitted.add(candidate);
      }
    }
    Set<Subject> wanted;
    if (subject == null || subject.isEmpty()) {
      wanted = permitted;
    } else {
      wanted = EnumSet.copyOf(subject);
      if (!permitted.containsAll(wanted)) {
        throw new BusinessException(
            HttpStatus.FORBIDDEN,
            "COMPLETENESS_SUBJECT_FORBIDDEN",
            "Bu kayıt türünün eksiklerini görme yetkiniz yok.");
      }
    }
    if (wanted.isEmpty()) {
      return List.of();
    }
    return service.report(wanted, code, search);
  }

  static boolean permitted(Subject subject, Set<String> authorities) {
    return switch (subject) {
      case SHIPMENT -> authorities.contains("SHIPMENT_VIEW");
      case VEHICLE, DRIVER, ASSET_ASSIGNMENT -> authorities.contains("FLEET_VIEW");
      case PERSONNEL -> authorities.contains("PERSONNEL_VIEW");
      case ACCOUNT -> authorities.contains("CRM_VIEW") || authorities.contains("FINANCE_VIEW");
      case EXPENSE, PAYMENT_EVIDENCE -> authorities.contains("FINANCE_VIEW");
    };
  }

  private static Set<String> authorities() {
    Set<String> result = new HashSet<>();
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth != null) {
      auth.getAuthorities().forEach(authority -> result.add(authority.getAuthority()));
    }
    return result;
  }
}
