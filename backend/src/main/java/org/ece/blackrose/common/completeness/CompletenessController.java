package org.ece.blackrose.common.completeness;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.ece.blackrose.common.completeness.CompletenessService.RuleSetting;
import org.ece.blackrose.common.completeness.CompletenessService.RuleToggle;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Eksik durum kurallarının firma ayarı (P5-B5): kural listesi ve aç/kapat. */
@RestController
@RequestMapping("/api/v1/settings/completeness-rules")
public class CompletenessController {

  private static final String MANAGE = "hasAuthority('COMPANY_MANAGE')";

  /** Tek kuralın yeni durumu. */
  @Schema(name = "CompletenessRuleToggleRequest")
  public record RuleToggleRequest(
      @NotBlank @Size(max = 60) @Pattern(regexp = "^[A-Z0-9_]{1,60}$") String code,
      @NotNull Boolean enabled) {}

  /** Toplu güncelleme: değişmeyen kural yok sayılır. */
  @Schema(name = "UpdateCompletenessRulesRequest")
  public record UpdateRulesRequest(
      @NotEmpty @Size(max = 100) List<@Valid RuleToggleRequest> rules) {}

  private final CompletenessService service;

  public CompletenessController(CompletenessService service) {
    this.service = service;
  }

  @GetMapping
  @PreAuthorize(MANAGE)
  List<RuleSetting> list() {
    return service.settings();
  }

  @PutMapping
  @PreAuthorize(MANAGE)
  List<RuleSetting> update(@Valid @RequestBody UpdateRulesRequest request) {
    return service.update(
        request.rules().stream().map(r -> new RuleToggle(r.code(), r.enabled())).toList());
  }
}
