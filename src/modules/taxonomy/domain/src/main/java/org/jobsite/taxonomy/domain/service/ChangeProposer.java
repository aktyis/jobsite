package org.jobsite.taxonomy.domain.service;

import java.net.URI;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.domain.model.CatalogItem;
import org.jobsite.taxonomy.domain.model.ItemCodes;
import org.jobsite.taxonomy.domain.model.Labels;
import org.jobsite.taxonomy.domain.model.LocalizedTerm;
import org.jobsite.taxonomy.domain.model.Proposal;
import org.jobsite.taxonomy.domain.model.ProposalData;
import org.jobsite.taxonomy.domain.model.ReferenceCode;
import org.jobsite.taxonomy.domain.model.ReferenceItemRef;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.ReferenceListKey;
import org.jobsite.taxonomy.domain.model.SkillType;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.TextRules;
import org.jobsite.taxonomy.domain.model.TrainingProgram;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;

/**
 * Validates one proposed change against the published state and the current draft (BC-02 §10
 * "Propose…" commands; INV-BC02-01…04, 06, 07, 10, 15) and returns it as a {@link Proposal}. It
 * changes nothing; the caller records the proposal in the change set.
 *
 * <p>The draft is given as its proposals' content in proposal order ({@link
 * org.jobsite.taxonomy.domain.model.TaxonomyChangeSet#pendingProposals()}; empty when there is no
 * OPEN change set).
 */
public final class ChangeProposer {

  /** Version stamped on items of a simulated (never saved) list. */
  private static final TaxonomyVersion SIMULATED = new TaxonomyVersion(Long.MAX_VALUE);

  private final SkillRepository skills;
  private final OccupationRepository occupations;
  private final TrainingProgramRepository trainingPrograms;
  private final ReferenceListRepository referenceLists;
  private final PublishedLookup published;
  private final RepositorySynonymIndex synonymIndex;
  private final SynonymUniquenessChecker synonymChecker = new SynonymUniquenessChecker();
  private final OccupationHierarchySpecification hierarchy = new OccupationHierarchySpecification();
  private final ReplacementSpecification replacement = new ReplacementSpecification();

  public ChangeProposer(
      SkillRepository skills,
      OccupationRepository occupations,
      TrainingProgramRepository trainingPrograms,
      ReferenceListRepository referenceLists) {
    this.skills = Objects.requireNonNull(skills, "skills");
    this.occupations = Objects.requireNonNull(occupations, "occupations");
    this.trainingPrograms = Objects.requireNonNull(trainingPrograms, "trainingPrograms");
    this.referenceLists = Objects.requireNonNull(referenceLists, "referenceLists");
    this.published = new PublishedLookup(skills, occupations, trainingPrograms, referenceLists);
    this.synonymIndex = new RepositorySynonymIndex(skills);
  }

  /** ProposeAddSkill: code, labels, one proposal per item, unique code, synonyms (INV-03). */
  public Result<Proposal> addSkill(
      String rawCode,
      String labelAr,
      String labelEn,
      SkillType type,
      Collection<LocalizedTerm> synonyms,
      URI externalRef,
      List<Proposal> draft) {
    Result<SkillCode> code = ItemCodes.skill(rawCode);
    if (code.isFailure()) {
      return Result.failure(code.error());
    }
    Result<LocalizedText> label = Labels.of(labelAr, labelEn);
    if (label.isFailure()) {
      return Result.failure(label.error());
    }
    String c = code.value().value();
    if (inDraft(draft, TaxonomyItemType.SKILL, c)) {
      return Result.failure(TaxonomyErrors.changeConflict());
    }
    if (skills.findByCode(code.value()).isPresent()) {
      return Result.failure(TaxonomyErrors.codeAlreadyExists());
    }
    if (!TextRules.isValidExternalRef(externalRef)) {
      return Result.failure(TaxonomyErrors.externalRefInvalid());
    }
    Set<LocalizedTerm> terms = LocalizedTerm.distinct(synonyms);
    Result<Void> unique = synonymChecker.check(code.value(), terms, synonymIndex, draft);
    if (unique.isFailure()) {
      return Result.failure(unique.error());
    }
    SkillType skillType = type == null ? SkillType.HARD : type;
    return Result.success(
        new Proposal(
            TaxonomyItemType.SKILL,
            c,
            new ProposalData.AddSkill(label.value(), skillType, terms, externalRef)));
  }

  /** ProposeAddOccupation: as add skill, plus the hierarchy (INV-06). */
  public Result<Proposal> addOccupation(
      String rawCode,
      String labelAr,
      String labelEn,
      String rawParent,
      URI externalRef,
      List<Proposal> draft) {
    Result<OccupationCode> code = ItemCodes.occupation(rawCode);
    if (code.isFailure()) {
      return Result.failure(code.error());
    }
    Result<LocalizedText> label = Labels.of(labelAr, labelEn);
    if (label.isFailure()) {
      return Result.failure(label.error());
    }
    if (!TextRules.isValidExternalRef(externalRef)) {
      return Result.failure(TaxonomyErrors.externalRefInvalid());
    }
    OccupationCode parent = null;
    if (rawParent != null && !rawParent.isBlank()) {
      Result<OccupationCode> parsed = ItemCodes.occupation(rawParent);
      if (parsed.isFailure()) {
        return Result.failure(parsed.error());
      }
      parent = parsed.value();
    }
    String c = code.value().value();
    if (inDraft(draft, TaxonomyItemType.OCCUPATION, c)) {
      return Result.failure(TaxonomyErrors.changeConflict());
    }
    if (occupations.findByCode(code.value()).isPresent()) {
      return Result.failure(TaxonomyErrors.codeAlreadyExists());
    }
    Result<Void> tree = hierarchy.isSatisfiedBy(code.value(), parent, lookups(draft));
    if (tree.isFailure()) {
      return Result.failure(tree.error());
    }
    return Result.success(
        new Proposal(
            TaxonomyItemType.OCCUPATION,
            c,
            new ProposalData.AddOccupation(label.value(), parent, externalRef)));
  }

  /** ProposeAddTrainingProgram: as add skill, without synonyms. */
  public Result<Proposal> addTrainingProgram(
      String rawCode, String labelAr, String labelEn, String provider, List<Proposal> draft) {
    Result<TrainingProgramCode> code = ItemCodes.trainingProgram(rawCode);
    if (code.isFailure()) {
      return Result.failure(code.error());
    }
    Result<LocalizedText> label = Labels.of(labelAr, labelEn);
    if (label.isFailure()) {
      return Result.failure(label.error());
    }
    String trimmedProvider = provider == null || provider.isBlank() ? null : provider.strip();
    if (trimmedProvider != null
        && (trimmedProvider.length() > TrainingProgram.MAX_PROVIDER_LENGTH
            || TextRules.hasControl(trimmedProvider))) {
      return Result.failure(TaxonomyErrors.labelRequired());
    }
    String c = code.value().value();
    if (inDraft(draft, TaxonomyItemType.TRAINING_PROGRAM, c)) {
      return Result.failure(TaxonomyErrors.changeConflict());
    }
    if (trainingPrograms.findByCode(code.value()).isPresent()) {
      return Result.failure(TaxonomyErrors.codeAlreadyExists());
    }
    return Result.success(
        new Proposal(
            TaxonomyItemType.TRAINING_PROGRAM,
            c,
            new ProposalData.AddTrainingProgram(label.value(), trimmedProvider)));
  }

  /** ProposeAddReferenceItem: code, labels, one proposal per item, INV-07, INV-15. */
  public Result<Proposal> addReferenceItem(
      ReferenceListKey key,
      String rawCode,
      String labelAr,
      String labelEn,
      int order,
      Map<String, String> attributes,
      List<Proposal> draft) {
    if (key == null) {
      return Result.failure(TaxonomyErrors.referenceListNotFound());
    }
    Result<ReferenceCode> code = ItemCodes.reference(rawCode);
    if (code.isFailure()) {
      return Result.failure(code.error());
    }
    Result<LocalizedText> label = Labels.of(labelAr, labelEn);
    if (label.isFailure()) {
      return Result.failure(label.error());
    }
    String c = ItemCodes.referenceItemCode(key, code.value());
    if (inDraft(draft, TaxonomyItemType.REFERENCE_ITEM, c)) {
      return Result.failure(TaxonomyErrors.changeConflict());
    }
    Map<String, String> attrs = attributes == null ? Map.of() : attributes;
    Result<Void> fits = simulatedList(key, draft).canAdd(code.value(), order, attrs);
    if (fits.isFailure()) {
      return Result.failure(fits.error());
    }
    return Result.success(
        new Proposal(
            TaxonomyItemType.REFERENCE_ITEM,
            c,
            new ProposalData.AddReferenceItem(label.value(), order, attrs)));
  }

  /**
   * ProposeRename: the published item must exist and be ACTIVE (INV-04); labels; one proposal per
   * item.
   */
  public Result<Proposal> rename(
      TaxonomyItemType type, String rawCode, String labelAr, String labelEn, List<Proposal> draft) {
    Optional<String> code = canonicalCode(type, rawCode);
    if (code.isEmpty()) {
      return Result.failure(TaxonomyErrors.itemNotFound());
    }
    Result<Void> changeable = publishedChangeable(type, code.get());
    if (changeable.isFailure()) {
      return Result.failure(changeable.error());
    }
    Result<LocalizedText> label = Labels.of(labelAr, labelEn);
    if (label.isFailure()) {
      return Result.failure(label.error());
    }
    if (inDraft(draft, type, code.get())) {
      return Result.failure(TaxonomyErrors.changeConflict());
    }
    return Result.success(
        new Proposal(type, code.get(), new ProposalData.RenameItem(label.value())));
  }

  /**
   * ProposeSynonymChange: the published skill must exist and be ACTIVE (INV-04); synonyms unique
   * (INV-03).
   */
  public Result<Proposal> changeSynonyms(
      SkillCode code, Collection<LocalizedTerm> synonyms, List<Proposal> draft) {
    Result<Void> changeable =
        code == null
            ? Result.failure(TaxonomyErrors.itemNotFound())
            : publishedChangeable(TaxonomyItemType.SKILL, code.value());
    if (changeable.isFailure()) {
      return Result.failure(changeable.error());
    }
    if (inDraft(draft, TaxonomyItemType.SKILL, code.value())) {
      return Result.failure(TaxonomyErrors.changeConflict());
    }
    Set<LocalizedTerm> terms = LocalizedTerm.distinct(synonyms);
    Result<Void> unique = synonymChecker.check(code, terms, synonymIndex, draft);
    if (unique.isFailure()) {
      return Result.failure(unique.error());
    }
    return Result.success(
        new Proposal(TaxonomyItemType.SKILL, code.value(), new ProposalData.ChangeSynonyms(terms)));
  }

  /** ProposeRetire: the published item must be ACTIVE; one proposal per item; INV-04. */
  public Result<Proposal> retire(
      TaxonomyItemType type, String rawCode, String rawReplacedBy, List<Proposal> draft) {
    Optional<String> code = canonicalCode(type, rawCode);
    Optional<TaxonomyItemStatus> status = code.flatMap(c -> published.statusOf(type, c));
    if (status.isEmpty()) {
      return Result.failure(TaxonomyErrors.itemNotFound());
    }
    if (status.get() == TaxonomyItemStatus.RETIRED) {
      return Result.failure(TaxonomyErrors.itemAlreadyRetired());
    }
    if (inDraft(draft, type, code.get())) {
      return Result.failure(TaxonomyErrors.changeConflict());
    }
    String replacedBy = null;
    if (rawReplacedBy != null && !rawReplacedBy.isBlank()) {
      if (type == TaxonomyItemType.REFERENCE_ITEM) {
        // reference items have no replacement link (INV-04, G-W1-BC02-REPLACEDBY)
        return Result.failure(TaxonomyErrors.replacementInvalid());
      }
      Optional<String> canonical = canonicalReplacement(type, code.get(), rawReplacedBy);
      if (canonical.isEmpty()) {
        return Result.failure(TaxonomyErrors.replacementInvalid());
      }
      replacedBy = canonical.get();
      Result<Void> valid = replacement.isSatisfiedBy(type, code.get(), replacedBy, lookups(draft));
      if (valid.isFailure()) {
        return Result.failure(valid.error());
      }
    }
    return Result.success(new Proposal(type, code.get(), new ProposalData.RetireItem(replacedBy)));
  }

  /** ProposeReferenceItemChange: the published item must exist and be ACTIVE; INV-04, -07, -15. */
  public Result<Proposal> changeReferenceItem(
      ReferenceListKey key,
      String rawCode,
      Integer order,
      Map<String, String> attributes,
      List<Proposal> draft) {
    if (key == null) {
      return Result.failure(TaxonomyErrors.referenceListNotFound());
    }
    Result<ReferenceCode> code = ItemCodes.reference(rawCode);
    if (code.isFailure()) {
      return Result.failure(TaxonomyErrors.itemNotFound());
    }
    Result<Void> changeable =
        publishedChangeable(
            TaxonomyItemType.REFERENCE_ITEM, ItemCodes.referenceItemCode(key, code.value()));
    if (changeable.isFailure()) {
      return Result.failure(changeable.error());
    }
    String c = ItemCodes.referenceItemCode(key, code.value());
    if (inDraft(draft, TaxonomyItemType.REFERENCE_ITEM, c)) {
      return Result.failure(TaxonomyErrors.changeConflict());
    }
    Result<Void> fits = simulatedList(key, draft).canChange(code.value(), order, attributes);
    if (fits.isFailure()) {
      return Result.failure(fits.error());
    }
    return Result.success(
        new Proposal(
            TaxonomyItemType.REFERENCE_ITEM,
            c,
            new ProposalData.ChangeReferenceItem(order, attributes)));
  }

  // ------------------------------------------------------------------ helpers

  /**
   * Asks the published aggregate whether it accepts a change (INV-04: RETIRED is final); {@code
   * TAXONOMY_ITEM_NOT_FOUND} when there is no such published item.
   */
  private Result<Void> publishedChangeable(TaxonomyItemType type, String code) {
    Result<Void> notFound = Result.failure(TaxonomyErrors.itemNotFound());
    return switch (type) {
      case SKILL ->
          PublishedLookup.present(ItemCodes.skill(code))
              .flatMap(skills::findByCode)
              .map(CatalogItem::canChange)
              .orElse(notFound);
      case OCCUPATION ->
          PublishedLookup.present(ItemCodes.occupation(code))
              .flatMap(occupations::findByCode)
              .map(CatalogItem::canChange)
              .orElse(notFound);
      case TRAINING_PROGRAM ->
          PublishedLookup.present(ItemCodes.trainingProgram(code))
              .flatMap(trainingPrograms::findByCode)
              .map(CatalogItem::canChange)
              .orElse(notFound);
      case REFERENCE_ITEM ->
          ReferenceItemRef.parse(code)
              .flatMap(ref -> referenceLists.findByKey(ref.key()).map(l -> l.canRename(ref.code())))
              .orElse(notFound);
    };
  }

  private DraftLookups lookups(List<Proposal> draft) {
    return new DraftLookups(occupations, published, draft);
  }

  private static boolean inDraft(List<Proposal> draft, TaxonomyItemType type, String code) {
    return draft.stream().anyMatch(p -> p.concerns(type, code));
  }

  /** The canonical item code: trimmed K-11 code, or {@code "<listKey>:<code>"}. */
  static Optional<String> canonicalCode(TaxonomyItemType type, String raw) {
    if (type == null) {
      return Optional.empty();
    }
    return switch (type) {
      case SKILL -> PublishedLookup.present(ItemCodes.skill(raw)).map(SkillCode::value);
      case OCCUPATION ->
          PublishedLookup.present(ItemCodes.occupation(raw)).map(OccupationCode::value);
      case TRAINING_PROGRAM ->
          PublishedLookup.present(ItemCodes.trainingProgram(raw)).map(TrainingProgramCode::value);
      case REFERENCE_ITEM ->
          ReferenceItemRef.parse(raw == null ? null : raw.strip())
              .map(ReferenceItemRef::changeCode);
    };
  }

  /** The canonical replacement code; for a reference item a plain code means "in the same list". */
  static Optional<String> canonicalReplacement(
      TaxonomyItemType type, String retiredCode, String raw) {
    if (type == TaxonomyItemType.REFERENCE_ITEM) {
      Optional<ReferenceItemRef> ref = ReferenceItemRef.parse(raw.strip());
      if (ref.isPresent()) {
        return Optional.of(ref.get().changeCode());
      }
      return ReferenceItemRef.parse(retiredCode)
          .flatMap(retired ->
              PublishedLookup.present(ItemCodes.reference(raw))
                  .map(c -> ItemCodes.referenceItemCode(retired.key(), c)));
    }
    return canonicalCode(type, raw);
  }

  /** The published list with the draft's proposals for it applied (failures ignored). */
  private ReferenceList simulatedList(ReferenceListKey key, List<Proposal> draft) {
    ReferenceList list =
        referenceLists
            .findByKey(key)
            .map(ReferenceList::copy)
            .orElseGet(() -> ReferenceList.empty(key));
    for (Proposal p : draft) {
      if (p.itemType() != TaxonomyItemType.REFERENCE_ITEM) {
        continue;
      }
      Optional<ReferenceItemRef> ref = ReferenceItemRef.parse(p.code());
      if (ref.isEmpty() || ref.get().key() != key) {
        continue;
      }
      ReferenceCode code = ref.get().code();
      switch (p.data()) {
        case ProposalData.AddReferenceItem a ->
            list.addItem(code, a.label(), a.order(), a.attributes(), SIMULATED);
        case ProposalData.ChangeReferenceItem c -> list.changeItem(code, c.order(), c.attributes());
        case ProposalData.RenameItem r -> list.renameItem(code, r.label());
        case ProposalData.RetireItem r -> list.retireItem(code, SIMULATED);
        default -> {
          // not a reference-item change
        }
      }
    }
    return list;
  }
}
