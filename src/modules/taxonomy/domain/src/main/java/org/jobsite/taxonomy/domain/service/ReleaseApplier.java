package org.jobsite.taxonomy.domain.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.domain.model.CatalogItem;
import org.jobsite.taxonomy.domain.model.ItemCodes;
import org.jobsite.taxonomy.domain.model.LocalizedTerm;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.Proposal;
import org.jobsite.taxonomy.domain.model.ProposalData;
import org.jobsite.taxonomy.domain.model.ProposedChange;
import org.jobsite.taxonomy.domain.model.ReferenceItemRef;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.ReleaseChange;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TrainingProgram;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;

/**
 * Applies a draft to the item aggregates as release {@code version} (BC-02 §7, §14.1 step 3): in
 * proposal order, one {@link ReleaseChange} per proposal, every changed item stamped with the
 * version; then re-checks INV-01…07 and INV-15 on the post-release state. Works on copies: nothing
 * is saved and no repository instance is mutated — the caller saves the {@link ReleasePlan}.
 */
public final class ReleaseApplier {

  private final SkillRepository skills;
  private final OccupationRepository occupations;
  private final TrainingProgramRepository trainingPrograms;
  private final ReferenceListRepository referenceLists;
  private final RepositorySynonymIndex synonymIndex;
  private final OccupationHierarchySpecification hierarchy = new OccupationHierarchySpecification();
  private final ReplacementSpecification replacement = new ReplacementSpecification();

  public ReleaseApplier(
      SkillRepository skills,
      OccupationRepository occupations,
      TrainingProgramRepository trainingPrograms,
      ReferenceListRepository referenceLists) {
    this.skills = Objects.requireNonNull(skills, "skills");
    this.occupations = Objects.requireNonNull(occupations, "occupations");
    this.trainingPrograms = Objects.requireNonNull(trainingPrograms, "trainingPrograms");
    this.referenceLists = Objects.requireNonNull(referenceLists, "referenceLists");
    this.synonymIndex = new RepositorySynonymIndex(skills);
  }

  /** The plan of release {@code version}, or the first violated invariant. */
  public Result<ReleasePlan> apply(TaxonomyChangeSet draft, TaxonomyVersion version) {
    WorkingState state = new WorkingState(skills, occupations, trainingPrograms, referenceLists);
    List<ReleaseChange> changes = new ArrayList<>();
    for (ProposedChange change : draft.proposals()) {
      Result<Void> applied = applyOne(change.proposal(), version, state);
      if (applied.isFailure()) {
        return Result.failure(applied.error());
      }
      changes.add(new ReleaseChange(change.itemType(), change.code(), change.changeType()));
    }
    List<Proposal> proposals = draft.pendingProposals();
    Result<Void> recheck = checkSynonyms(state);
    if (recheck.isSuccess()) {
      recheck = checkHierarchy(proposals, state);
    }
    if (recheck.isSuccess()) {
      recheck = checkReplacements(proposals, state);
    }
    if (recheck.isFailure()) {
      return Result.failure(recheck.error());
    }
    return Result.success(
        new ReleasePlan(
            changes,
            state.changedSkills(),
            state.changedOccupations(),
            state.changedPrograms(),
            state.changedLists()));
  }

  private Result<Void> applyOne(Proposal p, TaxonomyVersion version, WorkingState state) {
    return switch (p.data()) {
      case ProposalData.AddSkill a -> {
        SkillCode code = new SkillCode(p.code());
        if (state.skill(code).isPresent()) {
          yield Result.failure(TaxonomyErrors.codeAlreadyExists());
        }
        state.put(Skill.add(code, a.label(), a.type(), a.synonyms(), a.externalRef(), version));
        yield Result.success();
      }
      case ProposalData.AddOccupation a -> {
        OccupationCode code = new OccupationCode(p.code());
        if (state.occupation(code).isPresent()) {
          yield Result.failure(TaxonomyErrors.codeAlreadyExists());
        }
        state.put(Occupation.add(code, a.label(), a.parent(), a.externalRef(), version));
        yield Result.success();
      }
      case ProposalData.AddTrainingProgram a -> {
        TrainingProgramCode code = new TrainingProgramCode(p.code());
        if (state.program(code).isPresent()) {
          yield Result.failure(TaxonomyErrors.codeAlreadyExists());
        }
        state.put(TrainingProgram.add(code, a.label(), a.provider(), version));
        yield Result.success();
      }
      case ProposalData.AddReferenceItem a ->
          onList(
              p,
              state,
              (list, ref) ->
                  list.addItem(ref.code(), a.label(), a.order(), a.attributes(), version));
      case ProposalData.ChangeReferenceItem c ->
          onList(p, state, (list, ref) -> list.changeItem(ref.code(), c.order(), c.attributes()));
      case ProposalData.RenameItem r -> rename(p, r, version, state);
      case ProposalData.ChangeSynonyms c -> {
        Optional<Skill> skill = state.skill(new SkillCode(p.code()));
        if (skill.isEmpty()) {
          yield Result.failure(TaxonomyErrors.itemNotFound());
        }
        boolean frees = !LocalizedTerm.sameTerms(skill.get().synonyms(), c.synonyms());
        Result<Void> done = skill.get().changeSynonyms(c.synonyms(), version);
        if (done.isSuccess()) {
          state.changedSkill(skill.get(), frees);
        }
        yield done;
      }
      case ProposalData.RetireItem r -> retire(p, r, version, state);
    };
  }

  private Result<Void> rename(
      Proposal p, ProposalData.RenameItem r, TaxonomyVersion version, WorkingState state) {
    return switch (p.itemType()) {
      case SKILL ->
          withItem(
              state.skill(new SkillCode(p.code())),
              s -> {
                Result<Void> done = s.rename(r.label(), version);
                if (done.isSuccess()) {
                  state.changedSkill(s, false);
                }
                return done;
              });
      case OCCUPATION ->
          withItem(
              state.occupation(new OccupationCode(p.code())),
              o -> {
                Result<Void> done = o.rename(r.label(), version);
                if (done.isSuccess()) {
                  state.changedOccupation(o);
                }
                return done;
              });
      case TRAINING_PROGRAM ->
          withItem(
              state.program(new TrainingProgramCode(p.code())),
              t -> {
                Result<Void> done = t.rename(r.label(), version);
                if (done.isSuccess()) {
                  state.changedProgram(t);
                }
                return done;
              });
      case REFERENCE_ITEM ->
          onList(p, state, (list, ref) -> list.renameItem(ref.code(), r.label()));
    };
  }

  private Result<Void> retire(
      Proposal p, ProposalData.RetireItem r, TaxonomyVersion version, WorkingState state) {
    String replacedBy = r.replacedBy();
    return switch (p.itemType()) {
      case SKILL -> {
        Optional<Skill> skill = state.skill(new SkillCode(p.code()));
        Result<Void> done =
            retireItem(skill, replacedBy == null ? null : ItemCodes.skill(replacedBy), version);
        skill.ifPresent(s -> state.changedSkill(s, true));
        yield done;
      }
      case OCCUPATION -> {
        Optional<Occupation> occupation = state.occupation(new OccupationCode(p.code()));
        Result<Void> done =
            retireItem(
                occupation, replacedBy == null ? null : ItemCodes.occupation(replacedBy), version);
        occupation.ifPresent(state::changedOccupation);
        yield done;
      }
      case TRAINING_PROGRAM -> {
        Optional<TrainingProgram> program = state.program(new TrainingProgramCode(p.code()));
        Result<Void> done =
            retireItem(
                program,
                replacedBy == null ? null : ItemCodes.trainingProgram(replacedBy),
                version);
        program.ifPresent(state::changedProgram);
        yield done;
      }
      case REFERENCE_ITEM -> onList(p, state, (list, ref) -> list.retireItem(ref.code(), version));
    };
  }

  private static <C extends org.jobsite.buildingblocks.domain.Identifier> Result<Void> retireItem(
      Optional<? extends CatalogItem<C>> item, Result<C> replacement, TaxonomyVersion version) {
    if (item.isEmpty()) {
      return Result.failure(TaxonomyErrors.itemNotFound());
    }
    if (replacement != null && replacement.isFailure()) {
      return Result.failure(TaxonomyErrors.replacementInvalid());
    }
    return item.get().retire(replacement == null ? null : replacement.value(), version);
  }

  private static <T> Result<Void> withItem(
      Optional<T> item, java.util.function.Function<T, Result<Void>> change) {
    if (item.isEmpty()) {
      return Result.failure(TaxonomyErrors.itemNotFound());
    }
    return change.apply(item.get());
  }

  private interface ListChange {
    Result<Void> apply(ReferenceList list, ReferenceItemRef ref);
  }

  private static Result<Void> onList(Proposal p, WorkingState state, ListChange change) {
    Optional<ReferenceItemRef> ref = ReferenceItemRef.parse(p.code());
    if (ref.isEmpty()) {
      return Result.failure(TaxonomyErrors.itemNotFound());
    }
    Result<Void> done = change.apply(state.list(ref.get().key()), ref.get());
    if (done.isSuccess()) {
      state.changedList(ref.get().key());
    }
    return done;
  }

  // ------------------------------------------------------------------ re-checks (post-release)

  /** INV-BC02-03 on the post-release state. */
  private Result<Void> checkSynonyms(WorkingState state) {
    List<Skill> changed = state.changedSkills();
    for (Skill skill : changed) {
      if (!skill.isActive()) {
        continue;
      }
      for (LocalizedTerm term : skill.synonyms()) {
        String normalized = term.normalizedTerm();
        for (SkillCode owner : synonymIndex.activeOwners(term.language(), normalized)) {
          if (!owner.equals(skill.code()) && !state.holdsSkill(owner)) {
            return Result.failure(TaxonomyErrors.synonymConflict());
          }
        }
        for (Skill other : changed) {
          if (!other.code().equals(skill.code())
              && other.isActive()
              && other.hasSynonym(term.language(), normalized)) {
            return Result.failure(TaxonomyErrors.synonymConflict());
          }
        }
      }
    }
    return Result.success();
  }

  /** INV-BC02-06 for the occupations the release adds. */
  private Result<Void> checkHierarchy(List<Proposal> proposals, WorkingState state) {
    for (Proposal p : proposals) {
      if (p.data() instanceof ProposalData.AddOccupation add && add.parent() != null) {
        Result<Void> tree =
            hierarchy.isSatisfiedBy(new OccupationCode(p.code()), add.parent(), state);
        if (tree.isFailure()) {
          return tree;
        }
      }
    }
    return Result.success();
  }

  /** INV-BC02-04: every replacement is an ACTIVE item of the same type after the release. */
  private Result<Void> checkReplacements(List<Proposal> proposals, WorkingState state) {
    for (Proposal p : proposals) {
      if (p.data() instanceof ProposalData.RetireItem retire && retire.replacedBy() != null) {
        Result<Void> valid =
            replacement.isSatisfiedBy(p.itemType(), p.code(), retire.replacedBy(), state);
        if (valid.isFailure()) {
          return valid;
        }
      }
    }
    return Result.success();
  }
}
