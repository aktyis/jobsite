package org.jobsite.taxonomy.application.query;

import java.io.StringWriter;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryHandler;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.TaxonomyErrors;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;
import org.jobsite.taxonomy.domain.service.TaxonomyCsvWriter;

/** {@link ExportTaxonomyCsv}: same columns as the import plus {@code status,replaced_by}. */
public final class ExportTaxonomyCsvHandler implements QueryHandler<ExportTaxonomyCsv, String> {

  private final SkillRepository skills;
  private final OccupationRepository occupations;
  private final TrainingProgramRepository trainingPrograms;
  private final ReferenceListRepository referenceLists;
  private final TaxonomyCsvWriter writer = new TaxonomyCsvWriter();

  public ExportTaxonomyCsvHandler(
      SkillRepository skills,
      OccupationRepository occupations,
      TrainingProgramRepository trainingPrograms,
      ReferenceListRepository referenceLists) {
    this.skills = Objects.requireNonNull(skills, "skills");
    this.occupations = Objects.requireNonNull(occupations, "occupations");
    this.trainingPrograms = Objects.requireNonNull(trainingPrograms, "trainingPrograms");
    this.referenceLists = Objects.requireNonNull(referenceLists, "referenceLists");
  }

  @Override
  public Class<ExportTaxonomyCsv> queryType() {
    return ExportTaxonomyCsv.class;
  }

  @Override
  public Result<String> handle(ExportTaxonomyCsv query) {
    if (query.type() == null) {
      return Result.failure(TaxonomyErrors.invalidQuery());
    }
    boolean all = query.includeRetired();
    StringWriter out = new StringWriter();
    switch (query.type()) {
      case SKILL ->
          writer.writeSkills(
              skills.findAll().stream().filter(s -> all || s.isActive()).toList(), out);
      case OCCUPATION ->
          writer.writeOccupations(
              occupations.findAll().stream().filter(o -> all || o.isActive()).toList(), out);
      case TRAINING_PROGRAM ->
          writer.writeTrainingPrograms(
              trainingPrograms.findAll().stream().filter(t -> all || t.isActive()).toList(), out);
      case REFERENCE_ITEM -> {
        if (query.key() == null) {
          return Result.failure(TaxonomyErrors.referenceListNotFound());
        }
        var key = ContractViews.toDomain(query.key());
        ReferenceList list =
            referenceLists.findByKey(key).orElseGet(() -> ReferenceList.empty(key));
        writer.writeReferenceItems(
            key, list.items().stream().filter(i -> all || i.isActive()).toList(), out);
      }
    }
    return Result.success(out.toString());
  }
}
