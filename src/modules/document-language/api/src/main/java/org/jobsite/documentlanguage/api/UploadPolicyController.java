package org.jobsite.documentlanguage.api;

import java.util.List;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.documentlanguage.api.dto.UploadPolicyResponse;
import org.jobsite.documentlanguage.application.query.GetUploadPolicy;
import org.jobsite.documentlanguage.application.query.ListUploadPolicies;
import org.jobsite.documentlanguage.contracts.api.DocumentPurpose;
import org.jobsite.documentlanguage.domain.model.DocumentLanguageErrors;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Upload policies for any client, guests included, before upload (package §12; AC-06, AC-12). */
@RestController
@RequestMapping("/api/v1/document-upload-policies")
public class UploadPolicyController {

  private final QueryBus queries;

  public UploadPolicyController(QueryBus queries) {
    this.queries = queries;
  }

  @GetMapping
  @PublicEndpoint
  public ResponseEntity<?> list() {
    return ResultResponses.ok(
        queries.ask(new ListUploadPolicies()),
        (List<org.jobsite.documentlanguage.contracts.api.UploadPolicyView> views) ->
            views.stream().map(UploadPolicyResponse::from).toList());
  }

  @GetMapping("/{purpose}")
  @PublicEndpoint
  public ResponseEntity<?> get(@PathVariable("purpose") String purpose) {
    return ResultResponses.ok(
        queries.ask(new GetUploadPolicy(parse(purpose))), UploadPolicyResponse::from);
  }

  private static DocumentPurpose parse(String purpose) {
    try {
      return DocumentPurpose.valueOf(purpose);
    } catch (IllegalArgumentException e) {
      throw new ResultFailureException(DocumentLanguageErrors.unknownPurpose());
    }
  }
}
