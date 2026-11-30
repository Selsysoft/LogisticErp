package org.ece.blackrose.personnel.employment;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.ece.blackrose.personnel.employment.EmploymentDtos.EmploymentRequest;
import org.ece.blackrose.personnel.employment.EmploymentDtos.EmploymentResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** İstihdam dönemi (P11-B3): okuma PERSONNEL_VIEW, yazma PERSONNEL_EDIT. */
@RestController
@RequestMapping("/api/v1/personnel")
public class EmploymentController {

  private static final String VIEW = "hasAuthority('PERSONNEL_VIEW')";
  private static final String EDIT = "hasAuthority('PERSONNEL_EDIT')";

  private final EmploymentService employments;

  public EmploymentController(EmploymentService employments) {
    this.employments = employments;
  }

  @GetMapping("/{id}/employments")
  @PreAuthorize(VIEW)
  List<EmploymentResponse> list(@PathVariable UUID id) {
    return employments.list(id);
  }

  @PostMapping("/{id}/employments")
  @ResponseStatus(HttpStatus.CREATED)
  @PreAuthorize(EDIT)
  EmploymentResponse create(@PathVariable UUID id, @Valid @RequestBody EmploymentRequest request) {
    return employments.create(id, request);
  }

  @PutMapping("/employments/{employmentId}")
  @PreAuthorize(EDIT)
  EmploymentResponse update(
      @PathVariable UUID employmentId, @Valid @RequestBody EmploymentRequest request) {
    return employments.update(employmentId, request);
  }
}
