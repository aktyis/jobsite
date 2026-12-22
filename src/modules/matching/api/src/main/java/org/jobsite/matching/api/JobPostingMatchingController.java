package org.jobsite.matching.api;

import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.api.dto.QualificationRequirementRequest;
import org.jobsite.matching.api.dto.ShortlistEntryRequest;
import org.jobsite.matching.application.command.AddToShortlist;
import org.jobsite.matching.application.command.RemoveFromShortlist;
import org.jobsite.matching.application.command.SetJobQualificationRequirement;
import org.jobsite.matching.application.query.GetCandidateFit;
import org.jobsite.matching.application.query.GetJobQualificationRequirement;
import org.jobsite.matching.application.query.GetRankedCandidates;
import org.jobsite.matching.application.query.GetShortlist;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Candidates, shortlist and qualification requirement of one job (package §12). */
@RestController
@RequestMapping("/api/v1/job-postings/{jobPostingId}")
public class JobPostingMatchingController {

  private static final String ROLE = "hasAnyRole('EMPLOYER_OWNER','EMPLOYER_RECRUITER')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public JobPostingMatchingController(
      CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/candidates")
  @PreAuthorize(ROLE)
  public ResponseEntity<?> candidates(
      @PathVariable UUID jobPostingId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    Paging.check(page, size);
    return ResultResponses.ok(
        queries.ask(
            new GetRankedCandidates(
                currentUser.actor(), new JobPostingId(jobPostingId), page, size)),
        Dtos::cards);
  }

  @GetMapping("/candidates/{jobSeekerId}")
  @PreAuthorize(ROLE)
  public ResponseEntity<?> candidate(
      @PathVariable UUID jobPostingId, @PathVariable UUID jobSeekerId) {
    return ResultResponses.ok(
        queries.ask(
            new GetCandidateFit(
                currentUser.actor(), new JobPostingId(jobPostingId), new JobSeekerId(jobSeekerId))),
        Dtos::card);
  }

  @GetMapping("/shortlist")
  @PreAuthorize(ROLE)
  public ResponseEntity<?> shortlist(@PathVariable UUID jobPostingId) {
    return ResultResponses.ok(
        queries.ask(new GetShortlist(currentUser.actor(), new JobPostingId(jobPostingId))),
        Dtos::shortlist);
  }

  @PostMapping("/shortlist/entries")
  @PreAuthorize(ROLE)
  public ResponseEntity<?> addToShortlist(
      @PathVariable UUID jobPostingId, @RequestBody(required = false) ShortlistEntryRequest body) {
    if (body == null || body.jobSeekerId() == null) {
      throw new ResultFailureException(
          Error.validation(CommonCodes.VALIDATION_FAILED, "jobSeekerId: is required"));
    }
    JobPostingId job = new JobPostingId(jobPostingId);
    Result<Void> added =
        commands.send(
            new AddToShortlist(currentUser.actor(), job, new JobSeekerId(body.jobSeekerId())));
    if (added.isFailure()) {
      throw new ResultFailureException(added.error());
    }
    return ResultResponses.created(
        queries.ask(new GetShortlist(currentUser.actor(), job)),
        v ->
            URI.create(
                "/api/v1/job-postings/"
                    + jobPostingId
                    + "/shortlist/entries/"
                    + body.jobSeekerId()),
        Dtos::shortlist);
  }

  @DeleteMapping("/shortlist/entries/{jobSeekerId}")
  @PreAuthorize(ROLE)
  public ResponseEntity<Void> removeFromShortlist(
      @PathVariable UUID jobPostingId, @PathVariable UUID jobSeekerId) {
    return ResultResponses.noContent(
        commands.send(
            new RemoveFromShortlist(
                currentUser.actor(),
                new JobPostingId(jobPostingId),
                new JobSeekerId(jobSeekerId))));
  }

  @GetMapping("/qualification-requirement")
  @PreAuthorize(ROLE)
  public ResponseEntity<?> qualification(@PathVariable UUID jobPostingId) {
    return ResultResponses.ok(
        queries.ask(
            new GetJobQualificationRequirement(
                currentUser.actor(), new JobPostingId(jobPostingId))),
        Dtos::qualification);
  }

  @PutMapping("/qualification-requirement")
  @PreAuthorize(ROLE)
  public ResponseEntity<?> setQualification(
      @PathVariable UUID jobPostingId,
      @RequestBody(required = false) QualificationRequirementRequest body) {
    if (body == null) {
      throw new ResultFailureException(
          Error.validation(CommonCodes.VALIDATION_FAILED, "the request body is required"));
    }
    JobPostingId job = new JobPostingId(jobPostingId);
    List<String> skills =
        body.mandatorySkillCodes() == null ? List.of() : body.mandatorySkillCodes();
    Result<Void> set =
        commands.send(
            new SetJobQualificationRequirement(
                currentUser.actor(),
                job,
                body.minEducationLevel(),
                body.minYearsExperience(),
                new HashSet<>(skills)));
    if (set.isFailure()) {
      throw new ResultFailureException(set.error());
    }
    return ResultResponses.ok(
        queries.ask(new GetJobQualificationRequirement(currentUser.actor(), job)),
        Dtos::qualification);
  }
}
