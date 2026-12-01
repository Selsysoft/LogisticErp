package org.ece.blackrose.alert;

import java.util.List;
import java.util.UUID;
import org.ece.blackrose.alert.AlertDtos.AlertFacet;
import org.ece.blackrose.alert.AlertDtos.AlertFilter;
import org.ece.blackrose.alert.AlertDtos.AlertListResponse;
import org.ece.blackrose.alert.AlertDtos.AlertSummaryResponse;
import org.ece.blackrose.alert.AlertTypes.AlertCategory;
import org.ece.blackrose.alert.AlertTypes.AlertSeverity;
import org.ece.blackrose.alert.AlertTypes.AlertSubjectType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Uyarı merkezi (Paket 15 K4): FLEET_VIEW; iş yeri kapsamı ve personel izni serviste. Süzgeçler çok
 * değerlidir ({@code severity=OVERDUE&severity=MISSING}); boş süzgeç süzmez.
 */
@RestController
@RequestMapping("/api/v1/alerts")
public class AlertController {

  private static final String VIEW = "hasAuthority('FLEET_VIEW')";

  private final AlertService alerts;

  public AlertController(AlertService alerts) {
    this.alerts = alerts;
  }

  /** Konu başına gruplu uyarılar: en kötü seviye, en erken tarih, ad. */
  @GetMapping
  @PreAuthorize(VIEW)
  public AlertListResponse list(
      @RequestParam(required = false) List<AlertSeverity> severity,
      @RequestParam(required = false) List<AlertCategory> category,
      @RequestParam(required = false) List<AlertSubjectType> subjectType,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) String q) {
    return alerts.list(new AlertFilter(severity, category, subjectType, branchId, q));
  }

  /** Alanlar: severity, category, subjectType, branch; sayım o alan dışındaki süzgeçlerle. */
  @GetMapping("/facets")
  @PreAuthorize(VIEW)
  public List<AlertFacet> facets(
      @RequestParam(required = false) List<AlertSeverity> severity,
      @RequestParam(required = false) List<AlertCategory> category,
      @RequestParam(required = false) List<AlertSubjectType> subjectType,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) String q) {
    return alerts.facets(new AlertFilter(severity, category, subjectType, branchId, q));
  }

  /** Zil sayacı: {@code badgeCount = overdue + critical} (eksik ve yaklaşan sayılmaz). */
  @GetMapping("/summary")
  @PreAuthorize(VIEW)
  public AlertSummaryResponse summary() {
    return alerts.summary();
  }
}
