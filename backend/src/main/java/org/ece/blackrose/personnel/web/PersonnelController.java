package org.ece.blackrose.personnel.web;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.web.PageResponse;
import org.ece.blackrose.personnel.domain.PersonnelTypes.PersonnelStatus;
import org.ece.blackrose.personnel.service.PersonnelService;
import org.ece.blackrose.personnel.service.PersonnelService.Filter;
import org.ece.blackrose.personnel.web.PersonnelDtos.CreatePersonnelRequest;
import org.ece.blackrose.personnel.web.PersonnelDtos.FromDriversResponse;
import org.ece.blackrose.personnel.web.PersonnelDtos.PersonnelFacet;
import org.ece.blackrose.personnel.web.PersonnelDtos.PersonnelPersonalDataResponse;
import org.ece.blackrose.personnel.web.PersonnelDtos.PersonnelResponse;
import org.ece.blackrose.personnel.web.PersonnelDtos.UpdatePersonnelRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Personel kartı (P5-B4): liste/süzgeç, detay, ekle/güncelle, düz kişisel veri, sürücülerden. */
@RestController
@RequestMapping("/api/v1/personnel")
public class PersonnelController {

  private static final String VIEW = "hasAuthority('PERSONNEL_VIEW')";
  private static final String EDIT = "hasAuthority('PERSONNEL_EDIT')";

  private final PersonnelService personnel;

  public PersonnelController(PersonnelService personnel) {
    this.personnel = personnel;
  }

  /** Süzgeçli liste; T.C./IBAN yalnız maskeli. Aramada 11 haneli değer T.C. no ile de eşleşir. */
  @GetMapping
  @PreAuthorize(VIEW)
  PageResponse<PersonnelResponse> list(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<UUID> companyId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) List<String> position,
      @RequestParam(required = false) List<PersonnelStatus> status,
      @RequestParam(required = false) Boolean driver,
      Pageable pageable) {
    return PageResponse.from(
        personnel.list(new Filter(search, companyId, branchId, position, status, driver), pageable),
        row -> row);
  }

  /** Süzgeç adetleri (kaskad): {@code facet} boşsa tüm alanlar; {@code q} etikette arar. */
  @GetMapping("/facets")
  @PreAuthorize(VIEW)
  List<PersonnelFacet> facets(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) List<UUID> companyId,
      @RequestParam(required = false) List<UUID> branchId,
      @RequestParam(required = false) List<String> position,
      @RequestParam(required = false) List<PersonnelStatus> status,
      @RequestParam(required = false) Boolean driver,
      @RequestParam(required = false) String facet,
      @RequestParam(required = false) String q) {
    return personnel.facets(
        new Filter(search, companyId, branchId, position, status, driver), facet, q);
  }

  @GetMapping("/{id}")
  @PreAuthorize(VIEW)
  PersonnelResponse get(@PathVariable UUID id) {
    return personnel.get(id);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  PersonnelResponse create(@Valid @RequestBody CreatePersonnelRequest request) {
    return personnel.create(request);
  }

  @PutMapping("/{id}")
  @PreAuthorize(EDIT)
  PersonnelResponse update(
      @PathVariable UUID id, @Valid @RequestBody UpdatePersonnelRequest request) {
    return personnel.update(id, request);
  }

  /** Düz T.C. no, IBAN ve adres: yalnız düzenleme izniyle, denetim olayıyla (O-19 kalıbı). */
  @GetMapping("/{id}/personal-data")
  @PreAuthorize(EDIT)
  PersonnelPersonalDataResponse personalData(@PathVariable UUID id) {
    return personnel.personalData(id);
  }

  /** Mevcut sürücülerden kart ve şirkete bağlı cari üretimi (idempotent). */
  @PostMapping("/from-drivers")
  @PreAuthorize(EDIT)
  FromDriversResponse fromDrivers() {
    return personnel.fromDrivers();
  }
}
