package org.jobsite.taxonomy.application.command;

import java.time.Clock;
import java.util.List;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TaxonomyChangeSetRepository;
import org.jobsite.taxonomy.domain.repository.TaxonomyReleaseRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;
import org.jobsite.taxonomy.domain.service.ChangeProposer;
import org.jobsite.taxonomy.domain.service.CsvImportPlanner;
import org.jobsite.taxonomy.domain.service.ReleaseApplier;

/** Constructs the command handlers (called only by {@code TaxonomyApplicationModule}). */
public final class TaxonomyCommandHandlers {

  private TaxonomyCommandHandlers() {}

  public static List<CommandHandler<?, ?>> create(
      SkillRepository skills,
      OccupationRepository occupations,
      TrainingProgramRepository trainingPrograms,
      ReferenceListRepository referenceLists,
      TaxonomyChangeSetRepository changeSets,
      TaxonomyReleaseRepository releases,
      Clock clock,
      IdGenerator ids,
      EventPublisher events) {
    Drafting drafting = new Drafting(changeSets, clock, ids);
    ChangeProposer proposer =
        new ChangeProposer(skills, occupations, trainingPrograms, referenceLists);
    CsvImportPlanner planner =
        new CsvImportPlanner(proposer, skills, occupations, trainingPrograms, referenceLists);
    ReleaseApplier applier =
        new ReleaseApplier(skills, occupations, trainingPrograms, referenceLists);
    return List.of(
        new ProposeAddSkillHandler(drafting, proposer),
        new ProposeAddOccupationHandler(drafting, proposer),
        new ProposeAddTrainingProgramHandler(drafting, proposer),
        new ProposeAddReferenceItemHandler(drafting, proposer),
        new ProposeRenameHandler(drafting, proposer),
        new ProposeSynonymChangeHandler(drafting, proposer),
        new ProposeRetireHandler(drafting, proposer),
        new ProposeReferenceItemChangeHandler(drafting, proposer),
        new WithdrawProposalHandler(drafting, changeSets),
        new ImportTaxonomyCsvHandler(drafting, changeSets, planner, clock, ids),
        new PublishTaxonomyReleaseHandler(
            drafting,
            skills,
            occupations,
            trainingPrograms,
            referenceLists,
            changeSets,
            releases,
            applier,
            clock,
            events));
  }
}
