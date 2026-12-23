package org.jobsite.taxonomy.api;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.api.dto.AddOccupationRequest;
import org.jobsite.taxonomy.api.dto.AddReferenceItemRequest;
import org.jobsite.taxonomy.api.dto.AddSkillRequest;
import org.jobsite.taxonomy.api.dto.AddTrainingProgramRequest;
import org.jobsite.taxonomy.api.dto.ProposalResponse;
import org.jobsite.taxonomy.api.dto.ReferenceItemChangeRequest;
import org.jobsite.taxonomy.api.dto.RenameRequest;
import org.jobsite.taxonomy.api.dto.RetireRequest;
import org.jobsite.taxonomy.api.dto.SynonymChangeRequest;
import org.jobsite.taxonomy.api.dto.TermRequest;
import org.jobsite.taxonomy.application.command.ProposeAddOccupationCommand;
import org.jobsite.taxonomy.application.command.ProposeAddReferenceItemCommand;
import org.jobsite.taxonomy.application.command.ProposeAddSkillCommand;
import org.jobsite.taxonomy.application.command.ProposeAddTrainingProgramCommand;
import org.jobsite.taxonomy.application.command.ProposeReferenceItemChangeCommand;
import org.jobsite.taxonomy.application.command.ProposeRenameCommand;
import org.jobsite.taxonomy.application.command.ProposeRetireCommand;
import org.jobsite.taxonomy.application.command.ProposeSynonymChangeCommand;
import org.jobsite.taxonomy.application.command.PublishTaxonomyReleaseCommand;
import org.jobsite.taxonomy.application.command.WithdrawProposalCommand;
import org.jobsite.taxonomy.application.query.GetCurrentChangeSet;
import org.jobsite.taxonomy.application.query.GetRelease;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.TermView;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * BC-02 curation endpoints: the draft change set and publishing (§12). ADMIN with MFA (403 {@code
 * COMMON_FORBIDDEN} / {@code COMMON_MFA_REQUIRED}, Q-BC02-P03).
 */
@RestController
@RequestMapping("/api/v1/")
public class TaxonomyAdminController {

  private static final String CHANGE_SET = "/taxonomy-change-sets/current";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public TaxonomyAdminController(CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping(CHANGE_SET)
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> currentChangeSet() {
    return ResultResponses.ok(queries.ask(new GetCurrentChangeSet()), ApiMapper::changeSet);
  }

  @PostMapping(CHANGE_SET + "/skills")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> proposeSkill(@RequestBody AddSkillRequest r) {
    return proposed(
        commands.send(
            new ProposeAddSkillCommand(
                r.code(),
                r.labelAr(),
                r.labelEn(),
                r.skillType(),
                terms(r.synonyms()),
                r.externalRef(),
                currentUser.actor())));
  }

  @PostMapping(CHANGE_SET + "/occupations")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> proposeOccupation(@RequestBody AddOccupationRequest r) {
    return proposed(
        commands.send(
            new ProposeAddOccupationCommand(
                r.code(),
                r.labelAr(),
                r.labelEn(),
                r.parentCode(),
                r.externalRef(),
                currentUser.actor())));
  }

  @PostMapping(CHANGE_SET + "/training-programs")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> proposeTrainingProgram(@RequestBody AddTrainingProgramRequest r) {
    return proposed(
        commands.send(
            new ProposeAddTrainingProgramCommand(
                r.code(), r.labelAr(), r.labelEn(), r.provider(), currentUser.actor())));
  }

  @PostMapping(CHANGE_SET + "/reference-lists/{listKey}/items")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> proposeReferenceItem(
      @PathVariable("listKey") String listKey, @RequestBody AddReferenceItemRequest r) {
    Optional<ReferenceListKey> key = TaxonomyReadController.listKey(listKey);
    if (key.isEmpty()) {
      return ResultResponses.ok(Result.failure(TaxonomyErrors.referenceListNotFound()), x -> x);
    }
    return proposed(
        commands.send(
            new ProposeAddReferenceItemCommand(
                key.get(),
                r.code(),
                r.labelAr(),
                r.labelEn(),
                r.order(),
                r.attributes(),
                currentUser.actor())));
  }

  @PostMapping(CHANGE_SET + "/renames")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> proposeRename(@RequestBody RenameRequest r) {
    Optional<TaxonomyItemType> type = itemType(r.itemType());
    if (type.isEmpty()) {
      return ResultResponses.ok(Result.failure(TaxonomyErrors.itemNotFound()), x -> x);
    }
    return proposed(
        commands.send(
            new ProposeRenameCommand(
                type.get(), r.code(), r.labelAr(), r.labelEn(), currentUser.actor())));
  }

  @PostMapping(CHANGE_SET + "/synonym-changes")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> proposeSynonymChange(@RequestBody SynonymChangeRequest r) {
    var code = SkillCode.of(r.skillCode());
    if (code.isFailure()) {
      return ResultResponses.ok(Result.failure(TaxonomyErrors.itemNotFound()), x -> x);
    }
    return proposed(
        commands.send(
            new ProposeSynonymChangeCommand(
                code.value(), terms(r.synonyms()), currentUser.actor())));
  }

  @PostMapping(CHANGE_SET + "/retirements")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> proposeRetire(@RequestBody RetireRequest r) {
    Optional<TaxonomyItemType> type = itemType(r.itemType());
    if (type.isEmpty()) {
      return ResultResponses.ok(Result.failure(TaxonomyErrors.itemNotFound()), x -> x);
    }
    return proposed(
        commands.send(
            new ProposeRetireCommand(type.get(), r.code(), r.replacedBy(), currentUser.actor())));
  }

  @PostMapping(CHANGE_SET + "/reference-item-changes")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> proposeReferenceItemChange(@RequestBody ReferenceItemChangeRequest r) {
    Optional<ReferenceListKey> key = TaxonomyReadController.listKey(r.listKey());
    if (key.isEmpty()) {
      return ResultResponses.ok(Result.failure(TaxonomyErrors.referenceListNotFound()), x -> x);
    }
    return proposed(
        commands.send(
            new ProposeReferenceItemChangeCommand(
                key.get(), r.code(), r.order(), r.attributes(), currentUser.actor())));
  }

  @DeleteMapping(CHANGE_SET + "/proposals/{proposalId}")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> withdraw(@PathVariable("proposalId") String proposalId) {
    var id = ProposedChangeId.of(proposalId);
    if (id.isFailure()) {
      return ResultResponses.noContent(Result.failure(TaxonomyErrors.proposalNotFound()));
    }
    return ResultResponses.noContent(
        commands.send(new WithdrawProposalCommand(id.value(), currentUser.actor())));
  }

  @PostMapping("/taxonomy-releases")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<?> publish() {
    Result<TaxonomyVersion> version =
        TaxonomyResponses.unprocessable(
            commands.send(new PublishTaxonomyReleaseCommand(currentUser.actor())),
            TaxonomyResponses.PUBLISH_422);
    if (version.isFailure()) {
      return ResultResponses.ok(version, x -> x);
    }
    return ResultResponses.created(
        queries.ask(new GetRelease(version.value())),
        r -> URI.create("/api/v1/taxonomy-releases/" + r.version().value()),
        ApiMapper::release);
  }

  private static ResponseEntity<?> proposed(Result<ProposedChangeId> result) {
    return ResultResponses.created(
        TaxonomyResponses.unprocessable(result, TaxonomyResponses.PROPOSE_422),
        id -> URI.create("/api/v1" + CHANGE_SET + "/proposals/" + id.value()),
        id -> new ProposalResponse(id.value()));
  }

  private static List<TermView> terms(List<TermRequest> terms) {
    return terms == null
        ? List.of()
        : terms.stream()
            .map(t -> t == null ? new TermView(null, null) : new TermView(t.language(), t.term()))
            .toList();
  }

  static Optional<TaxonomyItemType> itemType(String name) {
    if (name == null) {
      return Optional.empty();
    }
    try {
      return Optional.of(TaxonomyItemType.valueOf(name.strip().toUpperCase(Locale.ROOT)));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
