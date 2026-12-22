package org.jobsite.matching.api;

import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.api.dto.CandidateSearchRequest;
import org.jobsite.matching.api.dto.TalentPoolMemberRequest;
import org.jobsite.matching.application.command.AddCandidateToTalentPool;
import org.jobsite.matching.application.command.RemoveCandidateFromTalentPool;
import org.jobsite.matching.application.command.SearchCandidates;
import org.jobsite.matching.application.query.GetJobMatchSummaries;
import org.jobsite.matching.application.query.GetTalentPool;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Talent pool, candidate search and job summaries of the signed-in employer (package §12). */
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('EMPLOYER_OWNER','EMPLOYER_RECRUITER')")
public class EmployerMatchingController {

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public EmployerMatchingController(
      CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/employers/me/talent-pool")
  public ResponseEntity<?> talentPool(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    Paging.check(page, size);
    return ResultResponses.ok(
        queries.ask(new GetTalentPool(currentUser.actor(), page, size)), Dtos::cards);
  }

  @PostMapping("/employers/me/talent-pool/members")
  public ResponseEntity<?> addMember(@RequestBody(required = false) TalentPoolMemberRequest body) {
    if (body == null || body.jobSeekerId() == null) {
      throw new ResultFailureException(
          Error.validation(CommonCodes.VALIDATION_FAILED, "jobSeekerId: is required"));
    }
    return ResultResponses.created(
        commands.send(
            new AddCandidateToTalentPool(currentUser.actor(), new JobSeekerId(body.jobSeekerId()))),
        v -> URI.create("/api/v1/employers/me/talent-pool/members/" + body.jobSeekerId()));
  }

  @DeleteMapping("/employers/me/talent-pool/members/{jobSeekerId}")
  public ResponseEntity<Void> removeMember(@PathVariable UUID jobSeekerId) {
    return ResultResponses.noContent(
        commands.send(
            new RemoveCandidateFromTalentPool(currentUser.actor(), new JobSeekerId(jobSeekerId))));
  }

  @PostMapping("/candidate-searches")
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

  @GetMapping("/employers/me/job-match-summaries")
  public ResponseEntity<?> summaries() {
    return ResultResponses.ok(
        queries.ask(new GetJobMatchSummaries(currentUser.actor())),
        list -> list.stream().map(Dtos::summary).toList());
  }

  private static java.util.Set<String> set(List<String> values) {
    return values == null ? new HashSet<>() : new HashSet<>(values);
  }
}
