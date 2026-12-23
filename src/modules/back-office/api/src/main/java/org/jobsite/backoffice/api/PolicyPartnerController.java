package org.jobsite.backoffice.api;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.backoffice.api.dto.AdjustMatchingPolicyRequest;
import org.jobsite.backoffice.api.dto.ReasonRequest;
import org.jobsite.backoffice.api.dto.RecommendationRequest;
import org.jobsite.backoffice.api.dto.RollbackRequest;
import org.jobsite.backoffice.application.command.AdjustMatchingPolicy;
import org.jobsite.backoffice.application.command.ApprovePartner;
import org.jobsite.backoffice.application.command.PublishTaxonomyRelease;
import org.jobsite.backoffice.application.command.ReinstatePartner;
import org.jobsite.backoffice.application.command.RollbackMatchingPolicy;
import org.jobsite.backoffice.application.command.SetPartnerRecommended;
import org.jobsite.backoffice.application.command.SuspendPartner;
import org.jobsite.backoffice.application.query.GetMatchingPolicy;
import org.jobsite.backoffice.application.query.ListOnboardedPartners;
import org.jobsite.backoffice.application.query.ListPurgeRuns;
import org.jobsite.backoffice.domain.model.MatchingFactor;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Matching policy, taxonomy release, partners and the purge-run view (package 12). */
@RestController
@RequestMapping("/api/v1/admin")
public class PolicyPartnerController {

  private static final String ADMIN = "hasRole('ADMIN')";
  private static final String POLICY = "hasAnyRole('MATCHING_POLICY_OWNER','ADMIN')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public PolicyPartnerController(CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/matching-policy")
  @PreAuthorize(POLICY)
  public ResponseEntity<?> policy() {
    return ResultResponses.ok(
        queries.ask(new GetMatchingPolicy(currentUser.actor())), Dtos::policy);
  }

  @PutMapping("/matching-policy")
  @PreAuthorize(POLICY)
  public ResponseEntity<?> adjust(@RequestBody(required = false) AdjustMatchingPolicyRequest body) {
    if (body == null || body.threshold() == null || body.weights() == null) {
      throw invalid("threshold and weights are required");
    }
    Map<MatchingFactor, BigDecimal> weights = new EnumMap<>(MatchingFactor.class);
    body.weights()
        .forEach((name, weight) -> {
          try {
            weights.put(MatchingFactor.valueOf(name), weight);
          } catch (IllegalArgumentException e) {
            throw invalid("weights: unknown factor " + name);
          }
        });
    return AdminResponses.action(
        commands.send(
            new AdjustMatchingPolicy(
                body.threshold(), weights, body.reason(), currentUser.actor())));
  }

  @PostMapping("/matching-policy/rollback")
  @PreAuthorize(POLICY)
  public ResponseEntity<?> rollback(@RequestBody(required = false) RollbackRequest body) {
    if (body == null || body.toVersion() == null) {
      throw invalid("toVersion is required");
    }
    return AdminResponses.action(
        commands.send(
            new RollbackMatchingPolicy(body.toVersion(), body.reason(), currentUser.actor())));
  }

  @PostMapping("/taxonomy-releases")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> publishTaxonomy() {
    return AdminResponses.action(commands.send(new PublishTaxonomyRelease(currentUser.actor())));
  }

  @GetMapping("/partners")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> partners(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return ResultResponses.ok(
        queries.ask(new ListOnboardedPartners(page, size, currentUser.actor())),
        p -> Dtos.page(p, Dtos::partner));
  }

  @PostMapping("/partners/{partnerId}/approval")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> approve(@PathVariable UUID partnerId) {
    return AdminResponses.action(
        commands.send(new ApprovePartner(new PartnerId(partnerId), currentUser.actor())));
  }

  @PostMapping("/partners/{partnerId}/recommendation")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> recommend(
      @PathVariable UUID partnerId, @RequestBody(required = false) RecommendationRequest body) {
    if (body == null || body.recommended() == null) {
      throw invalid("recommended is required");
    }
    return AdminResponses.action(
        commands.send(
            new SetPartnerRecommended(
                new PartnerId(partnerId), body.recommended(), currentUser.actor())));
  }

  @PostMapping("/partners/{partnerId}/suspension")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> suspend(
      @PathVariable UUID partnerId, @RequestBody(required = false) ReasonRequest body) {
    return AdminResponses.action(
        commands.send(
            new SuspendPartner(
                new PartnerId(partnerId),
                body == null ? null : body.reason(),
                currentUser.actor())));
  }

  @PostMapping("/partners/{partnerId}/reinstatement")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> reinstate(@PathVariable UUID partnerId) {
    return AdminResponses.action(
        commands.send(new ReinstatePartner(new PartnerId(partnerId), currentUser.actor())));
  }

  @GetMapping("/compliance/purge-runs")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> purgeRuns(@RequestParam(defaultValue = "10") int limit) {
    return ResultResponses.ok(
        queries.ask(new ListPurgeRuns(limit, currentUser.actor())),
        runs -> runs.stream().map(Dtos::purgeRun).toList());
  }

  private static ResultFailureException invalid(String message) {
    return new ResultFailureException(Error.validation(CommonCodes.VALIDATION_FAILED, message));
  }
}
