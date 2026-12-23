package org.jobsite.matching.api;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.api.dto.CandidateSearchRequest;
import org.jobsite.matching.application.command.SearchCandidates;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Candidate search of the signed-in employer (package §12); publishes #52 per search. */
@RestController
@RequestMapping("/api/v1/candidate-searches")
public class CandidateSearchController {

  private static final String ROLE = "hasAnyRole('EMPLOYER_OWNER','EMPLOYER_RECRUITER')";

  private final CommandBus commands;
  private final CurrentUser currentUser;

  public CandidateSearchController(CommandBus commands, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @PostMapping
  @PreAuthorize(ROLE)
  public ResponseEntity<?> search(
      @RequestBody(required = false) CandidateSearchRequest body,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    Paging.check(page, size);
    CandidateSearchRequest r =
        body == null ? new CandidateSearchRequest(null, null, null, null, null, null, null) : body;
    return ResultResponses.ok(
        commands.send(
            new SearchCandidates(
                currentUser.actor(),
                set(r.skillCodes()),
                r.minEducationLevel(),
                set(r.trainingProgramCodes()),
                r.minYearsExperience(),
                set(r.governorateCodes()),
                r.availability(),
                r.forJobPostingId() == null ? null : new JobPostingId(r.forJobPostingId()),
                page,
                size)),
        Dtos::cards);
  }

  private static java.util.Set<String> set(List<String> values) {
    return values == null ? new HashSet<>() : new HashSet<>(values);
  }
}
