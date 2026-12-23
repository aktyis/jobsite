package org.jobsite.jobseekerprofile.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.application.query.GetCandidateProfileQuery;
import org.jobsite.jobseekerprofile.application.query.GetPublicProfileQuery;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public profile pages (US-11) and the employer view of a candidate (G-XQ-33): only the fields the
 * seeker shares; absent member = not shared.
 */
@RestController
@RequestMapping("/api/v1/")
public class PublicProfileController {

  private final QueryBus queries;
  private final CurrentUser currentUser;
  private final ObjectMapper json;

  public PublicProfileController(QueryBus queries, CurrentUser currentUser, ObjectMapper json) {
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
    this.json = Objects.requireNonNull(json, "json");
  }

  @GetMapping("public-profiles/{token}")
  @PublicEndpoint
  public JsonNode publicProfile(@PathVariable String token) {
    return Outcomes.stripNulls(
        json.valueToTree(Outcomes.value(queries.ask(new GetPublicProfileQuery(token)))));
  }

  @GetMapping("candidate-profiles/{jobSeekerId}")
  @PreAuthorize("hasAnyRole('EMPLOYER_OWNER', 'EMPLOYER_RECRUITER')")
  public JsonNode candidateProfile(@PathVariable UUID jobSeekerId) {
    return Outcomes.stripNulls(
        json.valueToTree(
            Outcomes.value(
                queries.ask(
                    new GetCandidateProfileQuery(
                        new JobSeekerId(jobSeekerId), currentUser.actor())))));
  }
}
