package org.ece.blackrose.personnel.salary;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.personnel.salary.SalaryDefinitionService.Filter;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryBulkRequest;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryBulkResponse;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryDefinitionRequest;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryDefinitionResponse;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryDefinitionRowResponse;
import org.ece.blackrose.personnel.salary.SalaryDtos.SalaryFacet;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Maaş tanımı (P8-B1): Ana ödeme (resmi net) ve Ek ödeme (elden net). Okuma PAYROLL_VIEW, yazma
 * PAYROLL_MANAGE; ikisi de korumalı izindir (yalnız sahip verir).
 */
@RestController
@RequestMapping("/api/v1/personnel")
public class SalaryDefinitionController {

  private static final String VIEW = "hasAuthority('PAYROLL_VIEW')";
  private static final String MANAGE = "hasAuthority('PAYROLL_MANAGE')";

  private final SalaryDefinitionService salaries;

  public SalaryDefinitionController(SalaryDefinitionService salaries) {
    this.salaries = salaries;
  }

  /** Personel ve {@code asOf} (boşsa bugün) gününde geçerli tanımı; süzgeçli, sayfalı. */
  @GetMapping("/salary-definitions")
  @PreAuthorize(VIEW)
  PageResponse<SalaryDefinitionRowResponse> list(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<UUID> companyId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) List<String> position,
      @RequestParam(required = false) Boolean defined,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
      Pageable pageable) {
    return PageResponse.from(
        salaries.list(new Filter(search, companyId, branchId, position, defined, asOf), pageable),
        row -> row);
  }

  /** Süzgeç adetleri (kaskad): şirket, iş yeri, görev, tanımı olan/olmayan. */
  @GetMapping("/salary-definitions/facets")
  @PreAuthorize(VIEW)
  List<SalaryFacet> facets(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<UUID> companyId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) List<String> position,
      @RequestParam(required = false) Boolean defined,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
      @RequestParam(required = false) String facet,
      @RequestParam(required = false) String q) {
    return salaries.facets(
        new Filter(search, companyId, branchId, position, defined, asOf), facet, q);
  }

  /** Tanım girişi/değişimi; yanıtta personelin açık borcu ({@code openDebt}). */
  @PutMapping("/{id}/salary-definition")
  @PreAuthorize(MANAGE)
  SalaryDefinitionResponse save(
      @PathVariable UUID id, @Valid @RequestBody SalaryDefinitionRequest request) {
    return salaries.save(id, request);
  }

  /** Tablo girişi: tüm satırlar tek işlemde; satır hatasında hiçbiri yazılmaz. */
  @PostMapping("/salary-definitions/bulk")
  @PreAuthorize(MANAGE)
  SalaryBulkResponse bulk(@Valid @RequestBody SalaryBulkRequest request) {
    return salaries.bulk(request);
  }
}
