package org.jobsite.taxonomy.domain.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.domain.model.ItemCodes;
import org.jobsite.taxonomy.domain.model.Labels;
import org.jobsite.taxonomy.domain.model.LocalizedTerm;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.Proposal;
import org.jobsite.taxonomy.domain.model.ReferenceCode;
import org.jobsite.taxonomy.domain.model.ReferenceItem;
import org.jobsite.taxonomy.domain.model.ReferenceListKey;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.SkillType;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.TextRules;
import org.jobsite.taxonomy.domain.model.TrainingProgram;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;

/**
 * Turns an import file into proposals (BC-02 §10 ImportTaxonomyCsv, BC02-Q04): a new code is ADDED;
 * an existing code with a different label is RENAMED, with different synonyms (skills) or
 * order/attributes (reference items) SYNONYM_CHANGED / RENAMED; unchanged rows propose nothing.
 * Every row is validated exactly like the matching propose command, against the draft plus the rows
 * before it; every failing row is reported (INV-BC02-12).
 */
public final class CsvImportPlanner {

  private static final Set<String> REFERENCE_STANDARD =
      Set.of("code", "label_ar", "label_en", "order", "status", "replaced_by");

  private final ChangeProposer proposer;
  private final SkillRepository skills;
  private final OccupationRepository occupations;
  private final TrainingProgramRepository trainingPrograms;
  private final ReferenceListRepository referenceLists;

  public CsvImportPlanner(
      ChangeProposer proposer,
      SkillRepository skills,
      OccupationRepository occupations,
      TrainingProgramRepository trainingPrograms,
      ReferenceListRepository referenceLists) {
    this.proposer = Objects.requireNonNull(proposer, "proposer");
    this.skills = Objects.requireNonNull(skills, "skills");
    this.occupations = Objects.requireNonNull(occupations, "occupations");
    this.trainingPrograms = Objects.requireNonNull(trainingPrograms, "trainingPrograms");
    this.referenceLists = Objects.requireNonNull(referenceLists, "referenceLists");
  }

  public CsvImportPlan plan(
      TaxonomyItemType type, ReferenceListKey key, CsvDocument doc, List<Proposal> draft) {
    List<String> required = requiredColumns(type);
    if (type == null
        || (type == TaxonomyItemType.REFERENCE_ITEM && key == null)
        || !doc.header().containsAll(required)) {
      return new CsvImportPlan(
          List.of(), List.of(new CsvRowError(0, "", TaxonomyErrors.CSV_INVALID)));
    }
    List<Proposal> working = new ArrayList<>(draft);
    List<Proposal> accepted = new ArrayList<>();
    List<CsvRowError> errors = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (CsvDocument.CsvRecord row : doc.records()) {
      String code = row.get("code");
      Result<Optional<Proposal>> outcome;
      if (!seen.add(code)) {
        outcome = Result.failure(TaxonomyErrors.changeConflict());
      } else {
        outcome =
            switch (type) {
              case SKILL -> skillRow(row, working);
              case OCCUPATION -> occupationRow(row, working);
              case TRAINING_PROGRAM -> trainingRow(row, working);
              case REFERENCE_ITEM -> referenceRow(key, doc.header(), row, working);
            };
      }
      if (outcome.isFailure()) {
        errors.add(new CsvRowError(row.row(), code, outcome.error().code()));
      } else if (outcome.value().isPresent()) {
        working.add(outcome.value().get());
        accepted.add(outcome.value().get());
      }
    }
    return new CsvImportPlan(errors.isEmpty() ? accepted : List.of(), errors);
  }

  private static List<String> requiredColumns(TaxonomyItemType type) {
    if (type == null) {
      return List.of();
    }
    return switch (type) {
      case SKILL -> List.of("code", "label_ar", "label_en", "skill_type");
      case OCCUPATION, TRAINING_PROGRAM -> List.of("code", "label_ar", "label_en");
      case REFERENCE_ITEM -> List.of("code", "label_ar", "label_en", "order");
    };
  }

  private Result<Optional<Proposal>> skillRow(CsvDocument.CsvRecord row, List<Proposal> draft) {
    Result<SkillCode> code = ItemCodes.skill(row.get("code"));
    if (code.isFailure()) {
      return Result.failure(code.error());
    }
    Result<LocalizedText> label = Labels.of(row.get("label_ar"), row.get("label_en"));
    if (label.isFailure()) {
      return Result.failure(label.error());
    }
    SkillType type;
    try {
      type = SkillType.valueOf(row.get("skill_type").toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      return Result.failure(TaxonomyErrors.csvInvalid(1));
    }
    List<LocalizedTerm> terms = new ArrayList<>();
    for (Language language : Language.values()) {
      for (String part :
          row.get("synonyms_" + language.name().toLowerCase(Locale.ROOT)).split("\\|")) {
        if (part.isBlank()) {
          continue;
        }
        Result<LocalizedTerm> term = LocalizedTerm.of(language, part);
        if (term.isFailure()) {
          return Result.failure(term.error());
        }
        terms.add(term.value());
      }
    }
    Result<URI> ref = uri(row.get("external_ref"));
    if (ref.isFailure()) {
      return Result.failure(ref.error());
    }
    Optional<Skill> existing = skills.findByCode(code.value());
    if (existing.isEmpty()) {
      return some(
          proposer.addSkill(
              code.value().value(),
              label.value().ar(),
              label.value().en(),
              type,
              terms,
              ref.value(),
              draft));
    }
    boolean renamed = !existing.get().label().equals(label.value());
    boolean synonymsChanged = !LocalizedTerm.sameTerms(existing.get().synonyms(), terms);
    if (renamed || synonymsChanged) {
      Result<Void> changeable = existing.get().canChange();
      if (changeable.isFailure()) {
        return Result.failure(changeable.error());
      }
    }
    if (renamed && synonymsChanged) {
      return Result.failure(TaxonomyErrors.changeConflict());
    }
    if (renamed) {
      return some(
          proposer.rename(
              TaxonomyItemType.SKILL,
              code.value().value(),
              label.value().ar(),
              label.value().en(),
              draft));
    }
    if (synonymsChanged) {
      return some(proposer.changeSynonyms(code.value(), terms, draft));
    }
    return Result.success(Optional.empty());
  }

  private Result<Optional<Proposal>> occupationRow(
      CsvDocument.CsvRecord row, List<Proposal> draft) {
    Result<OccupationCode> code = ItemCodes.occupation(row.get("code"));
    if (code.isFailure()) {
      return Result.failure(code.error());
    }
    Result<LocalizedText> label = Labels.of(row.get("label_ar"), row.get("label_en"));
    if (label.isFailure()) {
      return Result.failure(label.error());
    }
    Result<URI> ref = uri(row.get("external_ref"));
    if (ref.isFailure()) {
      return Result.failure(ref.error());
    }
    Optional<Occupation> existing = occupations.findByCode(code.value());
    if (existing.isEmpty()) {
      return some(
          proposer.addOccupation(
              code.value().value(),
              label.value().ar(),
              label.value().en(),
              row.get("parent_code"),
              ref.value(),
              draft));
    }
    return renameIfChanged(
        TaxonomyItemType.OCCUPATION, code.value().value(), existing.get().label(), label, draft);
  }

  private Result<Optional<Proposal>> trainingRow(CsvDocument.CsvRecord row, List<Proposal> draft) {
    Result<TrainingProgramCode> code = ItemCodes.trainingProgram(row.get("code"));
    if (code.isFailure()) {
      return Result.failure(code.error());
    }
    Result<LocalizedText> label = Labels.of(row.get("label_ar"), row.get("label_en"));
    if (label.isFailure()) {
      return Result.failure(label.error());
    }
    Optional<TrainingProgram> existing = trainingPrograms.findByCode(code.value());
    if (existing.isEmpty()) {
      return some(
          proposer.addTrainingProgram(
              code.value().value(),
              label.value().ar(),
              label.value().en(),
              row.get("provider"),
              draft));
    }
    return renameIfChanged(
        TaxonomyItemType.TRAINING_PROGRAM,
        code.value().value(),
        existing.get().label(),
        label,
        draft);
  }

  private Result<Optional<Proposal>> referenceRow(
      ReferenceListKey key, List<String> header, CsvDocument.CsvRecord row, List<Proposal> draft) {
    Result<ReferenceCode> code = ItemCodes.reference(row.get("code"));
    if (code.isFailure()) {
      return Result.failure(code.error());
    }
    Result<LocalizedText> label = Labels.of(row.get("label_ar"), row.get("label_en"));
    if (label.isFailure()) {
      return Result.failure(label.error());
    }
    int order;
    try {
      order = Integer.parseInt(row.get("order"));
    } catch (NumberFormatException e) {
      return Result.failure(TaxonomyErrors.orderInvalid());
    }
    Map<String, String> attributes = new LinkedHashMap<>();
    for (String column : header) {
      if (!REFERENCE_STANDARD.contains(column) && !row.get(column).isEmpty()) {
        attributes.put(column, row.get(column));
      }
    }
    Optional<ReferenceItem> existing =
        referenceLists.findByKey(key).flatMap(l -> l.item(code.value()));
    if (existing.isEmpty()) {
      return some(
          proposer.addReferenceItem(
              key,
              code.value().value(),
              label.value().ar(),
              label.value().en(),
              order,
              attributes,
              draft));
    }
    boolean renamed = !existing.get().label().equals(label.value());
    boolean changed =
        existing.get().order() != order || !existing.get().attributes().equals(attributes);
    if ((renamed || changed) && !existing.get().isActive()) {
      return Result.failure(TaxonomyErrors.itemAlreadyRetired());
    }
    if (renamed && changed) {
      return Result.failure(TaxonomyErrors.changeConflict());
    }
    if (renamed) {
      return some(
          proposer.rename(
              TaxonomyItemType.REFERENCE_ITEM,
              ItemCodes.referenceItemCode(key, code.value()),
              label.value().ar(),
              label.value().en(),
              draft));
    }
    if (changed) {
      return some(
          proposer.changeReferenceItem(key, code.value().value(), order, attributes, draft));
    }
    return Result.success(Optional.empty());
  }

  private Result<Optional<Proposal>> renameIfChanged(
      TaxonomyItemType type,
      String code,
      LocalizedText current,
      Result<LocalizedText> label,
      List<Proposal> draft) {
    if (current.equals(label.value())) {
      return Result.success(Optional.empty());
    }
    return some(proposer.rename(type, code, label.value().ar(), label.value().en(), draft));
  }

  private static Result<Optional<Proposal>> some(Result<Proposal> proposal) {
    return proposal.map(Optional::of);
  }

  private static Result<URI> uri(String raw) {
    if (raw.isEmpty()) {
      return Result.success(null);
    }
    try {
      URI uri = new URI(raw);
      return TextRules.isValidExternalRef(uri)
          ? Result.success(uri)
          : Result.failure(TaxonomyErrors.externalRefInvalid());
    } catch (URISyntaxException e) {
      return Result.failure(TaxonomyErrors.csvInvalid(1));
    }
  }
}
