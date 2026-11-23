package org.ece.blackrose.fleet.web;

import jakarta.validation.Valid;
import java.util.List;
import org.ece.blackrose.fleet.service.AssignmentSuggestionService;
import org.ece.blackrose.fleet.web.AssignmentSuggestionDtos.SuggestionRequest;
import org.ece.blackrose.fleet.web.AssignmentSuggestionDtos.SuggestionResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sefer kaydedilmeden takım önerisi (P6-B9); okuma niteliğindedir, kayıt yazmaz. */
@RestController
@RequestMapping("/api/v1/fleet")
public class AssignmentSuggestionController {

  private static final String DISPATCH = "hasAuthority('SHIPMENT_DISPATCH')";

  private final AssignmentSuggestionService suggestions;

  public AssignmentSuggestionController(AssignmentSuggestionService suggestions) {
    this.suggestions = suggestions;
  }

  @PostMapping("/assignment-suggestions")
  @PreAuthorize(DISPATCH)
  List<SuggestionResponse> suggest(@Valid @RequestBody SuggestionRequest request) {
    return suggestions.suggest(request);
  }
}
