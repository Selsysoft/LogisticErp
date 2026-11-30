package org.ece.blackrose.personnel.employment;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.common.error.BusinessException;
import org.ece.blackrose.identity.domain.AuditEvent;
import org.ece.blackrose.identity.service.AuditService;
import org.ece.blackrose.organization.Branch;
import org.ece.blackrose.organization.BranchRepository;
import org.ece.blackrose.organization.BranchScopeService;
import org.ece.blackrose.organization.Company;
import org.ece.blackrose.organization.CompanyRepository;
import org.ece.blackrose.personnel.domain.Personnel;
import org.ece.blackrose.personnel.employment.EmploymentDtos.EmploymentRequest;
import org.ece.blackrose.personnel.employment.EmploymentDtos.EmploymentResponse;
import org.ece.blackrose.personnel.repository.PersonnelRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * İstihdam dönemi (P11-B3, 9.13). Aynı kişinin aynı şirkette dönemleri çakışmaz (422); farklı
 * şirkette eşzamanlı dönemi olabilir. Ücret tutulmaz. Yazım kişi kartı satırı kilitlenerek
 * sıralanır; açık uçlu tek dönem ayrıca kısmi tekil dizinle korunur.
 */
@Service
public class EmploymentService {

  /** Denetim hedefi öneki. */
  public static final String TARGET = "PERSONNEL:";

  private static final LocalDate OPEN_END = LocalDate.of(9999, 12, 31);

  private final EmploymentRepository employments;
  private final PersonnelRepository personnel;
  private final BranchRepository branches;
  private final CompanyRepository companies;
  private final BranchScopeService scope;
  private final AuditService audit;

  public EmploymentService(
      EmploymentRepository employments,
      PersonnelRepository personnel,
      BranchRepository branches,
      CompanyRepository companies,
      BranchScopeService scope,
      AuditService audit) {
    this.employments = employments;
    this.personnel = personnel;
    this.branches = branches;
    this.companies = companies;
    this.scope = scope;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public List<EmploymentResponse> list(UUID personnelId) {
    visible(personnelId);
    return employments.findByPersonnelIdOrderByStartDateAscIdAsc(personnelId).stream()
        .map(this::response)
        .toList();
  }

  @Transactional
  public EmploymentResponse create(UUID personnelId, EmploymentRequest request) {
    Personnel card = visible(personnelId);
    scope.requireNew(request.branchId());
    employments.lockPersonnel(card.getId());
    return save(new PersonnelEmployment(personnelId), request, "created");
  }

  @Transactional
  public EmploymentResponse update(UUID id, EmploymentRequest request) {
    PersonnelEmployment row =
        employments
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "EMPLOYMENT_NOT_FOUND",
                        "İstihdam dönemi bulunamadı."));
    Personnel card = visible(row.getPersonnelId());
    scope.requireForUpdate(request.branchId(), row.getBranchId());
    employments.lockPersonnel(card.getId());
    return save(row, request, "updated");
  }

  private EmploymentResponse save(
      PersonnelEmployment row, EmploymentRequest request, String action) {
    LocalDate start = request.startDate();
    LocalDate end = request.endDate();
    if (end != null && end.isBefore(start)) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "EMPLOYMENT_RANGE_INVALID",
          "Çıkış tarihi girişten önce olamaz.");
    }
    String reason = blankToNull(request.exitReason());
    if (reason != null && end == null) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "EMPLOYMENT_EXIT_REASON_WITHOUT_END",
          "Çıkış nedeni için çıkış tarihi girilmelidir.");
    }
    Branch branch =
        branches
            .findById(request.branchId())
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "BRANCH_NOT_FOUND", "İş yeri bulunamadı."));
    if (!employments
        .overlapping(
            row.getPersonnelId(),
            branch.getCompanyId(),
            row.getId(),
            start,
            end == null ? OPEN_END : end)
        .isEmpty()) {
      throw new BusinessException(
          HttpStatus.UNPROCESSABLE_ENTITY,
          "EMPLOYMENT_OVERLAP",
          "Aynı şirkette bu tarihlerle çakışan istihdam dönemi var.");
    }
    row.apply(
        branch.getCompanyId(),
        branch.getId(),
        blankToNull(request.department()),
        start,
        end,
        reason);
    PersonnelEmployment saved = employments.saveAndFlush(row);
    audit.record(
        AuditEvent.PERSONNEL_EMPLOYMENT_SAVED,
        TARGET + saved.getPersonnelId(),
        action + " " + start + ".." + (end == null ? "" : end));
    return response(saved);
  }

  private EmploymentResponse response(PersonnelEmployment e) {
    String company = companies.findById(e.getCompanyId()).map(Company::getTitle).orElse(null);
    String branch = branches.findById(e.getBranchId()).map(Branch::getName).orElse(null);
    return new EmploymentResponse(
        e.getId(),
        e.getPersonnelId(),
        e.getCompanyId(),
        company,
        e.getBranchId(),
        branch,
        e.getDepartment(),
        e.getStartDate(),
        e.getEndDate(),
        e.getExitReason());
  }

  private Personnel visible(UUID personnelId) {
    Personnel card =
        personnel
            .findById(personnelId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND, "PERSONNEL_NOT_FOUND", "Personel bulunamadı."));
    scope.requireVisible(card.getBranchId());
    return card;
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
