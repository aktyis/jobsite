package org.jobsite.taxonomy.application;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;
import org.jobsite.taxonomy.domain.repository.SkillRepository;
import org.jobsite.taxonomy.domain.repository.TaxonomyChangeSetRepository;
import org.jobsite.taxonomy.domain.repository.TaxonomyReleaseRepository;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;

/** Everything BC-02's handlers need (Foundations §3.1, §5.6; test seam TS-1). */
public record TaxonomyDependencies(
    SkillRepository skills,
    OccupationRepository occupations,
    TrainingProgramRepository trainingPrograms,
    ReferenceListRepository referenceLists,
    TaxonomyChangeSetRepository changeSets,
    TaxonomyReleaseRepository releases,
    Clock clock,
    IdGenerator ids,
    EventPublisher events) {

  public TaxonomyDependencies {
    Objects.requireNonNull(skills, "skills");
    Objects.requireNonNull(occupations, "occupations");
    Objects.requireNonNull(trainingPrograms, "trainingPrograms");
    Objects.requireNonNull(referenceLists, "referenceLists");
    Objects.requireNonNull(changeSets, "changeSets");
    Objects.requireNonNull(releases, "releases");
    Objects.requireNonNull(clock, "clock");
    Objects.requireNonNull(ids, "ids");
    Objects.requireNonNull(events, "events");
  }
}
